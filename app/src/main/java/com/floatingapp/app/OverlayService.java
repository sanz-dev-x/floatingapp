package com.floatingapp.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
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
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.net.URLEncoder;
import java.util.function.Consumer;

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
    private boolean expanded;

    private TextView bubble;
    private WindowManager.LayoutParams bubbleLp;
    private View selector;
    private LinearLayout browser;
    private WindowManager.LayoutParams browserLp;
    private WebView web;
    private EditText queryField;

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
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "floatingapp", NotificationManager.IMPORTANCE_LOW));
        Intent stop = new Intent(this, OverlayService.class).setAction(ACTION_STOP);
        PendingIntent pi = PendingIntent.getService(this, 0, stop,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_search)
                .setContentTitle("floatingapp aktif")
                .setContentText("Ketuk ikon mengambang untuk scan")
                .addAction(new Notification.Action.Builder(0, "Matikan", pi).build())
                .setOngoing(true)
                .build();
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private WindowManager.LayoutParams overlayParams(int w, int h, int flags) {
        return new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT);
    }

    private void showBubble() {
        bubble = new TextView(this);
        bubble.setText("\uD83D\uDD0D");
        bubble.setTextSize(22);
        bubble.setGravity(Gravity.CENTER);
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(0xFF1A73E8);
        bubble.setBackground(shape);

        bubbleLp = overlayParams(dp(56), dp(56),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        bubbleLp.gravity = Gravity.TOP | Gravity.START;
        bubbleLp.x = dp(12);
        bubbleLp.y = height / 3;

        bubble.setOnTouchListener(new View.OnTouchListener() {
            private int startX;
            private int startY;
            private float touchX;
            private float touchY;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = bubbleLp.x;
                        startY = bubbleLp.y;
                        touchX = e.getRawX();
                        touchY = e.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - touchX;
                        float dy = e.getRawY() - touchY;
                        if (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6)) {
                            moved = true;
                        }
                        if (moved) {
                            bubbleLp.x = startX + (int) dx;
                            bubbleLp.y = startY + (int) dy;
                            wm.updateViewLayout(bubble, bubbleLp);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) {
                            startScan();
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
        wm.addView(bubble, bubbleLp);
    }

    private void startScan() {
        if (busy) {
            return;
        }
        busy = true;
        bubble.setVisibility(View.INVISIBLE);
        if (browser != null) {
            browser.setVisibility(View.INVISIBLE);
        }
        main.postDelayed(this::capture, 250);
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
                main.post(() -> onFrame(bmp));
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

    private void onFrame(Bitmap bmp) {
        releaseReader();
        showSelector(bmp);
    }

    private void showSelector(Bitmap bmp) {
        FrameLayout layer = new FrameLayout(this);
        SelectView sv = new SelectView(bmp, region -> {
            closeSelector();
            recognize(bmp, region);
        });
        layer.addView(sv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        Button cancel = new Button(this);
        cancel.setText("Batal");
        cancel.setOnClickListener(v -> {
            closeSelector();
            restore();
        });
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        clp.topMargin = dp(40);
        clp.rightMargin = dp(12);
        layer.addView(cancel, clp);

        selector = layer;
        WindowManager.LayoutParams lp = overlayParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        wm.addView(selector, lp);
        Toast.makeText(this, "Seret area yang ingin dicari, atau ketuk untuk seluruh layar", Toast.LENGTH_SHORT).show();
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
        if (browser != null) {
            browser.setVisibility(View.VISIBLE);
        }
    }

    private void showBrowser(String q) {
        if (browser == null) {
            buildBrowser();
        }
        queryField.setText(q);
        search();
        restore();
    }

    private void buildBrowser() {
        browser = new LinearLayout(this);
        browser.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable frame = new GradientDrawable();
        frame.setColor(Color.WHITE);
        frame.setCornerRadius(dp(12));
        frame.setStroke(dp(1), 0xFFBBBBBB);
        browser.setBackground(frame);
        browser.setClipToOutline(true);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFFE8F0FE);

        TextView handle = barButton("\u2630");
        handle.setOnTouchListener(new View.OnTouchListener() {
            private int startX;
            private int startY;
            private float touchX;
            private float touchY;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = browserLp.x;
                        startY = browserLp.y;
                        touchX = e.getRawX();
                        touchY = e.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        browserLp.x = startX + (int) (e.getRawX() - touchX);
                        browserLp.y = startY + (int) (e.getRawY() - touchY);
                        wm.updateViewLayout(browser, browserLp);
                        return true;
                    default:
                        return false;
                }
            }
        });

        queryField = new EditText(this);
        queryField.setSingleLine(true);
        queryField.setTextSize(14);
        queryField.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        queryField.setOnEditorActionListener((v, action, ev) -> {
            search();
            return true;
        });

        TextView back = barButton("\u25C0");
        back.setOnClickListener(v -> {
            if (web.canGoBack()) {
                web.goBack();
            }
        });
        TextView size = barButton("\u2922");
        size.setOnClickListener(v -> {
            expanded = !expanded;
            applyBrowserSize();
            wm.updateViewLayout(browser, browserLp);
        });
        TextView close = barButton("\u2715");
        close.setOnClickListener(v -> closeBrowser());

        bar.addView(handle);
        bar.addView(queryField, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(back);
        bar.addView(size);
        bar.addView(close);

        web = new WebView(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient());

        browser.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        browser.addView(web, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        browserLp = overlayParams(0, 0, WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        browserLp.gravity = Gravity.TOP | Gravity.START;
        browserLp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN;
        applyBrowserSize();
        wm.addView(browser, browserLp);
    }

    private TextView barButton(String label) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(18);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(0xFF1A73E8);
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        return t;
    }

    private void applyBrowserSize() {
        browserLp.width = (int) (width * 0.94f);
        browserLp.height = (int) (height * (expanded ? 0.88f : 0.5f));
        browserLp.x = (width - browserLp.width) / 2;
        browserLp.y = (int) (height * (expanded ? 0.06f : 0.4f));
    }

    private void search() {
        String q = queryField.getText().toString().trim();
        if (q.isEmpty()) {
            return;
        }
        try {
            web.loadUrl("https://www.google.com/search?q=" + URLEncoder.encode(q, "UTF-8"));
        } catch (Exception e) {
            Toast.makeText(this, "Query tidak valid", Toast.LENGTH_SHORT).show();
        }
    }

    private void closeBrowser() {
        removeView(browser);
        if (web != null) {
            web.destroy();
            web = null;
        }
        browser = null;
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

    private class SelectView extends View {
        private final Bitmap bmp;
        private final Consumer<Rect> done;
        private final Paint dim = new Paint();
        private final Paint border = new Paint();
        private final Rect dst = new Rect();
        private float x0;
        private float y0;
        private float x1;
        private float y1;
        private boolean drag;

        SelectView(Bitmap bmp, Consumer<Rect> done) {
            super(OverlayService.this);
            this.bmp = bmp;
            this.done = done;
            dim.setColor(0x99000000);
            border.setColor(0xFF1A73E8);
            border.setStyle(Paint.Style.STROKE);
            border.setStrokeWidth(dp(2));
        }

        private RectF rect() {
            return new RectF(Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1), Math.max(y0, y1));
        }

        @Override
        protected void onDraw(Canvas c) {
            dst.set(0, 0, getWidth(), getHeight());
            c.drawBitmap(bmp, null, dst, null);
            c.drawRect(dst, dim);
            if (drag) {
                RectF r = rect();
                c.save();
                c.clipRect(r);
                c.drawBitmap(bmp, null, dst, null);
                c.restore();
                c.drawRect(r, border);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    x0 = e.getX();
                    y0 = e.getY();
                    x1 = x0;
                    y1 = y0;
                    drag = true;
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    x1 = e.getX();
                    y1 = e.getY();
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                    x1 = e.getX();
                    y1 = e.getY();
                    drag = false;
                    RectF r = rect();
                    Rect out;
                    if (r.width() < dp(24) || r.height() < dp(24)) {
                        out = new Rect(0, 0, bmp.getWidth(), bmp.getHeight());
                    } else {
                        float sx = bmp.getWidth() / (float) getWidth();
                        float sy = bmp.getHeight() / (float) getHeight();
                        out = new Rect((int) (r.left * sx), (int) (r.top * sy),
                                (int) (r.right * sx), (int) (r.bottom * sy));
                        if (!out.intersect(0, 0, bmp.getWidth(), bmp.getHeight()) || out.isEmpty()) {
                            out = new Rect(0, 0, bmp.getWidth(), bmp.getHeight());
                        }
                    }
                    done.accept(out);
                    return true;
                default:
                    return false;
            }
        }
    }
}
