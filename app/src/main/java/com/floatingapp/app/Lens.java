package com.floatingapp.app;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;

final class Lens {
    private static final String SRC = """
            uniform shader image;
            uniform float4 box;
            uniform float radius;
            uniform float time;
            uniform float depth;
            uniform float amp;

            half4 main(float2 p) {
                float2 c = (box.xy + box.zw) * 0.5;
                float2 hs = (box.zw - box.xy) * 0.5;
                float2 q = abs(p - c) - hs + float2(radius);
                float d = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius;
                float t = clamp(-d / depth, 0.0, 1.0);
                float edge = pow(1.0 - t, 2.4);
                float2 n = normalize(p - c + float2(0.001));
                float wob = 1.0 + 0.14 * sin(time * 2.4 + p.x * 0.02 + p.y * 0.015);
                float2 base = c + (p - c) / 1.07;
                float2 off = -n * edge * amp * wob;
                float2 uv = base + off;
                float r = image.eval(uv + off * 0.14).r;
                float g = image.eval(uv).g;
                float b = image.eval(uv - off * 0.14).b;
                float3 col = float3(r, g, b);
                col = mix(col, float3(1.0), edge * 0.22 + 0.04);
                return half4(half3(col), 1.0);
            }
            """;

    private final RuntimeShader shader = new RuntimeShader(SRC);
    private final BitmapShader source;
    private final Matrix matrix = new Matrix();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int bw;
    private final int bh;

    Lens(Bitmap bmp) {
        bw = bmp.getWidth();
        bh = bmp.getHeight();
        source = new BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        shader.setInputShader("image", source);
        shader.setFloatUniform("depth", Ui.u(18f));
        shader.setFloatUniform("amp", Ui.u(13f));
        paint.setShader(shader);
    }

    void fit(int vw, int vh) {
        matrix.setScale(vw / (float) bw, vh / (float) bh);
        source.setLocalMatrix(matrix);
        shader.setInputShader("image", source);
    }

    void draw(Canvas c, RectF r, float radius, float time) {
        shader.setFloatUniform("box", r.left, r.top, r.right, r.bottom);
        shader.setFloatUniform("radius", radius);
        shader.setFloatUniform("time", time);
        c.drawRoundRect(r, radius, radius, paint);
    }
}
