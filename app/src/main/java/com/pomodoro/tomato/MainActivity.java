package com.pomodoro.tomato;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

public class MainActivity extends Activity {
    static final int[] COL = {0xFFD4402C, 0xFF2E7A4E, 0xFF1D5A3C};
    /** True once the app's screen has been opened in this process (the widget can start the timer without it). */
    static volatile boolean opened;

    private Engine e;
    private float dp;
    private boolean night;
    private int panelBg, ink, mut, line, field;

    private LinearLayout root, panel, dots;
    private ScrollView sheet;
    private Button notifBtn;
    private TomatoView tv;
    private Button go;
    private final Button[] tabs = new Button[3];
    private TextView today, sess;
    private int lastMode = -1;
    private String dotKey = "";
    private final ArrayList<Runnable> syncs = new ArrayList<>();

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable loop = new Runnable() {
        @Override
        public void run() {
            refresh();
            h.postDelayed(this, 200);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        opened = true;
        e = Engine.get(this);
        dp = getResources().getDisplayMetrics().density;
        night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        panelBg = night ? 0xFF1E1513 : 0xFFFFFFFF;
        ink = night ? 0xFFF5EBE7 : 0xFF2B1712;
        mut = night ? 0xFFB7A199 : 0xFF7B5C54;
        line = night ? 0xFF3A2924 : 0xFFF1DFD8;
        field = night ? 0xFF2C1F1B : 0xFFFBF3F0;
        setContentView(buildUi());
        getWindow().setNavigationBarColor(panelBg);
        bars(false);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        for (Runnable r : syncs) r.run();
        TimerService.ensure(this); // keeps the timer notification showing while the app is open or in recents
        if (notifBtn != null) notifBtn.setVisibility(notificationsOn() ? View.GONE : View.VISIBLE);
        h.post(loop);
    }

    private boolean notificationsOn() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        return nm == null || nm.areNotificationsEnabled();
    }

    private void openNotificationSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onPause() {
        h.removeCallbacks(loop);
        super.onPause();
    }

    // ---------- UI ----------

