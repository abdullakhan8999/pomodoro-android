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
    static final int RESET = 0, SKIP = 1, MENU = 2, CLOSE = 3;
    private final int kind, fg;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF o = new RectF();
    private final Path path = new Path();

    IconButton(Context c, int kind) {
        this(c, kind, Color.WHITE, 0x33FFFFFF);
    }

    IconButton(Context c, int kind, int fg, int bg) {
        super(c);
        this.kind = kind;
        this.fg = fg;
        setClickable(true);
        setFocusable(true);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(bg);
        setBackground(new RippleDrawable(ColorStateList.valueOf(0x40808080), g, null));
    }

    @Override
    protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight()) / 52f;
        c.save();
        c.translate(getWidth() / 2f - 12 * s, getHeight() / 2f - 12 * s);
        c.scale(s, s);
        p.setColor(fg);
        path.reset();
        if (kind == MENU || kind == CLOSE) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.4f);
            p.setStrokeCap(Paint.Cap.ROUND);
            if (kind == MENU) {
                c.drawLine(5, 7, 19, 7, p);
                c.drawLine(5, 12, 19, 12, p);
                c.drawLine(5, 17, 19, 17, p);
            } else {
                c.drawLine(6, 6, 18, 18, p);
                c.drawLine(18, 6, 6, 18, p);
            }
        } else if (kind == RESET) {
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
