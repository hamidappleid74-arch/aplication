package com.hvpn.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

/** Shield with an H and two orbit rings. */
final class LogoView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    LogoView(Context c) { super(c); }

    @Override protected void onDraw(Canvas cv) {
        float u = Math.min(getWidth(), getHeight()) / 100f, cx = getWidth() / 2f, cy = getHeight() / 2f;
        p.setShader(new LinearGradient(cx - 45 * u, cy - 45 * u, cx + 45 * u, cy + 45 * u,
                Ui.GREEN, Ui.CYAN, Shader.TileMode.CLAMP));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(3.5f * u);
        path.reset();
        path.moveTo(cx, cy - 42 * u);
        path.lineTo(cx + 29 * u, cy - 30 * u);
        path.lineTo(cx + 29 * u, cy - 2 * u);
        path.quadTo(cx + 27 * u, cy + 28 * u, cx, cy + 43 * u);
        path.quadTo(cx - 27 * u, cy + 28 * u, cx - 29 * u, cy - 2 * u);
        path.lineTo(cx - 29 * u, cy - 30 * u);
        path.close();
        cv.drawPath(path, p);
        p.setStrokeWidth(2f * u);
        for (int angle = -24; angle <= 24; angle += 48) {
            cv.save();
            cv.rotate(angle, cx, cy);
            cv.drawOval(cx - 48 * u, cy - 15 * u, cx + 48 * u, cy + 15 * u, p);
            cv.restore();
        }
        p.setStrokeWidth(6f * u);
        cv.drawLine(cx - 12 * u, cy - 18 * u, cx - 12 * u, cy + 18 * u, p);
        cv.drawLine(cx + 12 * u, cy - 18 * u, cx + 12 * u, cy + 18 * u, p);
        cv.drawLine(cx - 12 * u, cy, cx + 12 * u, cy, p);
    }
}
