package com.pomodoro.tomato;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import java.util.Locale;

/**
 * The five home screen widgets: square countdown (2x2), tomato ring (2x2), mini tile (1x1),
 * control bar (4x1) and session board (4x2).
 *
 * Each widget has a look: background colour, how solid it is, and the text colour. App Settings sets the
 * default look; the sliders icon on a widget (or its long-press Settings) gives that one widget its own.
 */
public final class Widgets {
    private Widgets() {}

    public static class Base extends AppWidgetProvider {
        @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { updateAll(c); }
        @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { updateAll(c); }
        @Override public void onDeleted(Context c, int[] ids) { for (int id : ids) clearOwn(c, id); }
    }

    public static final class Timer extends Base { }
    public static final class Ring extends Base { }
    public static final class Mini extends Base { }
    public static final class Bar extends Base { }
    public static final class Board extends Base { }

    /** Name of the widget a given id belongs to, for the look screen. */
    static String typeName(Context c, int id) {
        try {
            AppWidgetProviderInfo info = AppWidgetManager.getInstance(c).getAppWidgetInfo(id);
            String cls = info == null ? "" : info.provider.getClassName();
            if (cls.endsWith("$Ring")) return "Tomato ring";
            if (cls.endsWith("$Mini")) return "Mini tile";
            if (cls.endsWith("$Bar")) return "Control bar";
            if (cls.endsWith("$Board")) return "Session board";
            if (cls.endsWith("$Timer")) return "Square countdown";
        } catch (RuntimeException ignored) { }
        return "This";
    }

    // ---------- look settings ----------

