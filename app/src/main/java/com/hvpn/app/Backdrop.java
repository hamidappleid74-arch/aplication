package com.hvpn.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/** Deep navy backdrop with a soft glow, faint grid and a stylised globe. */
final class Backdrop extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    Backdrop(Context c) {
        super(c);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    }

    @Override protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        p.setShader(new LinearGradient(0, 0, w * 0.4f, h, 0xFF061019, 0xFF0A2029, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, w, h, p);
        p.setShader(new RadialGradient(w * 0.5f, h * 0.28f, w * 0.85f,
                new int[]{0x5531D6E8, 0x2231D6E8, 0x00061019}, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, w, h, p);
        p.setShader(new RadialGradient(w * 0.15f, h * 0.9f, w * 0.7f,
                new int[]{0x3328E0A0, 0x00061019}, null, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, w, h, p);

        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, w * 0.0028f));
        p.setColor(0x14FFFFFF);
        float step = w / 12f;
        for (float x = step; x < w; x += step) cv.drawLine(x, 0, x, h, p);
        for (float y = step; y < h; y += step) cv.drawLine(0, y, w, y, p);

        // Globe: circle with latitude / longitude ellipses and a few land dots.
        float gx = w * 0.5f, gy = h * 0.42f, gr = w * 0.62f;
        p.setColor(0x1F7FE9F5);
        cv.drawCircle(gx, gy, gr, p);
        for (int i = 1; i <= 3; i++) {
            float k = i / 4f;
            cv.drawOval(gx - gr * k, gy - gr, gx + gr * k, gy + gr, p);
            cv.drawOval(gx - gr, gy - gr * k, gx + gr, gy + gr * k, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x227FE9F5);
        float[][] dots = {{-0.45f, -0.35f}, {-0.2f, -0.5f}, {0.05f, -0.42f}, {0.32f, -0.3f}, {0.5f, -0.05f},
                {-0.55f, 0.05f}, {-0.3f, 0.15f}, {-0.05f, 0.05f}, {0.2f, 0.2f}, {0.45f, 0.35f},
                {-0.4f, 0.45f}, {-0.1f, 0.5f}, {0.15f, 0.55f}};
        for (float[] d : dots) cv.drawCircle(gx + d[0] * gr, gy + d[1] * gr, gr * 0.055f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(0x337FE9F5);
        path.reset();
        path.moveTo(gx - gr * 0.55f, gy + gr * 0.05f);
        path.quadTo(gx - gr * 0.2f, gy - gr * 0.35f, gx + gr * 0.05f, gy - gr * 0.42f);
        path.quadTo(gx + gr * 0.3f, gy - gr * 0.4f, gx + gr * 0.5f, gy - gr * 0.05f);
        cv.drawPath(path, p);
    }
}
