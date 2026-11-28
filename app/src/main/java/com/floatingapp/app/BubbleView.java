package com.floatingapp.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;

final class BubbleView extends View {
    private static final String NAME = "Sanzora Flow";

    private final WindowManager wm;
    private final WindowManager.LayoutParams lp;
    private final Runnable onTap;
    private final GlassDrawable glass = new GlassDrawable(GlassDrawable.PANEL, -1f);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF body = new RectF();
    private final float pad;
    private final float bodyW;
    private final float bodyH;

    private long last;
    private float time;
    private float stretch;
    private float dStretch;
    private float press = 1f;
    private float dPress;
    private float vx;
    private float vy;
    private float lx;
    private float ly;
    private float angle;
    private float ripple = -1f;
    private boolean pressed;
    private boolean moved;
    private boolean running;
    private int startX;
    private int startY;
    private float touchX;
    private float touchY;
    private float lastX;
    private float lastY;
    private ValueAnimator snap;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            running = false;
            if (!isAttachedToWindow() || getVisibility() != VISIBLE) {
                return;
            }
            long now = SystemClock.uptimeMillis();
            float dt = Math.min(0.033f, (now - last) / 1000f);
            last = now;
            time += dt;
            float speed = (float) Math.hypot(vx, vy);
            float target = Math.min(0.26f, speed / Ui.u(34f));
            dStretch += (300f * (target - stretch) - 15f * dStretch) * dt;
            stretch += dStretch * dt;
            float pressTarget = pressed ? 0.93f : 1f;
            dPress += (320f * (pressTarget - press) - 13f * dPress) * dt;
            press += dPress * dt;
            float k = Math.min(1f, dt * 9f);
            lx += (clamp(-vx / Ui.u(8f)) - lx) * k;
            ly += (clamp(-vy / Ui.u(8f)) - ly) * k;
            float decay = Math.max(0f, 1f - dt * 7f);
            vx *= decay;
            vy *= decay;
            if (speed > 2f) {
                angle = (float) Math.toDegrees(Math.atan2(vy, vx));
            }
            if (ripple >= 0f) {
                ripple += dt / 0.75f;
                if (ripple > 1f) {
                    ripple = -1f;
                }
            }
            glass.setPhase(time * 0.8f);
            glass.setLight(lx, ly);
            invalidate();
            schedule();
        }
    };

    BubbleView(Context c, WindowManager wm, WindowManager.LayoutParams lp, Runnable onTap) {
        super(c);
        this.wm = wm;
        this.lp = lp;
        this.onTap = onTap;
        text.setTextSize(Ui.u(15f));
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        text.setLetterSpacing(0.02f);
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(0xE61C1C1E);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(Ui.u(2f));
        ring.setColor(0xFFFFFFFF);
        pad = Ui.u(20f);
        bodyH = Ui.u(46f);
        bodyW = text.measureText(NAME) + Ui.u(44f);
        glass.setCallback(this);
    }

    private static float clamp(float v) {
        return Math.max(-1f, Math.min(1f, v));
    }

    @Override
    protected boolean verifyDrawable(Drawable who) {
        return who == glass || super.verifyDrawable(who);
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension((int) (bodyW + pad * 2f), (int) (bodyH + pad * 2f));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        glass.setBounds((int) pad, (int) pad, (int) (pad + bodyW), (int) (pad + bodyH));
    }

    private void schedule() {
        if (!running) {
            running = true;
            postOnAnimation(tick);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        last = SystemClock.uptimeMillis();
        glass.flow(1600);
        schedule();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        running = false;
        if (snap != null) {
            snap.cancel();
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changed, int visibility) {
        super.onVisibilityChanged(changed, visibility);
        if (visibility == VISIBLE && isAttachedToWindow()) {
            last = SystemClock.uptimeMillis();
            schedule();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        float cx = w / 2f;
        float cy = h / 2f;
        body.set(pad, pad, w - pad, h - pad);
        float rad = bodyH / 2f;
        float sc = press * (1f + 0.012f * (float) Math.sin(time * 1.7f));
        c.save();
        c.rotate(angle, cx, cy);
        c.scale(sc * (1f + stretch), sc * (1f - stretch * 0.55f), cx, cy);
        c.rotate(-angle, cx, cy);
        GlassDrawable.shadow(c, body, rad, Ui.u(13f), 46);
        glass.draw(c);
        Paint.FontMetrics fm = text.getFontMetrics();
        c.drawText(NAME, cx, cy - (fm.ascent + fm.descent) / 2f, text);
        c.restore();
        if (ripple >= 0f) {
            ring.setAlpha((int) (150f * (1f - ripple)));
            float e = pad * 0.9f * ripple;
            c.drawRoundRect(body.left - e, body.top - e, body.right + e, body.bottom + e,
                    rad + e, rad + e, ring);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (snap != null) {
                    snap.cancel();
                }
                pressed = true;
                moved = false;
                startX = lp.x;
                startY = lp.y;
                touchX = e.getRawX();
                touchY = e.getRawY();
                lastX = touchX;
                lastY = touchY;
                glass.flow(1100);
                schedule();
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = e.getRawX() - touchX;
                float dy = e.getRawY() - touchY;
                if (!moved && Math.hypot(dx, dy) > Ui.u(7f)) {
                    moved = true;
                }
                if (moved) {
                    vx = vx * 0.4f + (e.getRawX() - lastX) * 0.6f;
                    vy = vy * 0.4f + (e.getRawY() - lastY) * 0.6f;
                    int minY = Ui.top() - (int) pad;
                    int maxY = Ui.screenH() - Ui.bottom() - (int) (bodyH + pad);
                    lp.x = startX + (int) dx;
                    lp.y = Math.max(minY, Math.min(maxY, startY + (int) dy));
                    updateLayout();
                }
                lastX = e.getRawX();
                lastY = e.getRawY();
                return true;
            case MotionEvent.ACTION_UP:
                pressed = false;
                if (moved) {
                    snapToEdge();
                } else {
                    ripple = 0f;
                    onTap.run();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressed = false;
                if (moved) {
                    snapToEdge();
                }
                return true;
            default:
                return false;
        }
    }

    private void updateLayout() {
        if (isAttachedToWindow()) {
            wm.updateViewLayout(this, lp);
        }
    }

    private void snapToEdge() {
        boolean left = lp.x + pad + bodyW / 2f < Ui.screenW() / 2f;
        final int fromX = lp.x;
        final int toX = Math.round(left ? Ui.u(10f) - pad : Ui.screenW() - Ui.u(10f) - pad - bodyW);
        snap = ValueAnimator.ofFloat(0f, 1f);
        snap.setDuration(560);
        snap.setInterpolator(new OvershootInterpolator(1.3f));
        snap.addUpdateListener(a -> {
            float f = (Float) a.getAnimatedValue();
            int nx = fromX + Math.round((toX - fromX) * f);
            vx = (nx - lp.x) * 0.8f;
            lp.x = nx;
            updateLayout();
        });
        snap.start();
    }
}
