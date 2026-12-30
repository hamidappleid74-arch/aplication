package com.hvpn.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

/** Purple shield with HVPN across it. */
final class LogoView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    LogoView(Context c) { super(c); }

    private void shield(float cx, float cy, float u) {
        path.reset();
        path.moveTo(cx, cy - 46 * u);
        path.quadTo(cx + 18 * u, cy - 34 * u, cx + 38 * u, cy - 32 * u);
        path.lineTo(cx + 37 * u, cy - 2 * u);
        path.quadTo(cx + 34 * u, cy + 30 * u, cx, cy + 46 * u);
        path.quadTo(cx - 34 * u, cy + 30 * u, cx - 37 * u, cy - 2 * u);
        path.lineTo(cx - 38 * u, cy - 32 * u);
        path.quadTo(cx - 18 * u, cy - 34 * u, cx, cy - 46 * u);
        path.close();
    }

    @Override protected void onDraw(Canvas cv) {
        float u = Math.min(getWidth(), getHeight()) / 100f, cx = getWidth() / 2f, cy = getHeight() / 2f;
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(cx - 40 * u, cy - 45 * u, cx + 40 * u, cy + 45 * u,
                Ui.VIOLET, Ui.ACCENT, Shader.TileMode.CLAMP));
        shield(cx, cy, u);
        cv.drawPath(path, p);
        p.setShader(null);
        p.setColor(Ui.WHITE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Ui.type(getContext(), Ui.W_BOLD));
        p.setTextSize(23 * u);
        cv.drawText("HVPN", cx, cy + 6 * u, p);
    }
}
