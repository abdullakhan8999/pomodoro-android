package com.pomodoro.tomato;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The tomato clock face: a ring that shrinks as time runs out, with the time on the tomato. */
final class TomatoView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final Path body, lobes, stem, leaves;
    private final RadialGradient rg;
    private final LinearGradient lg;
    private final int plate;
    private long rem = 1, tot = 1;
    private String label = "Focus", shown = "";
    private boolean hot;

    TomatoView(Context c, boolean night) {
        super(c);
        plate = night ? 0xFF2A1713 : 0xFFFFF5F0;
        body = parse("M160 86C216 76 270 112 271 170C272 230 222 270 160 270C98 270 48 230 49 170C50 112 104 76 160 86Z");
        lobes = parse("M160 94C140 140 138 220 150 268M160 94C184 140 190 220 178 268");
        stem = parse("M158 88C156 74 158 62 165 52L172 55C166 64 164 76 166 88Z");
        leaves = parse("M160 90C150 72 128 66 110 72C128 78 140 86 146 93C130 97 114 108 107 122C126 115 144 105 156 99"
                + "C156 111 161 124 170 131C170 117 168 105 166 97C180 105 198 109 215 104C201 96 185 91 172 89"
                + "C184 81 199 70 206 57C190 64 174 74 164 85Z");
        rg = new RadialGradient(120, 128, 167, new int[]{0xFFFF7D5E, 0xFFE5361F, 0xFFB0200F},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        lg = new LinearGradient(0, 57, 0, 131, 0xFF5FB85A, 0xFF2F7A39, Shader.TileMode.CLAMP);
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setFontFeatureSettings("tnum");
    }

    void set(long rem, long tot, String label, boolean hot) {
        String t = fmt(rem);
        boolean changed = !t.equals(shown) || tot != this.tot || hot != this.hot || !label.equals(this.label)
                || Math.abs(rem - this.rem) > 100;
        this.rem = rem;
        this.tot = tot;
        this.label = label;
        this.hot = hot;
        if (changed) {
            shown = t;
            setContentDescription(label + ", " + t + " left");
            invalidate();
        }
    }

    static String fmt(long ms) {
        long s = (ms + 999) / 1000;
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }

    @Override
    protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws);
        if (MeasureSpec.getMode(hs) == MeasureSpec.EXACTLY) {
            setMeasuredDimension(w, MeasureSpec.getSize(hs)); // fills the space the screen gives it
            return;
        }
        int cap = (int) (getResources().getDisplayMetrics().heightPixels * 0.48f);
        setMeasuredDimension(w, Math.min(w, cap));
    }

    @Override
    protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight()) / 320f;
        c.save();
        c.translate(getWidth() / 2f - 160 * s, getHeight() / 2f - 160 * s);
        c.scale(s, s);

        // Ring
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(12);
        p.setColor(0x40FFFFFF);
        c.drawCircle(160, 160, 150, p);
        float f = tot > 0 ? Math.min(1f, (float) rem / tot) : 0f;
        if (f > 0) {
            p.setColor(hot ? 0xFFFFD447 : Color.WHITE);
            oval.set(10, 10, 310, 310);
            c.drawArc(oval, -90, 360f * f, false, p);
        }

        // Plate
        p.setStyle(Paint.Style.FILL);
        p.setColor(plate);
        c.drawCircle(160, 160, 136, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2);
        p.setColor(0x1FA03C28);
        c.drawCircle(160, 160, 124, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x2E781E0A);
        oval.set(70, 261, 262, 283);
        c.drawOval(oval, p);

        // Tomato body with shadow side
        c.save();
        c.clipPath(body);
        p.setColor(0xFF951A0C);
        c.drawRect(40, 70, 280, 280, p);
        p.setShader(rg);
        oval.set(38, 64, 266, 264);
        c.drawOval(oval, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3);
        p.setColor(0x1F5A0A00);
        c.drawPath(lobes, p);
        c.restore();

        // Shine
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x6BFFFFFF);
        c.save();
        c.rotate(-32, 108, 126);
        oval.set(84, 114, 132, 138);
        c.drawOval(oval, p);
        c.restore();
        p.setColor(0x59FFFFFF);
        c.drawCircle(92, 150, 5, p);

        // Stem and leaves
        p.setColor(0xFF2F7A39);
        c.drawPath(stem, p);
        p.setShader(lg);
        c.drawPath(leaves, p);
        p.setShader(null);

        // Time and label
        p.setColor(Color.WHITE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setShadowLayer(4, 0, 2, 0x40000000);
        p.setTextSize(62);
        c.drawText(shown.isEmpty() ? fmt(rem) : shown, 160, 190, p);
        p.setTextSize(18);
        c.drawText(label, 160, 222, p);
        p.setShadowLayer(0, 0, 0, 0);
        c.restore();
    }

    /** Parses the small subset of SVG path data used here: absolute M, L, C and Z. */
    static Path parse(String d) {
        Path path = new Path();
        Matcher m = Pattern.compile("[MLCZ]|-?[0-9]*\\.?[0-9]+").matcher(d);
        ArrayList<String> tk = new ArrayList<>();
        while (m.find()) tk.add(m.group());
        int i = 0;
        char cmd = 'M';
        while (i < tk.size()) {
            String t = tk.get(i);
            if (Character.isLetter(t.charAt(0))) {
                cmd = t.charAt(0);
                i++;
                if (cmd == 'Z') path.close();
                continue;
            }
            switch (cmd) {
                case 'M':
                    path.moveTo(num(tk, i), num(tk, i + 1));
                    i += 2;
                    cmd = 'L';
                    break;
                case 'L':
                    path.lineTo(num(tk, i), num(tk, i + 1));
                    i += 2;
                    break;
                case 'C':
                    path.cubicTo(num(tk, i), num(tk, i + 1), num(tk, i + 2), num(tk, i + 3), num(tk, i + 4), num(tk, i + 5));
                    i += 6;
                    break;
                default:
                    i++;
            }
        }
        return path;
    }

    private static float num(ArrayList<String> tk, int i) {
        return Float.parseFloat(tk.get(i));
    }
}