    private View buildUi() {
        FrameLayout frame = new FrameLayout(this);

        // Timer screen
        root = vbox();
        int pad = px(20);
        root.setPadding(pad, px(14), pad, px(28));
        frame.addView(root, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout stage = root;

        LinearLayout header = hbox();
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = vbox();
        titles.addView(text("Pomodoro timer", 28, Color.WHITE, true));
        today = text("", 15, 0xEEFFFFFF, true);
        titles.addView(today);
        header.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        IconButton menu = new IconButton(this, IconButton.MENU, Color.WHITE, 0x33FFFFFF);
        menu.setContentDescription("Settings");
        menu.setOnClickListener(v -> showSettings(true));
        header.addView(menu, new LinearLayout.LayoutParams(px(48), px(48)));
        stage.addView(header, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout tabRow = hbox();
        tabRow.setGravity(Gravity.CENTER);
        tabRow.setPadding(px(4), px(4), px(4), px(4));
        tabRow.setBackground(round(0x2E000000, 26));
        for (int i = 0; i < 3; i++) {
            final int m = i;
            Button t = btn(Engine.NAMES[i], 14);
            t.setOnClickListener(v -> { e.setMode(m); refresh(); });
            tabs[i] = t;
            tabRow.addView(t, new LinearLayout.LayoutParams(0, px(44), 1));
        }
        stage.addView(tabRow, lp(-1, -2, 16));

        tv = new TomatoView(this, night);
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setOnClickListener(v -> {
            toggle();
            tv.animate().scaleX(0.95f).scaleY(0.95f).setDuration(70)
                    .withEndAction(() -> tv.animate().scaleX(1f).scaleY(1f).setDuration(140).start()).start();
        });
        LinearLayout.LayoutParams tvl = new LinearLayout.LayoutParams(-1, 0, 1f);
        tvl.topMargin = px(10);
        stage.addView(tv, tvl);

        LinearLayout ctl = hbox();
        ctl.setGravity(Gravity.CENTER);
        IconButton rs = new IconButton(this, IconButton.RESET);
        rs.setContentDescription("Reset");
        rs.setOnClickListener(v -> { e.reset(); refresh(); });
        go = btn("Start", 22);
        go.setOnClickListener(v -> toggle());
        IconButton sk = new IconButton(this, IconButton.SKIP);
        sk.setContentDescription("Skip to next session");
        sk.setOnClickListener(v -> { e.skip(this); refresh(); });
        ctl.addView(rs, new LinearLayout.LayoutParams(px(52), px(52)));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(px(172), px(64));
        glp.leftMargin = glp.rightMargin = px(18);
        ctl.addView(go, glp);
        ctl.addView(sk, new LinearLayout.LayoutParams(px(52), px(52)));
        stage.addView(ctl, lp(-1, -2, 12));

        LinearLayout dr = hbox();
        dr.setGravity(Gravity.CENTER);
        dots = hbox();
        dots.setGravity(Gravity.CENTER_VERTICAL);
        dr.addView(dots);
        sess = text("", 15, Color.WHITE, true);
        sess.setPadding(px(8), 0, 0, 0);
        dr.addView(sess);
        stage.addView(dr, lp(-1, -2, 18));

        // Settings screen, hidden until the menu button is tapped
        sheet = new ScrollView(this);
        sheet.setBackgroundColor(panelBg);
        sheet.setVisibility(View.GONE);
        frame.addView(sheet, new FrameLayout.LayoutParams(-1, -1));
        panel = vbox();
        panel.setPadding(pad, px(12), pad, px(36));
        sheet.addView(panel, new ScrollView.LayoutParams(-1, -2));

        LinearLayout bar = hbox();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(text("Settings", 26, ink, true), new LinearLayout.LayoutParams(0, -2, 1));
        IconButton close = new IconButton(this, IconButton.CLOSE, ink, field);
        close.setContentDescription("Close settings");
        close.setOnClickListener(v -> showSettings(false));
        bar.addView(close, new LinearLayout.LayoutParams(px(48), px(48)));
        panel.addView(bar);
        panel.addView(head("Session lengths"));
        item(stepper("Focus (minutes)", 1, 180, true, () -> e.focusMin, v -> e.focusMin = v));
        item(stepper("Short break (minutes)", 1, 60, false, () -> e.shortMin, v -> e.shortMin = v));
        item(stepper("Long break (minutes)", 1, 90, true, () -> e.longMin, v -> e.longMin = v));
        item(stepper("Long break after (sessions)", 2, 8, false, () -> e.every, v -> e.every = v));
        item(toggle("Start next session automatically", () -> e.auto, v -> e.auto = v));
        Button resetAll = chip("Reset sessions");
        resetAll.setOnClickListener(v -> {
            e.resetSessions();
            refresh();
            Toast.makeText(this, "Back to session 1 with full timers", Toast.LENGTH_SHORT).show();
        });
        panel.addView(resetAll, lp(-1, px(48), 14));

        panel.addView(head("Sounds"));
        item(choice("Clock ticking (every second)", new int[]{Engine.TICK_ALWAYS, 5, 3, 1, 0},
                new String[]{"Always", "Last 5", "Last 3", "Last 1", "Off"}, () -> e.tickMin, v -> e.tickMin = v));
        item(toggle("Tick during breaks too", () -> e.tickBreak, v -> e.tickBreak = v));
        item(choice("Chime every", new int[]{0, 5, 10},
                new String[]{"Off", "5 min", "10 min"}, () -> e.chimeMin, v -> e.chimeMin = v));
        item(volume());

        LinearLayout tests = hbox();
        String[] tn = {"Test tick", "Test chime", "Test bell"};
        int[] ids = {Engine.S_TICK_HI, Engine.S_CHIME, Engine.S_END_FOCUS};
        for (int i = 0; i < 3; i++) {
            final int id = ids[i];
            Button t = chip(tn[i]);
            t.setOnClickListener(v -> Sounds.preview(id, e.volume));
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, px(44), 1);
            if (i > 0) tl.leftMargin = px(8);
            tests.addView(t, tl);
        }
        panel.addView(tests, lp(-1, -2, 18));

        panel.addView(head("Home screen widgets"));
        panel.addView(WidgetLook.card(this, night, -1), lp(-1, -2, 6));

        notifBtn = chip("Turn on notifications");
        notifBtn.setOnClickListener(v -> openNotificationSettings());
        notifBtn.setVisibility(notificationsOn() ? View.GONE : View.VISIBLE);
        panel.addView(notifBtn, lp(-1, px(48), 12));

        Button bat = chip("Allow running in the background");
        bat.setOnClickListener(v -> askBattery());
        panel.addView(bat, lp(-1, px(48), 12));

        TextView note = text("Sounds use your phone's alarm volume. The timer keeps running, ticking and ringing "
                + "with the screen locked. Its notification stays in the panel while the app is open or in your "
                + "recent apps; swipe the app out of recents to stop it. If your phone still stops the timer, "
                + "tap Allow running in the background and choose Allow or Unrestricted.", 14, mut, false);
        panel.addView(note, lp(-1, -2, 16));
        return frame;
    }

    private void refresh() {
        int m = e.mode;
        long rem = e.remaining(m), tot = e.total(m);
        boolean here = e.runMode == m;
        if (m != lastMode) {
            int col = COL[m];
            lastMode = m;
            root.setBackgroundColor(col);
            if (sheet.getVisibility() != View.VISIBLE) getWindow().setStatusBarColor(col);
            go.setBackground(ripple(Color.WHITE, 32, 0x33000000));
            go.setTextColor(col);
            for (int i = 0; i < 3; i++) {
                boolean on = i == m;
                tabs[i].setBackground(on ? ripple(Color.WHITE, 22, 0x22000000) : ripple(Color.TRANSPARENT, 22, 0x33FFFFFF));
                tabs[i].setTextColor(on ? col : Color.WHITE);
                tabs[i].setSelected(on);
            }
        }
        int w = e.tickWindowSec(m);
        boolean hot = here && w > 0 && Math.ceil(rem / 1000.0) <= Math.min(w, 60);
        String label = here ? Engine.NAMES[m] : (rem < tot ? "Tap to resume" : "Tap to start");
        tv.set(rem, tot, label, hot);
        go.setText(here ? "Pause" : (rem < tot ? "Resume" : "Start"));

        int k = Math.min(e.done, e.every);
        String key = k + "/" + e.every;
        if (!key.equals(dotKey)) {
            dotKey = key;
            dots.removeAllViews();
            for (int i = 0; i < e.every; i++) {
                View d = new View(this);
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setStroke(px(2), Color.WHITE);
                g.setColor(i < k ? Color.WHITE : Color.TRANSPARENT);
                d.setBackground(g);
                LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(px(13), px(13));
                dl.leftMargin = dl.rightMargin = px(4);
                dots.addView(d, dl);
            }
        }
        int run = e.runMode;
        if (run >= 0 && run != m) sess.setText(Engine.NAMES[run] + " running · " + TomatoView.fmt(e.remaining(run)));
        else sess.setText(e.sessionLabel());
        e.checkDay();
        today.setText("Today: " + e.todayN + (e.todayN == 1 ? " session" : " sessions") + " · " + e.todayM + " min focused");
    }

    private void toggle() {
        if (e.runMode == e.mode) e.pause(); else e.start(this);
        refresh();
    }

    private void showSettings(boolean show) {
        sheet.animate().cancel();
        if (show) {
            for (Runnable r : syncs) r.run();
            sheet.setAlpha(0f);
            sheet.setTranslationY(px(24));
            sheet.setVisibility(View.VISIBLE);
            sheet.scrollTo(0, 0);
            sheet.animate().alpha(1f).translationY(0).setDuration(180).start();
            getWindow().setStatusBarColor(panelBg);
        } else {
            sheet.animate().alpha(0f).translationY(px(24)).setDuration(150)
                    .withEndAction(() -> sheet.setVisibility(View.GONE)).start();
            getWindow().setStatusBarColor(COL[e.mode]);
        }
        bars(show);
    }

    /** Dark status-bar icons on the light settings screen, white icons on the coloured timer screen. */
    private void bars(boolean settingsOpen) {
        int f = 0;
        if (!night) {
            f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            if (settingsOpen) f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(f);
    }

    @Override
    public void onBackPressed() {
        if (sheet != null && sheet.getVisibility() == View.VISIBLE) showSettings(false);
        else super.onBackPressed();
    }

    private void changed() {
        e.applySettings();
        refresh();
    }

    private void askBattery() {
        PowerManager pm = getSystemService(PowerManager.class);
        if (pm != null && pm.isIgnoringBatteryOptimizations(getPackageName())) {
            Toast.makeText(this, "Already allowed to run in the background", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception ex) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Exception ignored) {
            }
        }
    }

    // ---------- settings rows ----------

    private void item(View v) {
        panel.addView(v);
        View d = new View(this);
        d.setBackgroundColor(line);
        panel.addView(d, new LinearLayout.LayoutParams(-1, Math.max(1, px(1))));
    }

    private LinearLayout row() {
        LinearLayout r = hbox();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(px(60));
        return r;
    }

    private View stepper(String label, int lo, int hi, boolean big, IntSupplier get, IntConsumer set) {
        LinearLayout r = row();
        r.addView(text(label, 16, ink, true), new LinearLayout.LayoutParams(0, -2, 1));
        Button minus = chip("\u2212"), plus = chip("+");
        minus.setTextSize(20);
        plus.setTextSize(20);
        minus.setContentDescription("Less");
        plus.setContentDescription("More");
        TextView val = text("", 17, ink, true);
        val.setGravity(Gravity.CENTER);
        Runnable sync = () -> val.setText(String.valueOf(get.getAsInt()));
        minus.setOnClickListener(v -> {
            int x = get.getAsInt();
            set.accept(Math.max(lo, big && x > 5 ? x - 5 : x - 1));
            sync.run();
            changed();
        });
        plus.setOnClickListener(v -> {
            int x = get.getAsInt();
            set.accept(Math.min(hi, big && x >= 5 ? x + 5 : x + 1));
            sync.run();
            changed();
        });
        r.addView(minus, new LinearLayout.LayoutParams(px(44), px(44)));
        r.addView(val, new LinearLayout.LayoutParams(px(52), -2));
        r.addView(plus, new LinearLayout.LayoutParams(px(44), px(44)));
        sync.run();
        syncs.add(sync);
        return r;
    }

    private View toggle(String label, BooleanSupplier get, Consumer<Boolean> set) {
        LinearLayout r = row();
        r.addView(text(label, 16, ink, true), new LinearLayout.LayoutParams(0, -2, 1));
        Switch sw = new Switch(this);
        int[][] st = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(st, new int[]{COL[0], night ? 0xFFBFB3AF : 0xFFFFFFFF}));
        sw.setTrackTintList(new ColorStateList(st, new int[]{0x88D4402C, night ? 0xFF5A4842 : 0xFFCDBDB7}));
        sw.setChecked(get.getAsBoolean());
        sw.setOnCheckedChangeListener((b, c) -> { set.accept(c); changed(); });
        syncs.add(() -> sw.setChecked(get.getAsBoolean()));
        r.addView(sw);
        return r;
    }

