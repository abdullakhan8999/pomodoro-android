package com.pomodoro.tomato;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import java.util.Calendar;

/**
 * Timer state and settings, shared by the screen and the background service.
 *
 * Each mode (focus, short break, long break) keeps its own time left. The tabs only change which mode is
 * on screen: looking at another tab never stops or resets the session that is running. At most one mode
 * runs at a time; starting a different one pauses the one that was running, keeping its time.
 */
public final class Engine {
    public static final int FOCUS = 0, SHORT = 1, LONG = 2;
    public static final String[] NAMES = {"Focus", "Short break", "Long break"};

    /** tickMin value meaning "tick every second for the whole session". */
    public static final int TICK_ALWAYS = 999;

    public static final int S_TICK_HI = 0, S_TICK_LO = 1, S_CHIME = 2, S_END_FOCUS = 3, S_END_BREAK = 4;

    public interface Sink { void play(int sound); }

    private static Engine inst;

    public static synchronized Engine get(Context c) {
        if (inst == null) inst = new Engine(c.getApplicationContext());
        return inst;
    }

    private final SharedPreferences sp;

    // Settings
    public int focusMin, shortMin, longMin, every, tickMin, chimeMin, volume;
    public boolean auto, tickBreak;

    // State
    public volatile int mode = FOCUS;      // the mode on screen
    public volatile int runMode = -1;      // the mode whose timer is running, or -1
    public volatile boolean running = false; // runMode >= 0
    public volatile int version = 0;
    public int done = 0;
    private final long[] total = new long[3], rem = new long[3];
    private long endAt; // for runMode; elapsedRealtime keeps counting in deep sleep
    private int lastSec = -1;

    // Today's stats
    public String day = "";
    public int todayN = 0, todayM = 0;

    private Engine(Context c) {
        sp = c.getSharedPreferences("pomodoro", Context.MODE_PRIVATE);
        focusMin = sp.getInt("focus", 25);
        shortMin = sp.getInt("short", 5);
        longMin = sp.getInt("long", 15);
        every = sp.getInt("every", 4);
        tickMin = sp.getInt("tick2", TICK_ALWAYS);
        chimeMin = sp.getInt("chime", 5);
        volume = sp.getInt("vol", 80);
        auto = sp.getBoolean("auto", true);
        tickBreak = sp.getBoolean("tickBreak", true);
        day = sp.getString("day", "");
        todayN = sp.getInt("n", 0);
        todayM = sp.getInt("m", 0);
        checkDay();
        // Session progress survives the app being closed.
        done = Math.max(0, Math.min(sp.getInt("done", 0), every));
        mode = Math.max(0, Math.min(sp.getInt("mode", FOCUS), 2));
        for (int m = 0; m < 3; m++) {
            long len = lenMs(m);
            total[m] = sp.getLong("tot" + m, len);
            rem[m] = Math.max(0, Math.min(sp.getLong("rem" + m, total[m]), total[m]));
            if (rem[m] == total[m] || rem[m] == 0) total[m] = rem[m] = len;
        }
        int rm = sp.getInt("runMode", -1);
        if (rm >= 0 && rm < 3) {
            long left = sp.getLong("endWall", 0) - System.currentTimeMillis();
            if (left > 0 && left <= total[rm]) { rem[rm] = left; startCore(rm); }
            else total[rm] = rem[rm] = lenMs(rm);
        }
    }

    public synchronized void save() {
        SharedPreferences.Editor ed = sp.edit()
                .putInt("done", done).putInt("mode", mode).putInt("runMode", runMode)
                .putLong("endWall", runMode >= 0 ? System.currentTimeMillis() + (endAt - SystemClock.elapsedRealtime()) : 0);
        for (int m = 0; m < 3; m++) ed.putLong("tot" + m, total[m]).putLong("rem" + m, rem[m]);
        ed
                .putInt("focus", focusMin).putInt("short", shortMin).putInt("long", longMin)
                .putInt("every", every).putInt("tick2", tickMin).putInt("chime", chimeMin)
                .putInt("vol", volume).putBoolean("auto", auto).putBoolean("tickBreak", tickBreak)
                .putString("day", day).putInt("n", todayN).putInt("m", todayM)
                .apply();
    }

