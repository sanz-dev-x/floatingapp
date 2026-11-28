package com.floatingapp.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

final class GlassButton extends View {
    static final int NONE = -1;
    static final int BACK = 0;
    static final int CLOSE = 1;
    static final int EXPAND = 2;
    static final int COLLAPSE = 3;
    static final int SEARCH = 4;

    private final GlassDrawable glass;
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final String label;
    private final int labelColor;
    private int icon;
    private boolean down;

    GlassButton(Context c, int icon, boolean plain) {
        this(c, icon, plain, null, 0, 0xFF1C1C1E);
    }

    GlassButton(Context c, String label, int tint, int labelColor) {
        this(c, NONE, false, label, tint, labelColor);
    }

    private GlassButton(Context c, int icon, boolean plain, String label, int tint, int labelColor) {
        super(c);
        this.icon = icon;
        this.label = label;
        this.labelColor = labelColor;
        if (plain) {
            glass = null;
        } else {
            glass = new GlassDrawable(GlassDrawable.PANEL, -1f);
            glass.setCallback(this);
            if (tint != 0) {
                glass.setGlassTint(tint);
            }
        }
        ink.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        ink.setTextAlign(Paint.Align.CENTER);
    }

    void setIcon(int icon) {
        this.icon = icon;
        invalidate();
    }

    @Override
    protected boolean verifyDrawable(Drawable who) {
        return who == glass || super.verifyDrawable(who);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (glass != null) {
            glass.setBounds(0, 0, w, h);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        if (glass != null) {
            glass.draw(c);
        }
        if (label != null) {
            ink.setStyle(Paint.Style.FILL);
            ink.setColor(labelColor);
            ink.setTextSize(Ui.u(17f));
            Paint.FontMetrics fm = ink.getFontMetrics();
            c.drawText(label, getWidth() / 2f, getHeight() / 2f - (fm.ascent + fm.descent) / 2f, ink);
            return;
        }
        float s = Math.min(getWidth(), getHeight()) * 0.44f / 24f;
        c.save();
        c.translate(getWidth() / 2f - 12f * s, getHeight() / 2f - 12f * s);
        c.scale(s, s);
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth(2.3f);
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setStrokeJoin(Paint.Join.ROUND);
        ink.setColor(0xD91C1C1E);
        path.reset();
        switch (icon) {
            case BACK:
                path.moveTo(14.5f, 5.5f);
                path.lineTo(8f, 12f);
                path.lineTo(14.5f, 18.5f);
                break;
            case CLOSE:
                path.moveTo(7f, 7f);
                path.lineTo(17f, 17f);
                path.moveTo(17f, 7f);
                path.lineTo(7f, 17f);
                break;
            case EXPAND:
                path.moveTo(14f, 10f);
                path.lineTo(19f, 5f);
                path.moveTo(14f, 5f);
                path.lineTo(19f, 5f);
                path.lineTo(19f, 10f);
                path.moveTo(10f, 14f);
                path.lineTo(5f, 19f);
                path.moveTo(10f, 19f);
                path.lineTo(5f, 19f);
                path.lineTo(5f, 14f);
                break;
            case COLLAPSE:
                path.moveTo(14f, 10f);
                path.lineTo(19f, 5f);
                path.moveTo(14f, 5f);
                path.lineTo(14f, 10f);
                path.lineTo(19f, 10f);
                path.moveTo(10f, 14f);
                path.lineTo(5f, 19f);
                path.moveTo(10f, 19f);
                path.lineTo(10f, 14f);
                path.lineTo(5f, 14f);
                break;
            case SEARCH:
                path.addCircle(10.5f, 10.5f, 5.5f, Path.Direction.CW);
                path.moveTo(14.6f, 14.6f);
                path.lineTo(19f, 19f);
                break;
            default:
                break;
        }
        c.drawPath(path, ink);
        c.restore();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (glass == null) {
            return false;
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                down = true;
                animate().scaleX(0.9f).scaleY(0.9f).setDuration(110)
                        .setInterpolator(new DecelerateInterpolator()).start();
                glass.flow(900);
                return true;
            case MotionEvent.ACTION_UP:
                boolean inside = e.getX() >= 0 && e.getX() <= getWidth()
                        && e.getY() >= 0 && e.getY() <= getHeight();
                release();
                if (down && inside) {
                    performClick();
                }
                down = false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                release();
                down = false;
                return true;
            default:
                return true;
        }
    }

    private void release() {
        animate().scaleX(1f).scaleY(1f).setDuration(460)
                .setInterpolator(new OvershootInterpolator(3.4f)).start();
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