    private View choice(String label, int[] vals, String[] names, IntSupplier get, IntConsumer set) {
        LinearLayout box = vbox();
        box.setPadding(0, px(14), 0, px(14));
        box.addView(text(label, 16, ink, true));
        LinearLayout seg = hbox();
        Button[] bs = new Button[vals.length];
        Runnable sync = () -> {
            for (int i = 0; i < vals.length; i++) {
                boolean on = vals[i] == get.getAsInt();
                bs[i].setBackground(ripple(on ? COL[0] : field, 22, 0x33000000));
                bs[i].setTextColor(on ? Color.WHITE : ink);
            }
        };
        for (int i = 0; i < vals.length; i++) {
            final int v = vals[i];
            Button b = btn(names[i], 14);
            b.setOnClickListener(x -> { set.accept(v); sync.run(); changed(); });
            bs[i] = b;
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, px(44), 1);
            if (i > 0) l.leftMargin = px(6);
            seg.addView(b, l);
        }
        box.addView(seg, lp(-1, -2, 10));
        sync.run();
        syncs.add(sync);
        return box;
    }

    private View volume() {
        LinearLayout r = row();
        r.addView(text("Volume", 16, ink, true), new LinearLayout.LayoutParams(0, -2, 0.8f));
        SeekBar sb = new SeekBar(this);
        sb.setMax(100);
        sb.setProgress(e.volume);
        sb.setProgressTintList(ColorStateList.valueOf(COL[0]));
        sb.setThumbTintList(ColorStateList.valueOf(COL[0]));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) { if (user) e.volume = p; }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { changed(); }
        });
        r.addView(sb, new LinearLayout.LayoutParams(0, px(48), 1.4f));
        return r;
    }

    // ---------- helpers ----------

    private int px(float v) { return Math.round(v * dp); }

    private LinearLayout.LayoutParams lp(int w, int h, int topDp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(w, h);
        l.topMargin = px(topDp);
        return l;
    }

    private LinearLayout vbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout hbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button btn(String s, float sp) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(sp);
        b.setAllCaps(false);
        b.setStateListAnimator(null);
        b.setBackground(null);
        b.setTextColor(Color.WHITE);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setPadding(px(6), 0, px(6), 0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        return b;
    }

    private Button chip(String s) {
        Button b = btn(s, 15);
        b.setTextColor(ink);
        b.setBackground(ripple(field, 22, 0x22000000));
        return b;
    }

    private TextView head(String s) {
        TextView t = text(s, 14, mut, true);
        t.setPadding(0, px(22), 0, px(2));
        return t;
    }

    private GradientDrawable round(int color, float rDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(px(rDp));
        return g;
    }

    private Drawable ripple(int color, float rDp, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), round(color, rDp), round(Color.WHITE, rDp));
    }
}
