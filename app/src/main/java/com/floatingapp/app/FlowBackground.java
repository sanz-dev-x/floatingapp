package com.floatingapp.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

final class FlowBackground extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] colors = {0xFF4F8CFF, 0xFFB06BFF, 0xFFFF7BAC, 0xFF3CD6C8, 0xFFFFB86B};
    private final Shader[] blobs = new Shader[5];
    private Shader base;
    private float radius;
    private float time;
    private long last;
    private boolean running;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            running = false;
            if (!isAttachedToWindow()) {
                return;
            }
            long now = SystemClock.uptimeMillis();
            time += Math.min(0.05f, (now - last) / 1000f);
            last = now;
            invalidate();
            schedule();
        }
    };

    FlowBackground(Context c) {
        super(c);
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
        schedule();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        running = false;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        base = new LinearGradient(0, 0, 0, h, 0xFFE4EEFF, 0xFFFFF0F5, Shader.TileMode.CLAMP);
        radius = Math.max(w, h) * 0.42f;
        for (int i = 0; i < blobs.length; i++) {
            int rgb = colors[i] & 0xFFFFFF;
            blobs[i] = new RadialGradient(0, 0, radius, 0xB0000000 | rgb, rgb, Shader.TileMode.CLAMP);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        if (base == null) {
            return;
        }
        float w = getWidth();
        float h = getHeight();
        paint.setShader(base);
        c.drawRect(0, 0, w, h, paint);
        for (int i = 0; i < blobs.length; i++) {
            float x = w * (0.5f + 0.42f * (float) Math.sin(time * 0.35f + i * 1.7f));
            float y = h * (0.5f + 0.4f * (float) Math.cos(time * 0.27f + i * 2.3f));
            c.save();
            c.translate(x, y);
            paint.setShader(blobs[i]);
            c.drawCircle(0, 0, radius, paint);
            c.restore();
        }
    }
}
