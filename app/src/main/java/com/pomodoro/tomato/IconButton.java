package com.pomodoro.tomato;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;

/** Round translucent button with a drawn reset or skip icon. */
final class IconButton extends View {
    static final int RESET = 0, SKIP = 1;
    private final int kind;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF o = new RectF();
    private final Path path = new Path();

    IconButton(Context c, int kind) {
        super(c);
        this.kind = kind;
        setClickable(true);
        setFocusable(true);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0x33FFFFFF);
        setBackground(new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), g, null));
    }

    @Override
    protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight()) / 52f;
        c.save();
        c.translate(getWidth() / 2f - 12 * s, getHeight() / 2f - 12 * s);
        c.scale(s, s);
        p.setColor(Color.WHITE);
        path.reset();
        if (kind == RESET) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.4f);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            o.set(4, 4, 20, 20);
            c.drawArc(o, 225, 315, false, p);
            path.moveTo(4, 4);
            path.lineTo(4, 8.5f);
            path.lineTo(8.5f, 8.5f);
            c.drawPath(path, p);
        } else {
            p.setStyle(Paint.Style.FILL);
            path.moveTo(5, 5.5f);
            path.lineTo(5, 18.5f);
            path.lineTo(15, 12);
            path.close();
            c.drawPath(path, p);
            o.set(16.5f, 5, 19.3f, 19);
            c.drawRoundRect(o, 1, 1, p);
        }
        c.restore();
    }
}