    private static String dayKey() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.YEAR) + "-" + (c.get(Calendar.MONTH) + 1) + "-" + c.get(Calendar.DAY_OF_MONTH);
    }

    public synchronized void checkDay() {
        String k = dayKey();
        if (!k.equals(day)) { day = k; todayN = 0; todayM = 0; }
    }

    public long lenMs(int m) {
        int min = m == FOCUS ? focusMin : m == SHORT ? shortMin : longMin;
        return min * 60000L;
    }

    // ---------- reading ----------

    public synchronized long total(int m) { return total[m]; }

    public synchronized long remaining(int m) {
        return m == runMode ? Math.max(0, endAt - SystemClock.elapsedRealtime()) : rem[m];
    }

    /** The mode the notification follows: the running one, otherwise the one on screen. */
    public int notifMode() {
        int r = runMode;
        return r >= 0 ? r : mode;
    }

    public long remaining() { return remaining(notifMode()); }

    /** Seconds at the end of a session of mode m during which the clock ticks. */
    public int tickWindowSec(int m) {
        if (m == FOCUS) return tickMin * 60;
        if (!tickBreak || tickMin <= 0) return 0;
        return tickMin >= TICK_ALWAYS ? tickMin * 60 : 60;
    }

    /** "Session 2/4", short enough for the small widget. */
    public String sessionShort() {
        int k = Math.min(done, every);
        int cur = mode == FOCUS ? Math.min(done + 1, every) : k;
        return "Session " + cur + "/" + every;
    }

    public String sessionLabel() {
        int k = Math.min(done, every);
        int cur = mode == FOCUS ? Math.min(done + 1, every) : k;
        return "Session " + cur + " of " + every;
    }

    // ---------- actions ----------

    private void startCore(int m) {
        if (runMode == m) return;
        if (runMode >= 0) pauseCore();
        if (rem[m] <= 0) rem[m] = total[m];
        endAt = SystemClock.elapsedRealtime() + rem[m];
        lastSec = (int) Math.ceil(rem[m] / 1000.0);
        runMode = m;
        running = true;
        version++;
    }

    private void pauseCore() {
        if (runMode < 0) return;
        rem[runMode] = Math.max(0, endAt - SystemClock.elapsedRealtime());
        runMode = -1;
        running = false;
        version++;
    }

    /** Starts the mode on screen. Pass null from the service itself. */
    public synchronized void start(Context c) {
        if (runMode == mode) return;
        startCore(mode);
        save();
        if (c != null) TimerService.ensure(c);
        TimerService.poke();
    }

    /** Starts the mode the notification shows (its Start/Resume button). */
    public synchronized void startShown() {
        if (runMode >= 0) return;
        startCore(mode);
        save();
        TimerService.poke();
    }

    /** Pauses whatever is running. */
    public synchronized void pause() {
        pauseCore();
        save();
        TimerService.poke();
    }

    /** Resets the mode on screen to its full length. */
    public synchronized void reset() {
        if (runMode == mode) { runMode = -1; running = false; }
        total[mode] = rem[mode] = lenMs(mode);
        version++;
        save();
        TimerService.poke();
    }

    /** Resets one mode to its full length (the session board's Reset button). */
    public synchronized void resetMode(int m) {
        if (runMode == m) { runMode = -1; running = false; }
        total[m] = rem[m] = lenMs(m);
        version++;
        save();
        TimerService.poke();
    }

    /** Starts over: session 1 of the cycle, every timer back to full, nothing running. */
    public synchronized void resetSessions() {
        runMode = -1;
        running = false;
        done = 0;
        mode = FOCUS;
        for (int m = 0; m < 3; m++) total[m] = rem[m] = lenMs(m);
        version++;
        save();
        TimerService.poke();
    }

    /** Shows another mode. The running session, if any, carries on. */
    public synchronized void setMode(int m) {
        mode = m;
        if (m != runMode && rem[m] == total[m]) total[m] = rem[m] = lenMs(m);
        version++;
        save();
        TimerService.poke();
    }

    /**
     * Moves on from the mode on screen (or from the running one, when called from the notification).
     * If that session was running, the next one starts. Pass null from the service.
     */
    public synchronized void skip(Context c) {
        int from = c == null && runMode >= 0 ? runMode : mode;
        boolean was = runMode == from;
        advance(from, false, null);
        if (was) {
            startCore(mode);
            if (c != null) TimerService.ensure(c);
        }
        save();
        TimerService.poke();
    }

    public synchronized void applySettings() {
        for (int m = 0; m < 3; m++) if (m != runMode && rem[m] == total[m]) total[m] = rem[m] = lenMs(m);
        if (done > every) done = every;
        version++;
        save();
        TimerService.poke();
    }

    private void advance(int from, boolean completed, Sink sink) {
        if (completed && sink != null) sink.play(from == FOCUS ? S_END_FOCUS : S_END_BREAK);
        int next = FOCUS;
        if (from == FOCUS) {
            done++;
            if (completed) {
                checkDay();
                todayN++;
                todayM += Math.round(total[from] / 60000f);
            }
            next = done >= every ? LONG : SHORT;
        } else if (from == LONG) {
            done = 0;
        }
        if (runMode == from) { runMode = -1; running = false; }
        total[from] = rem[from] = lenMs(from);
        // The next mode keeps any time it was paused at; otherwise it starts fresh.
        if (next != runMode && (rem[next] <= 0 || rem[next] == total[next])) total[next] = rem[next] = lenMs(next);
        mode = next;
        version++;
        save();
    }

    /** Called about 20 times a second by the service's audio thread. */
    public synchronized void poll(Sink sink) {
        int m = runMode;
        if (m < 0) return;
        long left = endAt - SystemClock.elapsedRealtime();
        int s = left <= 0 ? 0 : (int) Math.ceil(left / 1000.0);
        if (s != lastSec) {
            onSecond(m, lastSec, s, sink);
            lastSec = s;
        }
        if (left <= 0) {
            advance(m, true, sink);
            if (auto) { startCore(mode); save(); }
        }
    }

    private void onSecond(int m, int prev, int s, Sink sink) {
        if (s <= 0) return;
        int w = tickWindowSec(m);
        if (w > 0 && s <= w && prev - s == 1) sink.play(s % 2 == 0 ? S_TICK_HI : S_TICK_LO);
        if (chimeMin > 0) {
            long p = chimeMin * 60L, tot = total[m] / 1000;
            if ((tot - s) / p > (tot - prev) / p) sink.play(S_CHIME);
        }
    }
}
