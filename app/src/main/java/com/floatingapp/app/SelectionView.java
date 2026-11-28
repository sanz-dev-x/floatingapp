package com.floatingapp.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

final class SelectionView extends View {
    interface Callback {
        void onRegion(Rect region);

        void onCancel();
    }

    private final Bitmap bmp;
    private final Bitmap blur;
    private final Callback callback;
    private final Paint filter = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect dst = new Rect();
    private final RectF sel = new RectF();
    private final RectF hint = new RectF();
    private final RectF full = new RectF();
    private final RectF cancel = new RectF();
    private final RectF tmp = new RectF();
    private final Path clip = new Path();
    private final GlassDrawable lensGlass = new GlassDrawable(GlassDrawable.LENS, Ui.u(18f));
    private final GlassDrawable hintGlass = new GlassDrawable(GlassDrawable.PANEL, -1f);
    private final GlassDrawable fullGlass = new GlassDrawable(GlassDrawable.PANEL, -1f);
    private final GlassDrawable cancelGlass = new GlassDrawable(GlassDrawable.PANEL, -1f);
    private final long t0 = SystemClock.uptimeMillis();
    private final float lensRad = Ui.u(18f);
    private Lens lens;
    private float x0;
    private float y0;
    private float x1;
    private float y1;
    private boolean dragging;
    private boolean hasA;
    private int pressedButton;
    private final GlassDrawable marker = new GlassDrawable(GlassDrawable.PANEL, -1f);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);

    SelectionView(Context c, Bitmap bmp, Bitmap blur, Callback callback) {
        super(c);
        this.bmp = bmp;
        this.blur = blur;
        this.callback = callback;
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(0xE61C1C1E);
        hintGlass.setBackdropBlur(true);
        fullGlass.setBackdropBlur(true);
        cancelGlass.setBackdropBlur(true);
        lensGlass.setCallback(this);
        marker.setBackdropBlur(true);
        dot.setColor(0xFF0A84FF);
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                lens = new Lens(bmp);
            } catch (Throwable e) {
                lens = null;
            }
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        dst.set(0, 0, w, h);
        if (lens != null) {
            lens.fit(w, h);
        }
        text.setTextSize(Ui.u(15f));
        float hintW = text.measureText("Ketuk sudut kanan bawah") + Ui.u(48f);
        float top = Ui.top() + Ui.u(10f);
        hint.set((w - hintW) / 2f, top, (w + hintW) / 2f, top + Ui.u(42f));
        float bh = Ui.u(52f);
        float gap = Ui.u(12f);
        float fullW = Ui.u(158f);
        float cancelW = Ui.u(112f);
        float left = (w - (fullW + gap + cancelW)) / 2f;
        float bottom = h - Ui.bottom() - Ui.u(26f);
        full.set(left, bottom - bh, left + fullW, bottom);
        cancel.set(left + fullW + gap, bottom - bh, left + fullW + gap + cancelW, bottom);
    }

    private void fallbackLens(Canvas c) {
        clip.reset();
        clip.addRoundRect(sel, lensRad, lensRad, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        c.drawBitmap(bmp, null, dst, filter);
        c.restore();
    }

    private void pill(Canvas c, RectF r, String label, GlassDrawable g, boolean pressed) {
        tmp.set(r);
        if (pressed) {
            tmp.inset(r.width() * 0.03f, r.height() * 0.05f);
        }
        float rad = tmp.height() / 2f;
        clip.reset();
        clip.addRoundRect(tmp, rad, rad, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        c.drawBitmap(blur, null, dst, filter);
        c.drawColor(0x2EFFFFFF);
        c.restore();
        g.setBounds(Math.round(tmp.left), Math.round(tmp.top), Math.round(tmp.right), Math.round(tmp.bottom));
        g.draw(c);
        text.setTextSize(Ui.u(15f));
        Paint.FontMetrics fm = text.getFontMetrics();
        c.drawText(label, tmp.centerX(), tmp.centerY() - (fm.ascent + fm.descent) / 2f, text);
    }

    @Override
    protected void onDraw(Canvas c) {
        float tt = (SystemClock.uptimeMillis() - t0) / 1000f;
        c.drawBitmap(bmp, null, dst, filter);
        c.drawColor(0x66000000);
        if (dragging) {
            sel.set(Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1), Math.max(y0, y1));
            if (lens != null) {
                try {
                    lens.draw(c, sel, lensRad, tt);
                } catch (Throwable e) {
                    lens = null;
                    fallbackLens(c);
                }
            } else {
                fallbackLens(c);
            }
            lensGlass.setBounds(Math.round(sel.left), Math.round(sel.top),
                    Math.round(sel.right), Math.round(sel.bottom));
            lensGlass.setPhase(tt * 1.6f);
            lensGlass.draw(c);
            postInvalidateOnAnimation();
        }
        if (hasA) {
            float m = Ui.u(30f);
            marker.setBounds(Math.round(x0 - m / 2f), Math.round(y0 - m / 2f),
                    Math.round(x0 + m / 2f), Math.round(y0 + m / 2f));
            marker.draw(c);
            c.drawCircle(x0, y0, Ui.u(4.5f), dot);
        }
        String hintText = dragging ? "Lepas untuk mencari"
                : (hasA ? "Ketuk sudut kanan bawah" : "Ketuk sudut kiri atas");
        pill(c, hint, hintText, hintGlass, false);
        pill(c, full, "Seluruh layar", fullGlass, pressedButton == 1);
        pill(c, cancel, hasA ? "Ulang" : "Batal", cancelGlass, pressedButton == 2);
    }

    private int buttonAt(float x, float y) {
        if (full.contains(x, y)) {
            return 1;
        }
        if (cancel.contains(x, y)) {
            return 2;
        }
        return 0;
    }

    private Rect toBitmap(RectF r) {
        float sx = bmp.getWidth() / (float) getWidth();
        float sy = bmp.getHeight() / (float) getHeight();
        Rect out = new Rect((int) (r.left * sx), (int) (r.top * sy), (int) (r.right * sx), (int) (r.bottom * sy));
        if (!out.intersect(0, 0, bmp.getWidth(), bmp.getHeight()) || out.isEmpty()) {
            return null;
        }
        return out;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressedButton = buttonAt(e.getX(), e.getY());
                if (pressedButton == 0) {
                    if (!hasA) {
                        x0 = e.getX();
                        y0 = e.getY();
                        hasA = true;
                        marker.flow(900);
                    } else {
                        x1 = e.getX();
                        y1 = e.getY();
                        dragging = true;
                    }
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    x1 = e.getX();
                    y1 = e.getY();
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (pressedButton != 0) {
                    int hit = buttonAt(e.getX(), e.getY());
                    int which = pressedButton;
                    pressedButton = 0;
                    invalidate();
                    if (hit == which) {
                        if (which == 1) {
                            callback.onRegion(new Rect(0, 0, bmp.getWidth(), bmp.getHeight()));
                        } else if (hasA) {
                            hasA = false;
                            invalidate();
                        } else {
                            callback.onCancel();
                        }
                    }
                    return true;
                }
                if (dragging) {
                    dragging = false;
                    x1 = e.getX();
                    y1 = e.getY();
                    sel.set(Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1), Math.max(y0, y1));
                    invalidate();
                    if (sel.width() >= Ui.u(24f) && sel.height() >= Ui.u(24f)) {
                        Rect r = toBitmap(sel);
                        if (r != null) {
                            callback.onRegion(r);
                        }
                    } else {
                        x0 = e.getX();
                        y0 = e.getY();
                        marker.flow(900);
                    }
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressedButton = 0;
                dragging = false;
                invalidate();
                return true;
            default:
                return false;
        }
    }
}
