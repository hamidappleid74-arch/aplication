package com.hvpn.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Circular progress ring with a cyan to green sweep. */
final class RingView extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float progress = 0f; // 0..1

    RingView(Context c) {
        super(c);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeCap(Paint.Cap.ROUND);
        track.setColor(0x22FFFFFF);
        bar.setStyle(Paint.Style.STROKE);
        bar.setStrokeCap(Paint.Cap.ROUND);
        setWillNotDraw(false);
    }

    void setProgress(float v) {
        progress = Math.max(0f, Math.min(1f, v));
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float pad = Math.min(w, h) * 0.09f;
        rect.set(pad, pad, w - pad, h - pad);
        track.setStrokeWidth(Math.min(w, h) * 0.075f);
        bar.setStrokeWidth(Math.min(w, h) * 0.075f);
        bar.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                new int[]{0xFF2BD9EA, 0xFF2EE6A0}, null, Shader.TileMode.CLAMP));
    }

    @Override protected void onDraw(Canvas cv) {
        if (rect.isEmpty()) return;
        cv.drawArc(rect, 0, 360, false, track);
        if (progress > 0.004f) cv.drawArc(rect, -90, 360 * progress, false, bar);
    }
}
