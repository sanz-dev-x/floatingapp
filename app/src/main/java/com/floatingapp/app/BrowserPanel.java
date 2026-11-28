package com.floatingapp.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.EditorInfo;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

final class BrowserPanel extends LinearLayout {
    private final WindowManager wm;
    private final WindowManager.LayoutParams lp;
    private final GlassDrawable glass = new GlassDrawable(GlassDrawable.PANEL, Ui.u(34f));
    private final int blurPx;
    private EditText field;
    private WebView web;
    private GlassButton sizeButton;
    private boolean expanded;
    private ValueAnimator resize;

    private final OnTouchListener drag = new OnTouchListener() {
        private int startX;
        private int startY;
        private float touchX;
        private float touchY;

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    startX = lp.x;
                    startY = lp.y;
                    touchX = e.getRawX();
                    touchY = e.getRawY();
                    glass.flow(1000);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    int minY = Ui.top() - Ui.ui(6f);
                    int maxY = Ui.screenH() - Ui.ui(60f);
                    lp.x = startX + (int) (e.getRawX() - touchX);
                    lp.y = Math.max(minY, Math.min(maxY, startY + (int) (e.getRawY() - touchY)));
                    wm.updateViewLayout(BrowserPanel.this, lp);
                    return true;
                default:
                    return true;
            }
        }
    };

    BrowserPanel(Context c, WindowManager wm, WindowManager.LayoutParams lp, boolean blur, Runnable onClose) {
        super(c);
        this.wm = wm;
        this.lp = lp;
        this.blurPx = blur ? Ui.ui(34f) : 0;
        glass.setBackdropBlur(blur);
        setBackground(glass);
        setOrientation(VERTICAL);

        View grab = new View(c) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            protected void onDraw(Canvas cv) {
                p.setColor(0x55000000);
                float w = Ui.u(38f);
                float h = Ui.u(5f);
                float cx = getWidth() / 2f;
                float cy = getHeight() / 2f;
                cv.drawRoundRect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f, h / 2f, h / 2f, p);
            }
        };
        grab.setOnTouchListener(drag);
        addView(grab, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.ui(28f)));

        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.ui(12f), 0, Ui.ui(12f), 0);

        GlassButton back = new GlassButton(c, GlassButton.BACK, false);
        back.setOnClickListener(v -> {
            if (web.canGoBack()) {
                web.goBack();
            }
        });

        LinearLayout box = new LinearLayout(c);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(new GlassDrawable(GlassDrawable.INSET, -1f));
        box.setPadding(Ui.ui(12f), 0, Ui.ui(16f), 0);
        GlassButton mag = new GlassButton(c, GlassButton.SEARCH, true);
        box.addView(mag, new LayoutParams(Ui.ui(26f), Ui.ui(26f)));
        field = new EditText(c);
        field.setBackground(null);
        field.setSingleLine(true);
        field.setPadding(Ui.ui(6f), 0, 0, 0);
        Ui.size(field, 15f);
        field.setTextColor(0xFF1C1C1E);
        field.setHint("Cari di Google");
        field.setHintTextColor(0x801C1C1E);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        field.setOnEditorActionListener((v, action, ev) -> {
            load(field.getText().toString());
            return true;
        });
        box.addView(field, new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        sizeButton = new GlassButton(c, GlassButton.EXPAND, false);
        sizeButton.setOnClickListener(v -> toggleSize());
        GlassButton close = new GlassButton(c, GlassButton.CLOSE, false);
        close.setOnClickListener(v -> onClose.run());

        row.addView(back, new LayoutParams(Ui.ui(42f), Ui.ui(42f)));
        LayoutParams boxLp = new LayoutParams(0, Ui.ui(42f), 1f);
        boxLp.setMargins(Ui.ui(8f), 0, Ui.ui(8f), 0);
        row.addView(box, boxLp);
        row.addView(sizeButton, new LayoutParams(Ui.ui(42f), Ui.ui(42f)));
        LayoutParams closeLp = new LayoutParams(Ui.ui(42f), Ui.ui(42f));
        closeLp.setMargins(Ui.ui(8f), 0, 0, 0);
        row.addView(close, closeLp);
        addView(row, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout holder = new FrameLayout(c);
        holder.setBackgroundColor(Color.WHITE);
        holder.setClipToOutline(true);
        holder.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.u(24f));
            }
        });
        web = new WebView(c);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient());
        holder.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LayoutParams holderLp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        holderLp.setMargins(Ui.ui(10f), Ui.ui(12f), Ui.ui(10f), Ui.ui(10f));
        addView(holder, holderLp);

        int[] t = targetFor(false);
        lp.width = t[0];
        lp.height = t[1];
        lp.x = t[2];
        lp.y = t[3];
    }

    private int[] targetFor(boolean exp) {
        int sw = Ui.screenW();
        int sh = Ui.screenH();
        int w = sw - Ui.ui(24f);
        if (exp) {
            int top = Ui.top() + Ui.ui(8f);
            return new int[]{w, sh - top - Ui.bottom() - Ui.ui(16f), Ui.ui(12f), top};
        }
        int h = (int) (sh * 0.52f);
        return new int[]{w, h, Ui.ui(12f), sh - Ui.bottom() - h - Ui.ui(16f)};
    }

    private void toggleSize() {
        expanded = !expanded;
        sizeButton.setIcon(expanded ? GlassButton.COLLAPSE : GlassButton.EXPAND);
        final int[] to = targetFor(expanded);
        final int fromH = lp.height;
        final int fromY = lp.y;
        final int fromX = lp.x;
        if (resize != null) {
            resize.cancel();
        }
        glass.flow(1000);
        resize = ValueAnimator.ofFloat(0f, 1f);
        resize.setDuration(480);
        resize.setInterpolator(new OvershootInterpolator(0.9f));
        resize.addUpdateListener(a -> {
            float f = (Float) a.getAnimatedValue();
            lp.height = fromH + Math.round((to[1] - fromH) * f);
            lp.y = fromY + Math.round((to[3] - fromY) * f);
            lp.x = fromX + Math.round((to[2] - fromX) * f);
            wm.updateViewLayout(this, lp);
        });
        resize.start();
    }

    void load(String q) {
        String s = q.trim();
        if (s.isEmpty()) {
            return;
        }
        field.setText(s);
        web.loadUrl("https://www.google.com/search?q=" + Uri.encode(s));
    }

    void popIn() {
        setPivotX(lp.width / 2f);
        setPivotY(lp.height);
        setAlpha(0f);
        setScaleX(0.88f);
        setScaleY(0.88f);
        animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(560)
                .setInterpolator(new OvershootInterpolator(1.5f)).start();
        glass.flow(1400);
    }

    void hideForCapture() {
        setVisibility(INVISIBLE);
        if (Build.VERSION.SDK_INT >= 31 && blurPx > 0) {
            lp.setBlurBehindRadius(0);
            wm.updateViewLayout(this, lp);
        }
    }

    void reveal() {
        setVisibility(VISIBLE);
        if (Build.VERSION.SDK_INT >= 31 && blurPx > 0) {
            lp.setBlurBehindRadius(blurPx);
            wm.updateViewLayout(this, lp);
        }
    }

    void destroy() {
        if (resize != null) {
            resize.cancel();
        }
        web.stopLoading();
        web.destroy();
    }
}
