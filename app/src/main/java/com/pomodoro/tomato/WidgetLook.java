package com.pomodoro.tomato;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * The widget look controls: a preview on a pretend wallpaper, background colour swatches,
 * background strength and text colour. Used in Settings and on the screen the widget's gear opens.
 */
final class WidgetLook {
    private WidgetLook() {}

    private static final class Preview {
        LinearLayout box;
        ImageView icon, sliders, btnBg, btnIcon;
        TextView mode, time, state;

        void apply(Activity a, String style, int opacity, String text) {
            if (box == null) return;
            int m = Engine.get(a).notifMode();
            Widgets.Look l = Widgets.look(style, opacity, text, m);
            GradientDrawable g = new GradientDrawable();
            g.setColor(l.bg);
            g.setAlpha(l.alpha);
            g.setCornerRadius(dp(a, 22));
            box.setBackground(g);
            icon.setColorFilter(l.primary);
            sliders.setColorFilter(l.secondary);
            mode.setTextColor(l.primary);
            time.setTextColor(l.primary);
            state.setTextColor(l.secondary);
            btnBg.setColorFilter(l.btnBg);
            btnIcon.setColorFilter(l.btnIcon);
        }
    }

    /**
     * Builds the controls into a container that rebuilds itself when a choice changes.
     * wid is the widget being styled, or -1 for the default look every widget starts with.
     */
    static View card(Activity a, boolean night, int wid) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        build(a, box, night, wid);
        return box;
    }

    private static void save(Activity a, int wid, String style, int opacity, String text) {
        Widgets.setLook(a, wid, style, opacity, text);
        Widgets.updateAll(a);
    }

    private static void build(Activity a, LinearLayout box, boolean night, int wid) {
        box.removeAllViews();
        int ink = night ? 0xFFF5EBE7 : 0xFF2B1712;
        int mut = night ? 0xFFB7A199 : 0xFF7B5C54;
        int field = night ? 0xFF2C1F1B : 0xFFFBF3F0;
        int accent = MainActivity.COL[Engine.FOCUS];
        Engine e = Engine.get(a);
        final String style = Widgets.style(a, wid), text = Widgets.text(a, wid);
        final int opacity = Widgets.opacity(a, wid);

        String about = wid >= 0
                ? "These choices change this widget only."
                : "The look every widget starts with. To give one widget its own colours, tap the sliders icon on it, "
                + "or touch and hold it and tap Settings. To add a widget, touch and hold an empty spot on your home "
                + "screen, tap Widgets and find Pomodoro.";
        box.addView(text(a, about, 14, mut, false), lp(a, -1, -2, 0));

        // Preview on a pretend wallpaper
        FrameLayout wall = new FrameLayout(a);
        GradientDrawable wg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF3B2A4D, 0xFF8A5A7A, 0xFFF0B49A});
        wg.setCornerRadius(dp(a, 16));
        wall.setBackground(wg);
        int wp = dp(a, 18);
        wall.setPadding(wp, wp, wp, wp);
        wall.setContentDescription("Preview of your widget");
        Preview pv = new Preview();
        pv.box = new LinearLayout(a);
        pv.box.setOrientation(LinearLayout.VERTICAL);
        int bp = dp(a, 12);
        pv.box.setPadding(bp, bp, bp, bp);
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        pv.icon = new ImageView(a);
        pv.icon.setImageResource(R.drawable.ic_stat);
        top.addView(pv.icon, new LinearLayout.LayoutParams(dp(a, 14), dp(a, 14)));
        pv.mode = text(a, Engine.NAMES[e.notifMode()], 11, Color.WHITE, true);
        pv.mode.setPadding(dp(a, 5), 0, 0, 0);
        top.addView(pv.mode, new LinearLayout.LayoutParams(0, -2, 1));
        pv.sliders = new ImageView(a);
        pv.sliders.setImageResource(R.drawable.ic_sliders);
        top.addView(pv.sliders, new LinearLayout.LayoutParams(dp(a, 16), dp(a, 16)));
        pv.box.addView(top);
        pv.time = text(a, TomatoView.fmt(e.remaining(e.notifMode())), 32, Color.WHITE, true);
        pv.time.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        pv.time.setGravity(Gravity.CENTER_VERTICAL);
        pv.time.setIncludeFontPadding(false);
        pv.box.addView(pv.time, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout bottom = new LinearLayout(a);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        pv.state = text(a, e.running ? e.sessionShort() : "Ready", 11, Color.WHITE, true);
        bottom.addView(pv.state, new LinearLayout.LayoutParams(0, -2, 1));
        FrameLayout btn = new FrameLayout(a);
        pv.btnBg = new ImageView(a);
        pv.btnBg.setImageResource(R.drawable.bg_widget_circle);
        pv.btnIcon = new ImageView(a);
        pv.btnIcon.setImageResource(e.running ? R.drawable.ic_pause : R.drawable.ic_play);
        int ip = dp(a, 8);
        pv.btnIcon.setPadding(ip, ip, ip, ip);
        btn.addView(pv.btnBg, new FrameLayout.LayoutParams(-1, -1));
        btn.addView(pv.btnIcon, new FrameLayout.LayoutParams(-1, -1));
        bottom.addView(btn, new LinearLayout.LayoutParams(dp(a, 32), dp(a, 32)));
        pv.box.addView(bottom);
        FrameLayout.LayoutParams sq = new FrameLayout.LayoutParams(dp(a, 132), dp(a, 132));
        sq.gravity = Gravity.CENTER;
        wall.addView(pv.box, sq);
        box.addView(wall, lp(a, -1, -2, 14));
        pv.apply(a, style, opacity, text);

        // Background colour swatches
        box.addView(text(a, "Background colour", 15, ink, true), lp(a, -1, -2, 16));
        LinearLayout sw = null;
        for (int i = 0; i < Widgets.STYLE_IDS.length; i++) {
            if (i % 4 == 0) {
                sw = new LinearLayout(a);
                box.addView(sw, lp(a, -1, -2, 4));
            }
            String id = Widgets.STYLE_IDS[i];
            boolean on = id.equals(style);
            LinearLayout item = new LinearLayout(a);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(0, dp(a, 6), 0, dp(a, 4));
            FrameLayout ring = new FrameLayout(a);
            GradientDrawable rg = new GradientDrawable();
            rg.setShape(GradientDrawable.OVAL);
            rg.setColor(Color.TRANSPARENT);
            if (on) rg.setStroke(dp(a, 2.5f), accent);
            ring.setBackground(rg);
            int rp = dp(a, 4);
            ring.setPadding(rp, rp, rp, rp);
            View circle = new View(a);
            GradientDrawable cg;
            if ("mode".equals(id)) {
                cg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                        new int[]{MainActivity.COL[0], MainActivity.COL[0], MainActivity.COL[1], MainActivity.COL[1]});
            } else {
                cg = new GradientDrawable();
                cg.setColor(Widgets.styleColor(id, Engine.FOCUS));
            }
            cg.setShape(GradientDrawable.OVAL);
            cg.setStroke(Math.max(1, dp(a, 1)), night ? 0xFF4A3832 : 0xFFE6D2CB);
            circle.setBackground(cg);
            ring.addView(circle, new FrameLayout.LayoutParams(dp(a, 32), dp(a, 32)));
            item.addView(ring);
            item.addView(text(a, Widgets.STYLE_NAMES[i], 11, on ? ink : mut, on));
            item.setContentDescription(Widgets.STYLE_NAMES[i] + " background" + (on ? ", selected" : ""));
            item.setClickable(true);
            item.setFocusable(true);
            item.setBackground(ripple(Color.TRANSPARENT, 12, a));
            item.setOnClickListener(v -> {
                save(a, wid, id, Widgets.opacity(a, wid), Widgets.text(a, wid));
                build(a, box, night, wid);
            });
            sw.addView(item, new LinearLayout.LayoutParams(0, -2, 1));
        }
        box.addView(text(a, "Timer turns red for focus and green for breaks.", 12, mut, false), lp(a, -1, -2, 2));

        // Background strength
        LinearLayout opRow = new LinearLayout(a);
        opRow.addView(text(a, "Background strength", 15, ink, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView opVal = text(a, opacity + "%", 15, ink, true);
        opRow.addView(opVal);
        box.addView(opRow, lp(a, -1, -2, 16));
        SeekBar bar = new SeekBar(a);
        bar.setMax(100);
        bar.setProgress(opacity);
        bar.setProgressTintList(ColorStateList.valueOf(accent));
        bar.setThumbTintList(ColorStateList.valueOf(accent));
        bar.setContentDescription("Background strength");
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int value, boolean fromUser) {
                opVal.setText(value + "%");
                pv.apply(a, Widgets.style(a, wid), value, Widgets.text(a, wid));
            }
            @Override public void onStartTrackingTouch(SeekBar b) { }
            @Override public void onStopTrackingTouch(SeekBar b) {
                save(a, wid, Widgets.style(a, wid), b.getProgress(), Widgets.text(a, wid));
            }
        });
        box.addView(bar, new LinearLayout.LayoutParams(-1, dp(a, 44)));
        LinearLayout ends = new LinearLayout(a);
        ends.addView(text(a, "See-through", 12, mut, false), new LinearLayout.LayoutParams(0, -2, 1));
        ends.addView(text(a, "Solid", 12, mut, false));
        box.addView(ends);

        // Text colour
        box.addView(text(a, "Text colour", 15, ink, true), lp(a, -1, -2, 16));
        LinearLayout seg = new LinearLayout(a);
        for (int i = 0; i < Widgets.TEXT_IDS.length; i++) {
            String id = Widgets.TEXT_IDS[i];
            boolean on = id.equals(text);
            TextView t = text(a, Widgets.TEXT_NAMES[i], 14, on ? Color.WHITE : ink, true);
            t.setGravity(Gravity.CENTER);
            t.setBackground(ripple(on ? accent : field, 22, a));
            t.setContentDescription(Widgets.TEXT_NAMES[i] + " text" + (on ? ", selected" : ""));
            t.setClickable(true);
            t.setFocusable(true);
            t.setOnClickListener(v -> {
                save(a, wid, Widgets.style(a, wid), Widgets.opacity(a, wid), id);
                build(a, box, night, wid);
            });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, dp(a, 44), 1);
            if (i > 0) l.leftMargin = dp(a, 6);
            seg.addView(t, l);
        }
        box.addView(seg, lp(a, -1, -2, 8));
        box.addView(text(a, "Auto picks white or dark text to suit the background.", 12, mut, false), lp(a, -1, -2, 6));

        // Sharing a look between widgets
        if (wid >= 0) {
            if (Widgets.hasOwn(a, wid)) {
                TextView back = chip(a, "Go back to the default look", ink, field);
                back.setOnClickListener(v -> {
                    Widgets.clearOwn(a, wid);
                    Widgets.updateAll(a);
                    build(a, box, night, wid);
                });
                box.addView(back, lp(a, -1, dp(a, 46), 18));
            }
            TextView all = chip(a, "Use this look on all widgets", ink, field);
            all.setOnClickListener(v -> {
                Widgets.setLook(a, -1, style, Widgets.opacity(a, wid), text);
                Widgets.clearAllOwn(a);
                Widgets.updateAll(a);
                android.widget.Toast.makeText(a, "All your Pomodoro widgets now use this look", android.widget.Toast.LENGTH_SHORT).show();
                build(a, box, night, wid);
            });
            box.addView(all, lp(a, -1, dp(a, 46), 10));
        } else {
            TextView all = chip(a, "Use this look on all widgets", ink, field);
            all.setOnClickListener(v -> {
                Widgets.clearAllOwn(a);
                Widgets.updateAll(a);
                android.widget.Toast.makeText(a, "All your Pomodoro widgets now use this look", android.widget.Toast.LENGTH_SHORT).show();
            });
            box.addView(all, lp(a, -1, dp(a, 46), 18));
            box.addView(text(a, "Widgets you styled on their own keep their colours until you tap this.", 12, mut, false),
                    lp(a, -1, -2, 6));
        }
    }

    private static TextView chip(Activity a, String label, int ink, int field) {
        TextView t = text(a, label, 15, ink, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(ripple(field, 23, a));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    // ---------- small helpers ----------

    static int dp(Activity a, float v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }

    private static TextView text(Activity a, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private static LinearLayout.LayoutParams lp(Activity a, int w, int h, int topDp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(w, h);
        l.topMargin = dp(a, topDp);
        return l;
    }

    private static RippleDrawable ripple(int color, float rDp, Activity a) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(a, rDp));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(a, rDp));
        return new RippleDrawable(ColorStateList.valueOf(0x22000000), g, mask);
    }

    static ViewGroup.LayoutParams matchWrap() {
        return new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }
}
