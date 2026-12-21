package com.pomodoro.tomato;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import java.util.Locale;

/**
 * The square home screen widget: the mode, a live countdown and a Start/Pause button.
 * Its look (background colour, how solid it is, text colour) is set in Widget look, the same way as in Salah Streak.
 */
public final class Widgets {
    private Widgets() {}

    public static final class Timer extends AppWidgetProvider {
        @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { updateAll(c); }
        @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { updateAll(c); }
    }

    // ---------- look settings ----------

    static final String[] STYLE_IDS = {"mode", "white", "tomato", "leaf", "charcoal", "black"};
    static final String[] STYLE_NAMES = {"Timer", "White", "Tomato", "Leaf", "Charcoal", "Black"};
    static final String[] TEXT_IDS = {"auto", "light", "dark"};
    static final String[] TEXT_NAMES = {"Auto", "Light", "Dark"};

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("pomodoro", Context.MODE_PRIVATE);
    }

    static String style(Context c) { return prefs(c).getString("w_style", "mode"); }
    static int opacity(Context c) { return prefs(c).getInt("w_opacity", 100); }
    static String text(Context c) { return prefs(c).getString("w_text", "auto"); }
    static void setStyle(Context c, String v) { prefs(c).edit().putString("w_style", v).apply(); }
    static void setOpacity(Context c, int v) { prefs(c).edit().putInt("w_opacity", v).apply(); }
    static void setText(Context c, String v) { prefs(c).edit().putString("w_text", v).apply(); }

    /** "Timer" follows the session: tomato red for focus, green for breaks. */
    static int styleColor(String style, int mode) {
        switch (style) {
            case "white": return 0xFFFFFFFF;
            case "tomato": return MainActivity.COL[Engine.FOCUS];
            case "leaf": return MainActivity.COL[Engine.SHORT];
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

    /** Colours for the widget, from the look settings. */
    static final class Look {
        int bg, alpha, primary, secondary, btnBg, btnIcon;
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
        } else {
            l.primary = 0xFF2B1712;
            l.secondary = 0xFF7B5C54;
            l.btnBg = accent;
            l.btnIcon = 0xFFFFFFFF;
        }
        return l;
    }

    // ---------- drawing ----------

    public static void updateAll(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            int[] ids = m.getAppWidgetIds(new ComponentName(c, Timer.class));
            if (ids == null || ids.length == 0) return;
            RemoteViews v = timer(c, Engine.get(c));
            for (int id : ids) m.updateAppWidget(id, v);
        } catch (RuntimeException ignored) {
            // a widget refresh must never crash the app
        }
    }

    private static RemoteViews timer(Context c, Engine e) {
        int m = e.notifMode();
        long rem = e.remaining(m), tot = e.total(m);
        boolean run = e.runMode == m;
        Look l = look(style(c), opacity(c), text(c), m);

        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_timer);
        v.setInt(R.id.widget_bg, "setColorFilter", l.bg);
        v.setInt(R.id.widget_bg, "setImageAlpha", l.alpha);
        v.setInt(R.id.w_icon, "setColorFilter", l.primary);
        v.setInt(R.id.w_settings, "setColorFilter", l.secondary);
        v.setTextColor(R.id.w_mode, l.primary);
        v.setTextColor(R.id.w_time, l.primary);
        v.setTextColor(R.id.w_time_static, l.primary);
        v.setTextColor(R.id.w_state, l.secondary);
        v.setInt(R.id.w_toggle_bg, "setColorFilter", l.btnBg);
        v.setInt(R.id.w_toggle_icon, "setColorFilter", l.btnIcon);

        v.setTextViewText(R.id.w_mode, Engine.NAMES[m]);
        if (run) {
            // A running chronometer counts down by itself, so the widget needs no updates every second.
            v.setViewVisibility(R.id.w_time, View.VISIBLE);
            v.setViewVisibility(R.id.w_time_static, View.GONE);
            v.setChronometerCountDown(R.id.w_time, true);
            v.setChronometer(R.id.w_time, SystemClock.elapsedRealtime() + rem, null, true);
        } else {
            // Paused or ready: plain text, which stays right however long it sits there.
            v.setChronometer(R.id.w_time, SystemClock.elapsedRealtime(), null, false);
            v.setViewVisibility(R.id.w_time, View.GONE);
            v.setViewVisibility(R.id.w_time_static, View.VISIBLE);
            v.setTextViewText(R.id.w_time_static, TomatoView.fmt(rem));
        }
        v.setTextViewText(R.id.w_state, run ? e.sessionShort() : (rem < tot ? "Paused" : "Ready"));
        v.setImageViewResource(R.id.w_toggle_icon, run ? R.drawable.ic_pause : R.drawable.ic_play);
        v.setContentDescription(R.id.w_toggle,
                (run ? "Pause " : rem < tot ? "Resume " : "Start ") + Engine.NAMES[m].toLowerCase(Locale.US));

        v.setOnClickPendingIntent(R.id.w_toggle, toggle(c));
        v.setOnClickPendingIntent(R.id.w_settings, openLook(c));
        v.setOnClickPendingIntent(R.id.widget_root, openApp(c));
        return v;
    }

    private static PendingIntent toggle(Context c) {
        Intent i = new Intent(c, TimerService.class).setAction(TimerService.A_TOGGLE);
        return PendingIntent.getForegroundService(c, 20, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent openLook(Context c) {
        Intent i = new Intent(c, WidgetSettingsActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        return PendingIntent.getActivity(c, 21, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent openApp(Context c) {
        Intent i = new Intent(c, MainActivity.class)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        return PendingIntent.getActivity(c, 22, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
