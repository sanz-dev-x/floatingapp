package com.floatingapp.app;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.animation.DecelerateInterpolator;

final class GlassDrawable extends Drawable {
    static final int PANEL = 0;
    static final int INSET = 1;
    static final int LENS = 2;

    private static final Paint SHADOW = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF SHADOW_RECT = new RectF();

    private final int style;
    private final float radius;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF inner = new RectF();
    private final Path clip = new Path();
    private final Matrix causticM = new Matrix();
    private final Matrix sheenM = new Matrix();
    private Shader fill;
    private Shader caustic;
    private Shader sheen;
    private Shader rim;
    private Shader arc;
    private Shader tintShader;
    private int tint;
    private float phase;
    private float lightX;
    private float lightY;
    private float rad;
    private boolean blur;
    private int alpha = 255;
    private ValueAnimator anim;

    GlassDrawable(int style, float radius) {
        this.style = style;
        this.radius = radius;
    }

    void setBackdropBlur(boolean on) {
        if (blur != on) {
            blur = on;
            build();
            invalidateSelf();
        }
    }

    void setGlassTint(int color) {
        tint = color;
        build();
        invalidateSelf();
    }

    void setPhase(float p) {
        phase = p;
        invalidateSelf();
    }

    void setLight(float x, float y) {
        lightX = x;
        lightY = y;
        invalidateSelf();
    }

    void flow(long ms) {
        if (anim != null) {
            anim.cancel();
        }
        anim = ValueAnimator.ofFloat(phase, phase + 6.2832f);
        anim.setDuration(ms);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(a -> setPhase((Float) a.getAnimatedValue()));
        anim.start();
    }

    private static int withAlpha(int color, int a) {
        return (a << 24) | (color & 0xFFFFFF);
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        super.onBoundsChange(bounds);
        build();
    }

    private void build() {
        rect.set(getBounds());
        if (rect.width() < 2f || rect.height() < 2f) {
            return;
        }
        float w = rect.width();
        float h = rect.height();
        rad = radius < 0f ? Math.min(w, h) / 2f : Math.min(radius, Math.min(w, h) / 2f);
        float t = Ui.u(1.6f);
        inner.set(rect);
        inner.inset(t * 1.6f, t * 1.6f);
        clip.reset();
        clip.addRoundRect(rect, rad, rad, Path.Direction.CW);
        if (style == INSET) {
            fill = new LinearGradient(0, rect.top, 0, rect.bottom, 0x24000000, 0x0C000000, Shader.TileMode.CLAMP);
            rim = new LinearGradient(0, rect.top, 0, rect.bottom,
                    new int[]{0x22000000, 0x00000000, 0x00FFFFFF, 0xB3FFFFFF},
                    new float[]{0f, 0.18f, 0.7f, 1f}, Shader.TileMode.CLAMP);
            caustic = null;
            sheen = null;
            arc = null;
        } else {
            int a1 = style == LENS ? 0x10 : (blur ? 0x66 : 0xD2);
            int a2 = style == LENS ? 0x06 : (blur ? 0x3C : 0xB4);
            fill = new LinearGradient(0, rect.top, 0, rect.bottom,
                    withAlpha(0xFFFFFF, a1), withAlpha(0xFFFFFF, a2), Shader.TileMode.CLAMP);
            rim = new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                    new int[]{0xF2FFFFFF, 0x2EFFFFFF, 0x00FFFFFF, 0x80FFFFFF},
                    new float[]{0f, 0.32f, 0.66f, 1f}, Shader.TileMode.CLAMP);
            caustic = new RadialGradient(rect.centerX(), rect.centerY(), Math.max(w, h) * 0.6f,
                    0x44FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
            sheen = new RadialGradient(rect.left + w * 0.2f, rect.top, Math.max(w, h) * 0.75f,
                    0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
            arc = new LinearGradient(rect.left + rad * 0.7f, 0, rect.right - rad * 0.7f, 0,
                    new int[]{0x00FFFFFF, 0xE6FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP);
        }
        tintShader = tint != 0
                ? new LinearGradient(0, rect.top, 0, rect.bottom,
                withAlpha(tint, 0xE6), withAlpha(tint, 0xB8), Shader.TileMode.CLAMP)
                : null;
    }

    @Override
    public void draw(Canvas c) {
        if (rect.width() < 2f || fill == null) {
            return;
        }
        float w = rect.width();
        float h = rect.height();
        float t = Ui.u(1.6f);
        int save = c.save();
        c.clipPath(clip);

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(tintShader != null ? tintShader : fill);
        paint.setAlpha(alpha);
        c.drawRect(rect, paint);

        if (caustic != null) {
            causticM.setTranslate((float) Math.cos(phase) * w * 0.26f + lightX * w * 0.18f,
                    (float) Math.sin(phase * 1.3f) * h * 0.2f + lightY * h * 0.18f);
            caustic.setLocalMatrix(causticM);
            paint.setShader(caustic);
            paint.setAlpha(alpha);
            c.drawRect(rect, paint);

            sheenM.setTranslate(lightX * w * 0.14f, lightY * h * 0.1f);
            sheen.setLocalMatrix(sheenM);
            paint.setShader(sheen);
            paint.setAlpha(alpha);
            c.drawRect(rect, paint);
        }

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(t * 2f);
        paint.setShader(rim);
        paint.setAlpha(alpha);
        c.drawRoundRect(rect, rad, rad, paint);

        paint.setShader(null);
        paint.setStrokeWidth(Ui.u(1f));
        paint.setColor(style == INSET ? 0x00000000 : 0x12000000);
        float ir = Math.max(0f, rad - t * 1.6f);
        c.drawRoundRect(inner, ir, ir, paint);

        if (arc != null && style == PANEL) {
            paint.setStrokeWidth(Ui.u(1.2f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setShader(arc);
            paint.setAlpha(alpha);
            float y = rect.top + t * 1.15f;
            c.drawLine(rect.left + rad * 0.7f, y, rect.right - rad * 0.7f, y, paint);
            paint.setStrokeCap(Paint.Cap.BUTT);
        }
        paint.setShader(null);
        c.restoreToCount(save);
    }

    static void shadow(Canvas c, RectF body, float rad, float spread, int strength) {
        SHADOW.setColor(0xFF000000);
        int n = 8;
        float lift = spread * 0.35f;
        for (int i = n; i >= 1; i--) {
            float e = spread * i / n;
            SHADOW_RECT.set(body.left - e, body.top - e + lift, body.right + e, body.bottom + e + lift);
            SHADOW.setAlpha((int) (strength / (float) n * (1f - (i - 1) / (float) n)));
            c.drawRoundRect(SHADOW_RECT, rad + e, rad + e, SHADOW);
        }
    }

    @Override
    public void setAlpha(int a) {
        alpha = a;
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        paint.setColorFilter(cf);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
