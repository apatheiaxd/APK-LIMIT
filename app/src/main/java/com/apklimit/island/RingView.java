package com.apklimit.island;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;

/** App icon inside a ring that empties as the remaining time runs out. */
final class RingView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arc = new RectF();
    private Drawable icon;
    private float left = 1f;
    private int color = 0xFF86EFAC;

    RingView(Context context) {
        super(context);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void set(Drawable icon, float left, int color) {
        this.icon = icon;
        this.left = Math.max(0f, Math.min(1f, left));
        this.color = color;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        float stroke = Math.max(2f, getWidth() * 0.09f);
        paint.setStrokeWidth(stroke);
        arc.set(stroke / 2f, stroke / 2f, getWidth() - stroke / 2f, getHeight() - stroke / 2f);
        paint.setColor(0x33FFFFFF);
        canvas.drawOval(arc, paint);
        paint.setColor(color);
        canvas.drawArc(arc, -90f, 360f * left, false, paint);
        if (icon != null) {
            int inset = Math.round(getWidth() * 0.2f);
            icon.setBounds(inset, inset, getWidth() - inset, getHeight() - inset);
            icon.draw(canvas);
        }
    }
}
