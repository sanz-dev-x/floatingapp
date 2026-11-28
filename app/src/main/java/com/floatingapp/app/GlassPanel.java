package com.floatingapp.app;

import android.content.Context;
import android.widget.LinearLayout;

final class GlassPanel extends LinearLayout {
    private final GlassDrawable glass;

    GlassPanel(Context c, float radius, boolean light) {
        super(c);
        glass = new GlassDrawable(GlassDrawable.PANEL, radius);
        glass.setBackdropBlur(light);
        setBackground(glass);
        setOrientation(VERTICAL);
    }

    void flow(long ms) {
        glass.flow(ms);
    }
}
