package com.hvpn.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Semicircle gauge of what is left. */
final class RingView extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float progress; // 0..1

    RingView(Context c) {
        super(c);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeCap(Paint.Cap.ROUND);
        track.setColor(0xFFE9E9F8);
        bar.setStyle(Paint.Style.STROKE);
        bar.setStrokeCap(Paint.Cap.ROUND);
    }

    void setProgress(float v) {
        float next = Math.max(0f, Math.min(1f, v));
        if (next == progress) return;
        progress = next;
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float stroke = w * 0.075f;
        float radius = Math.min(w / 2f, h) - stroke;
        float cy = radius + stroke;
        rect.set(w / 2f - radius, cy - radius, w / 2f + radius, cy + radius);
        track.setStrokeWidth(stroke);
        bar.setStrokeWidth(stroke);
        bar.setShader(new LinearGradient(rect.left, 0, rect.right, 0, Ui.VIOLET, Ui.ACCENT, Shader.TileMode.CLAMP));
    }

    @Override protected void onDraw(Canvas cv) {
        if (rect.isEmpty()) return;
        cv.drawArc(rect, 180, 180, false, track);
        if (progress > 0.002f) cv.drawArc(rect, 180, 180 * progress, false, bar);
    }
}