    static final String[] STYLE_IDS = {"mode", "white", "tomato", "leaf", "sky", "plum", "charcoal", "black"};
    static final String[] STYLE_NAMES = {"Timer", "White", "Tomato", "Leaf", "Sky", "Plum", "Charcoal", "Black"};
    static final String[] TEXT_IDS = {"auto", "light", "dark"};
    static final String[] TEXT_NAMES = {"Auto", "Light", "Dark"};

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("pomodoro", Context.MODE_PRIVATE);
    }

    private static String sfx(int wid) { return wid >= 0 ? "_" + wid : ""; }

    /** True when this widget has a look of its own rather than the default. */
    static boolean hasOwn(Context c, int wid) {
        return wid >= 0 && prefs(c).contains("w_style" + sfx(wid));
    }

    static String style(Context c, int wid) {
        SharedPreferences p = prefs(c);
        String d = p.getString("w_style", "mode");
        return hasOwn(c, wid) ? p.getString("w_style" + sfx(wid), d) : d;
    }

    static int opacity(Context c, int wid) {
        SharedPreferences p = prefs(c);
        int d = p.getInt("w_opacity", 100);
        return hasOwn(c, wid) ? p.getInt("w_opacity" + sfx(wid), d) : d;
    }

    static String text(Context c, int wid) {
        SharedPreferences p = prefs(c);
        String d = p.getString("w_text", "auto");
        return hasOwn(c, wid) ? p.getString("w_text" + sfx(wid), d) : d;
    }

    /** Saves a whole look: the default one (wid < 0) or one widget's own. */
    static void setLook(Context c, int wid, String style, int opacity, String text) {
        prefs(c).edit()
                .putString("w_style" + sfx(wid), style)
                .putInt("w_opacity" + sfx(wid), opacity)
                .putString("w_text" + sfx(wid), text)
                .apply();
    }

    static void clearOwn(Context c, int wid) {
        if (wid < 0) return;
        prefs(c).edit().remove("w_style" + sfx(wid)).remove("w_opacity" + sfx(wid)).remove("w_text" + sfx(wid)).apply();
    }

    /** Every widget goes back to the default look. */
    static void clearAllOwn(Context c) {
        SharedPreferences.Editor ed = prefs(c).edit();
        for (String k : prefs(c).getAll().keySet()) {
            if (k.matches("w_(style|opacity|text)_\\d+")) ed.remove(k);
        }
        ed.apply();
    }

    /** "Timer" follows the session: tomato red for focus, green for breaks. */
    static int styleColor(String style, int mode) {
        switch (style) {
            case "white": return 0xFFFFFFFF;
            case "tomato": return MainActivity.COL[Engine.FOCUS];
            case "leaf": return MainActivity.COL[Engine.SHORT];
            case "sky": return 0xFF0369A1;
            case "plum": return 0xFF5B3A6E;
            case "charcoal": return 0xFF2B2B2E;
            case "black": return 0xFF000000;
            default: return MainActivity.COL[mode];
        }
    }

    static double luminance(int c) {
        double[] v = {((c >> 16) & 255) / 255.0, ((c >> 8) & 255) / 255.0, (c & 255) / 255.0};
        for (int i = 0; i < 3; i++) v[i] = v[i] <= 0.03928 ? v[i] / 12.92 : Math.pow((v[i] + 0.055) / 1.055, 2.4);
        return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
    }

    /** Colours for one widget, from its look. */
    static final class Look {
        int bg, alpha, primary, secondary, btnBg, btnIcon, subtle, track, fill;
        boolean light;
    }

    static Look look(String style, int opacity, String text, int mode) {
        Look l = new Look();
        int op = Math.max(0, Math.min(100, opacity));
        l.bg = styleColor(style, mode);
        l.alpha = Math.round(op * 2.55f);
        boolean darkBg = luminance(l.bg) < 0.3;
        if ("light".equals(text)) l.light = true;
        else if ("dark".equals(text)) l.light = false;
        else l.light = op < 50 || darkBg;
        int accent = MainActivity.COL[mode];
        if (l.light) {
            l.primary = 0xFFFFFFFF;
            l.secondary = 0xD9FFFFFF;
            l.btnBg = 0xFFFFFFFF;
            l.btnIcon = op >= 50 && darkBg ? l.bg : accent;
            l.subtle = 0x2EFFFFFF;
            l.track = 0x40FFFFFF;
            l.fill = 0xFFFFFFFF;
        } else {
            l.primary = 0xFF2B1712;
            l.secondary = 0xFF7B5C54;
            l.btnBg = accent;
            l.btnIcon = 0xFFFFFFFF;
            l.subtle = 0x1A2B1712;
            l.track = 0x262B1712;
            l.fill = accent;
        }
        return l;
    }

    static Look lookFor(Context c, int wid, int mode) {
        return look(style(c, wid), opacity(c, wid), text(c, wid), mode);
    }

    // ---------- drawing ----------

    private static final Class<?>[] TYPES = {Timer.class, Ring.class, Mini.class, Bar.class, Board.class};

    public static void updateAll(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            Engine e = null;
            for (Class<?> t : TYPES) {
                int[] ids = m.getAppWidgetIds(new ComponentName(c, t));
                if (ids == null) continue;
                for (int id : ids) {
                    if (e == null) e = Engine.get(c);
                    RemoteViews v;
                    if (t == Ring.class) v = ring(c, e, id, m.getAppWidgetOptions(id));
                    else if (t == Mini.class) v = mini(c, e, id);
                    else if (t == Bar.class) v = bar(c, e, id, m.getAppWidgetOptions(id));
                    else if (t == Board.class) v = board(c, e, id);
                    else v = timer(c, e, id);
                    m.updateAppWidget(id, v);
                }
            }
        } catch (RuntimeException ignored) {
            // a widget refresh must never crash the app
        }
    }

    /** What every widget needs to know about the timer right now. */
    private static final class Now {
        int mode;
        long rem, tot;
        boolean run, paused;
        Now(Engine e) {
            mode = e.notifMode();
            rem = e.remaining(mode);
            tot = Math.max(1, e.total(mode));
            run = e.runMode == mode;
            paused = !run && rem < tot;
        }
        String verb() { return run ? "Pause " : paused ? "Resume " : "Start "; }
    }

    private static void paintBg(RemoteViews v, Look l) {
        v.setInt(R.id.widget_bg, "setColorFilter", l.bg);
        v.setInt(R.id.widget_bg, "setImageAlpha", l.alpha);
    }

    /** A live countdown while running; plain text when paused or ready, which stays right however long it sits. */
    private static void setTime(RemoteViews v, Now n, Look l) {
        v.setTextColor(R.id.w_time, l.primary);
        v.setTextColor(R.id.w_time_static, l.primary);
        if (n.run) {
            v.setViewVisibility(R.id.w_time, View.VISIBLE);
            v.setViewVisibility(R.id.w_time_static, View.GONE);
            v.setChronometerCountDown(R.id.w_time, true);
            v.setChronometer(R.id.w_time, SystemClock.elapsedRealtime() + n.rem, null, true);
        } else {
            v.setChronometer(R.id.w_time, SystemClock.elapsedRealtime(), null, false);
            v.setViewVisibility(R.id.w_time, View.GONE);
            v.setViewVisibility(R.id.w_time_static, View.VISIBLE);
            v.setTextViewText(R.id.w_time_static, TomatoView.fmt(n.rem));
        }
    }

    private static void roundButton(RemoteViews v, int frame, int bg, int icon, int bgColor, int iconColor) {
        v.setInt(bg, "setColorFilter", bgColor);
        v.setInt(icon, "setColorFilter", iconColor);
    }

    /** A: mode, countdown, session and a Start/Pause button. Tap elsewhere to open the app. */
    private static RemoteViews timer(Context c, Engine e, int id) {
        Now n = new Now(e);
        Look l = lookFor(c, id, n.mode);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_timer);
        paintBg(v, l);
        v.setInt(R.id.w_icon, "setColorFilter", l.primary);
        v.setInt(R.id.w_settings, "setColorFilter", l.secondary);
        v.setTextColor(R.id.w_mode, l.primary);
        v.setTextColor(R.id.w_state, l.secondary);
        roundButton(v, R.id.w_toggle, R.id.w_toggle_bg, R.id.w_toggle_icon, l.btnBg, l.btnIcon);
        v.setTextViewText(R.id.w_mode, Engine.NAMES[n.mode]);
        setTime(v, n, l);
        v.setTextViewText(R.id.w_state, n.run ? e.sessionShort() : (n.paused ? "Paused" : "Ready"));
        v.setImageViewResource(R.id.w_toggle_icon, n.run ? R.drawable.ic_pause : R.drawable.ic_play);
        v.setContentDescription(R.id.w_toggle, n.verb() + Engine.NAMES[n.mode].toLowerCase(Locale.US));
        v.setOnClickPendingIntent(R.id.w_toggle, service(c, TimerService.A_TOGGLE, 20));
        v.setOnClickPendingIntent(R.id.w_settings, openLook(c, id));
        v.setOnClickPendingIntent(R.id.widget_root, openApp(c));
        return v;
    }

    /** B: the tomato clock face. Tap it to start or pause. */
    private static RemoteViews ring(Context c, Engine e, int id, Bundle o) {
        Now n = new Now(e);
        Look l = lookFor(c, id, n.mode);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_ring);
        paintBg(v, l);
        v.setInt(R.id.w_settings, "setColorFilter", l.secondary);
        v.setTextColor(R.id.w_mode, l.secondary);
        setTime(v, n, l);
        v.setTextViewText(R.id.w_mode, n.run ? Engine.NAMES[n.mode] : (n.paused ? "Paused" : "Tap to start"));
        float density = c.getResources().getDisplayMetrics().density;
        int sizeDp = 150;
        if (o != null) {
            int w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, sizeDp);
            int h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, sizeDp);
            sizeDp = Math.max(90, Math.min(Math.min(w, h), 260));
        }
        int px = Math.round(sizeDp * density);
        v.setImageViewBitmap(R.id.w_ring, ringBitmap(px, (float) n.rem / n.tot, l.track, l.fill, density));
        v.setContentDescription(R.id.widget_root, n.verb() + Engine.NAMES[n.mode].toLowerCase(Locale.US)
                + ", " + TomatoView.fmt(n.rem) + " left");
        v.setOnClickPendingIntent(R.id.w_settings, openLook(c, id));
        v.setOnClickPendingIntent(R.id.widget_root, service(c, TimerService.A_TOGGLE, 20));
        return v;
    }

    /** C: the smallest tile. Time left while it runs, a play button when stopped. Tap to start or pause. */
    private static RemoteViews mini(Context c, Engine e, int id) {
        Now n = new Now(e);
        Look l = lookFor(c, id, n.mode);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_mini);
        paintBg(v, l);
        v.setTextColor(R.id.w_mode, l.secondary);
        setTime(v, n, l);
        boolean ready = !n.run && !n.paused;
        if (ready) {
            v.setViewVisibility(R.id.w_time_static, View.GONE);
            v.setViewVisibility(R.id.w_play, View.VISIBLE);
            v.setInt(R.id.w_play, "setColorFilter", l.primary);
        } else {
            v.setViewVisibility(R.id.w_play, View.GONE);
        }
        String[] shortNames = {"Focus", "Break", "Long break"};
        v.setTextViewText(R.id.w_mode, n.paused ? "Paused" : shortNames[n.mode]);
        v.setContentDescription(R.id.widget_root, n.verb() + Engine.NAMES[n.mode].toLowerCase(Locale.US)
                + ", " + TomatoView.fmt(n.rem) + " left");
        v.setOnClickPendingIntent(R.id.widget_root, service(c, TimerService.A_TOGGLE, 20));
        return v;
    }

    /** D: a slim strip like a music player: time, progress, Pause and Skip. Tap elsewhere to open the app. */
    private static RemoteViews bar(Context c, Engine e, int id, Bundle o) {
        Now n = new Now(e);
        Look l = lookFor(c, id, n.mode);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_bar);
        paintBg(v, l);
        v.setTextColor(R.id.w_label, l.secondary);
        v.setInt(R.id.w_settings, "setColorFilter", l.secondary);
        roundButton(v, R.id.w_toggle, R.id.w_toggle_bg, R.id.w_toggle_icon, l.btnBg, l.btnIcon);
        roundButton(v, R.id.w_skip, R.id.w_skip_bg, R.id.w_skip_icon, l.subtle, l.primary);
        String state = n.run ? e.sessionShort() : (n.paused ? "Paused" : "Ready");
        v.setTextViewText(R.id.w_label, Engine.NAMES[n.mode] + " · " + state);
        setTime(v, n, l);
        float density = c.getResources().getDisplayMetrics().density;
        int wDp = 300;
        if (o != null) wDp = Math.max(200, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, wDp));
        int barDp = Math.max(30, wDp - 18 - 96 - 12 - 8 - 28 - 4 - 42 - 6 - 42 - 10);
        v.setImageViewBitmap(R.id.w_bar, barBitmap(Math.round(barDp * density), Math.round(8 * density),
                1f - (float) n.rem / n.tot, l.track, l.fill));
        v.setImageViewResource(R.id.w_toggle_icon, n.run ? R.drawable.ic_pause : R.drawable.ic_play);
        v.setContentDescription(R.id.w_toggle, n.verb() + Engine.NAMES[n.mode].toLowerCase(Locale.US));
        v.setOnClickPendingIntent(R.id.w_toggle, service(c, TimerService.A_TOGGLE, 20));
        v.setOnClickPendingIntent(R.id.w_skip, service(c, TimerService.A_SKIP, 23));
        v.setOnClickPendingIntent(R.id.w_settings, openLook(c, id));
        v.setOnClickPendingIntent(R.id.widget_root, openApp(c));
        return v;
    }

    private static final int[] DOTS = {R.id.w_dot0, R.id.w_dot1, R.id.w_dot2, R.id.w_dot3, R.id.w_dot4, R.id.w_dot5};

    /** E: everything at a glance, with Reset, Start/Pause and Skip. Tap elsewhere to open the app. */
    private static RemoteViews board(Context c, Engine e, int id) {
        Now n = new Now(e);
        Look l = lookFor(c, id, n.mode);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_board);
        paintBg(v, l);
        v.setTextColor(R.id.w_mode, l.primary);
        v.setTextColor(R.id.w_today, l.secondary);
        v.setTextColor(R.id.w_session, l.secondary);
        v.setInt(R.id.w_settings, "setColorFilter", l.secondary);
        v.setTextViewText(R.id.w_mode, Engine.NAMES[n.mode] + (n.paused ? " · Paused" : ""));
        e.checkDay();
        v.setTextViewText(R.id.w_today, "Today: " + e.todayN + " · " + e.todayM + " min");
        setTime(v, n, l);
        int k = Math.min(e.done, e.every);
        for (int i = 0; i < DOTS.length; i++) {
            if (i >= e.every) { v.setViewVisibility(DOTS[i], View.GONE); continue; }
            v.setViewVisibility(DOTS[i], View.VISIBLE);
            v.setImageViewResource(DOTS[i], i < k ? R.drawable.dot_on : R.drawable.dot_off);
            v.setInt(DOTS[i], "setColorFilter", l.primary);
        }
        v.setTextViewText(R.id.w_session, e.sessionLabel());
        v.setInt(R.id.w_reset_bg, "setColorFilter", l.subtle);
        v.setInt(R.id.w_skip_bg, "setColorFilter", l.subtle);
        v.setTextColor(R.id.w_reset_t, l.primary);
        v.setTextColor(R.id.w_skip_t, l.primary);
        v.setInt(R.id.w_toggle_bg, "setColorFilter", l.btnBg);
        v.setTextColor(R.id.w_toggle_t, l.btnIcon);
        v.setTextViewText(R.id.w_toggle_t, n.run ? "Pause" : (n.paused ? "Resume" : "Start"));
        v.setOnClickPendingIntent(R.id.w_reset, service(c, TimerService.A_RESET, 24));
        v.setOnClickPendingIntent(R.id.w_toggle, service(c, TimerService.A_TOGGLE, 20));
        v.setOnClickPendingIntent(R.id.w_skip, service(c, TimerService.A_SKIP, 23));
        v.setOnClickPendingIntent(R.id.w_settings, openLook(c, id));
        v.setOnClickPendingIntent(R.id.widget_root, openApp(c));
        return v;
    }

    // ---------- pictures drawn for the widgets ----------

    /** The ring: a faint track and the time left as an arc from the top, like the app's clock face. */
    static Bitmap ringBitmap(int px, float fraction, int track, int fill, float density) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        float sw = Math.max(5 * density, px * 0.065f);
        p.setStrokeWidth(sw);
        RectF r = new RectF(sw / 2 + 1, sw / 2 + 1, px - sw / 2 - 1, px - sw / 2 - 1);
        p.setColor(track);
        cv.drawOval(r, p);
        float f = Math.max(0f, Math.min(1f, fraction));
        if (f > 0) {
            p.setColor(fill);
            cv.drawArc(r, -90, 360f * f, false, p);
        }
        return b;
    }

    /** The control bar's progress: how far through the session you are. */
    static Bitmap barBitmap(int w, int h, float fraction, int track, int fill) {
        Bitmap b = Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float r = h / 2f;
        p.setColor(track);
        cv.drawRoundRect(new RectF(0, 0, w, h), r, r, p);
        float f = Math.max(0f, Math.min(1f, fraction));
        if (f > 0) {
            p.setColor(fill);
            cv.drawRoundRect(new RectF(0, 0, Math.max(h, w * f), h), r, r, p);
        }
        return b;
    }

    // ---------- taps ----------

    private static PendingIntent service(Context c, String action, int rc) {
        Intent i = new Intent(c, TimerService.class).setAction(action);
        return PendingIntent.getForegroundService(c, rc, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Opens the look screen for this one widget. */
    private static PendingIntent openLook(Context c, int id) {
        Intent i = new Intent(c, WidgetSettingsActivity.class)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        return PendingIntent.getActivity(c, 100000 + id, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent openApp(Context c) {
        Intent i = new Intent(c, MainActivity.class)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        return PendingIntent.getActivity(c, 22, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
