package com.floatingapp.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.WindowManager;
import android.widget.TextView;

final class Ui {
    private static float unit = 2.6f;
    private static int statusH;
    private static int navH;
    private static int screenW = 1080;
    private static int screenH = 2400;

    private Ui() {
    }

    static void init(Context c) {
        WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        DisplayMetrics m = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        screenW = m.widthPixels;
        screenH = m.heightPixels;
        unit = Math.max(1.6f, Math.min(3.4f, Math.min(screenW, screenH) / 411f));
        statusH = systemDimen(c, "status_bar_height");
        navH = systemDimen(c, "navigation_bar_height");
    }

    private static int systemDimen(Context c, String name) {
        int id = c.getResources().getIdentifier(name, "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : 0;
    }

    static float u(float v) {
        return v * unit;
    }

    static int ui(float v) {
        return Math.round(v * unit);
    }

    static int top() {
        return Math.max(statusH, ui(24));
    }

    static int bottom() {
        return navH;
    }

    static int screenW() {
        return screenW;
    }

    static int screenH() {
        return screenH;
    }

    static void size(TextView t, float v) {
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, u(v));
    }

    static Bitmap blurred(Bitmap src) {
        int w = Math.max(16, src.getWidth() / 14);
        int h = Math.max(16, src.getHeight() / 14);
        Bitmap small = Bitmap.createScaledBitmap(src, w, h, true);
        Bitmap out = small.copy(Bitmap.Config.ARGB_8888, true);
        int[] a = new int[w * h];
        int[] b = new int[w * h];
        out.getPixels(a, 0, w, 0, 0, w, h);
        for (int i = 0; i < 3; i++) {
            box(a, b, w, h, 2, true);
            box(b, a, w, h, 2, false);
        }
        out.setPixels(a, 0, w, 0, 0, w, h);
        return out;
    }

    private static void box(int[] src, int[] dst, int w, int h, int r, boolean horizontal) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int sr = 0;
                int sg = 0;
                int sb = 0;
                int n = 0;
                for (int k = -r; k <= r; k++) {
                    int xx = horizontal ? x + k : x;
                    int yy = horizontal ? y : y + k;
                    if (xx < 0 || xx >= w || yy < 0 || yy >= h) {
                        continue;
                    }
                    int p = src[yy * w + xx];
                    sr += (p >> 16) & 255;
                    sg += (p >> 8) & 255;
                    sb += p & 255;
                    n++;
                }
                dst[y * w + x] = 0xFF000000 | ((sr / n) << 16) | ((sg / n) << 8) | (sb / n);
            }
        }
    }
}
