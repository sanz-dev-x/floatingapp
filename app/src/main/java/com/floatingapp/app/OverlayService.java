package com.floatingapp.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Toast;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

public class OverlayService extends Service {
    private static final String ACTION_STOP = "com.floatingapp.app.STOP";
    private static final String CHANNEL = "floatingapp";
    private static final int MAX_QUERY = 200;

    private final Handler main = new Handler(Looper.getMainLooper());
    private HandlerThread thread;
    private Handler bg;
    private WindowManager wm;
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private TextRecognizer recognizer;

    private int width;
    private int height;
    private int dpi;
    private boolean busy;
    private volatile boolean gotFrame;

    private BubbleView bubble;
    private WindowManager.LayoutParams bubbleLp;
    private SelectionView selector;
    private BrowserPanel panel;
    private WindowManager.LayoutParams panelLp;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (projection != null) {
            return START_NOT_STICKY;
        }

        Notification n = buildNotification();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } else {
            startForeground(1, n);
        }

        Ui.init(this);
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        thread = new HandlerThread("scan");
        thread.start();
        bg = new Handler(thread.getLooper());
        recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);

        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        Intent data = intent.getParcelableExtra("data");
        projection = mpm.getMediaProjection(intent.getIntExtra("code", 0), data);
        if (projection == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        projection.registerCallback(new MediaProjection.Callback() {
            @Override
            public void onStop() {
                stopSelf();
            }
        }, main);

        DisplayMetrics m = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        width = m.widthPixels;
        height = m.heightPixels;
        dpi = m.densityDpi;

        display = projection.createVirtualDisplay("floatingapp", width, height, dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, null, null, null);

        showBubble();
        return START_NOT_STICKY;
    }

    private Notification buildNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Sanzora Flow", NotificationManager.IMPORTANCE_LOW));
        Intent stop = new Intent(this, OverlayService.class).setAction(ACTION_STOP);
        PendingIntent pi = PendingIntent.getService(this, 0, stop,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_search)
                .setContentTitle("Sanzora Flow aktif")
                .setContentText("Ketuk gelembung mengambang untuk scan")
                .addAction(new Notification.Action.Builder(0, "Matikan", pi).build())
                .setOngoing(true)
                .build();
    }

    private WindowManager.LayoutParams overlayParams(int w, int h, int flags) {
        return new WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                flags | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
    }

    private void showBubble() {
        bubbleLp = overlayParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        bubbleLp.gravity = Gravity.TOP | Gravity.START;
        bubbleLp.x = Ui.ui(4f);
        bubbleLp.y = height / 3;
        bubble = new BubbleView(this, wm, bubbleLp, this::startScan);
        wm.addView(bubble, bubbleLp);
    }

    private void startScan() {
        if (busy) {
            return;
        }
        busy = true;
        bubble.setVisibility(View.INVISIBLE);
        if (panel != null) {
            panel.hideForCapture();
        }
        main.postDelayed(this::capture, 300);
    }

    private void capture() {
        gotFrame = false;
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
        final ImageReader current = reader;
        current.setOnImageAvailableListener(r -> {
            if (gotFrame) {
                return;
            }
            Image img = null;
            try {
                img = r.acquireLatestImage();
                if (img == null) {
                    return;
                }
                gotFrame = true;
                final Bitmap bmp = toBitmap(img);
                final Bitmap blur = Ui.blurred(bmp);
                main.post(() -> onFrame(bmp, blur));
            } catch (Exception e) {
                gotFrame = true;
                main.post(() -> fail("Gagal mengambil layar"));
            } finally {
                if (img != null) {
                    img.close();
                }
            }
        }, bg);
        display.setSurface(current.getSurface());
        main.postDelayed(() -> {
            if (busy && !gotFrame && selector == null) {
                gotFrame = true;
                fail("Layar tidak terambil, coba lagi");
            }
        }, 3000);
    }

    private Bitmap toBitmap(Image img) {
        Image.Plane plane = img.getPlanes()[0];
        int rowWidth = plane.getRowStride() / plane.getPixelStride();
        Bitmap full = Bitmap.createBitmap(rowWidth, img.getHeight(), Bitmap.Config.ARGB_8888);
        full.copyPixelsFromBuffer(plane.getBuffer());
        if (rowWidth == img.getWidth()) {
            return full;
        }
        Bitmap cropped = Bitmap.createBitmap(full, 0, 0, img.getWidth(), img.getHeight());
        full.recycle();
        return cropped;
    }

    private void releaseReader() {
        try {
            display.setSurface(null);
        } catch (Exception ignored) {
            return;
        } finally {
            if (reader != null) {
                reader.close();
                reader = null;
            }
        }
    }

    private void onFrame(Bitmap bmp, Bitmap blur) {
        releaseReader();
        selector = new SelectionView(this, bmp, blur, new SelectionView.Callback() {
            @Override
            public void onRegion(Rect region) {
                main.post(() -> {
                    closeSelector();
                    recognize(bmp, region);
                });
            }

            @Override
            public void onCancel() {
                main.post(() -> {
                    closeSelector();
                    restore();
                });
            }
        });
        WindowManager.LayoutParams lp = overlayParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        wm.addView(selector, lp);
    }

    private void closeSelector() {
        removeView(selector);
        selector = null;
    }

    private void recognize(Bitmap bmp, Rect r) {
        Bitmap crop = Bitmap.createBitmap(bmp, r.left, r.top, r.width(), r.height());
        recognizer.process(InputImage.fromBitmap(crop, 0))
                .addOnSuccessListener(result -> {
                    String q = clean(result.getText());
                    if (q.isEmpty()) {
                        fail("Teks tidak terdeteksi");
                    } else {
                        showBrowser(q);
                    }
                })
                .addOnFailureListener(e -> fail("OCR gagal"));
    }

    private String clean(String raw) {
        String s = raw.replaceAll("\\s+", " ").trim();
        if (s.length() > MAX_QUERY) {
            s = s.substring(0, MAX_QUERY);
            int cut = s.lastIndexOf(' ');
            if (cut > 0) {
                s = s.substring(0, cut);
            }
        }
        return s;
    }

    private void fail(String msg) {
        releaseReader();
        closeSelector();
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        restore();
    }

    private void restore() {
        busy = false;
        if (bubble != null) {
            bubble.setVisibility(View.VISIBLE);
        }
        if (panel != null) {
            panel.reveal();
        }
    }

    private void showBrowser(String q) {
        if (panel == null) {
            panelLp = overlayParams(0, 0,
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            panelLp.gravity = Gravity.TOP | Gravity.START;
            panelLp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN;
            boolean blur = false;
            if (Build.VERSION.SDK_INT >= 31 && wm.isCrossWindowBlurEnabled()) {
                panelLp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
                panelLp.setBlurBehindRadius(Ui.ui(34f));
                blur = true;
            }
            Context themed = new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Light_NoActionBar);
            panel = new BrowserPanel(themed, wm, panelLp, blur, this::closeBrowser);
            wm.addView(panel, panelLp);
            panel.popIn();
        }
        panel.load(q);
        restore();
    }

    private void closeBrowser() {
        if (panel != null) {
            panel.destroy();
            removeView(panel);
            panel = null;
        }
    }

    private void removeView(View v) {
        if (v != null && v.isAttachedToWindow()) {
            try {
                wm.removeView(v);
            } catch (Exception ignored) {
                return;
            }
        }
    }

    @Override
    public void onDestroy() {
        removeView(bubble);
        removeView(selector);
        closeBrowser();
        if (reader != null) {
            reader.close();
        }
        if (display != null) {
            display.release();
        }
        if (projection != null) {
            projection.stop();
        }
        if (recognizer != null) {
            recognizer.close();
        }
        if (thread != null) {
            thread.quitSafely();
        }
        super.onDestroy();
    }
}
