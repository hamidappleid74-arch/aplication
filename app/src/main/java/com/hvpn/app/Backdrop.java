package com.hvpn.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/** Very light lavender backdrop with two soft glows. */
final class Backdrop extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    Backdrop(Context c) { super(c); }

    @Override protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        p.setShader(new LinearGradient(0, 0, 0, h, 0xFFFBFBFF, 0xFFF3F3FD, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, w, h, p);
        p.setShader(new RadialGradient(w, 0, w * 0.8f, 0x268B3DFF, 0x008B3DFF, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, w, h, p);
        p.setShader(new RadialGradient(0, h, w * 0.8f, 0x1E1FC8C8, 0x001FC8C8, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, w, h, p);
    }
}
