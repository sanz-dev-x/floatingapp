package com.floatingapp.app;

import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

final class LinearParams {
    private LinearParams() {
    }

    static void add(LinearLayout parent, View child, float topMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.ui(topMargin);
        parent.addView(child, lp);
    }

    static void addButton(LinearLayout parent, View child, float topMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.ui(54f));
        lp.topMargin = Ui.ui(topMargin);
        parent.addView(child, lp);
    }
}
