package com.pomodoro.tomato;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import java.util.Calendar;

/** Timer state and settings, shared by the screen and the background service. */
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
    public volatile int mode = FOCUS;
    public volatile boolean running = false;
    public volatile int version = 0;
    public int done = 0;
    public long totalMs, remMs, endAt; // endAt uses elapsedRealtime, which keeps counting in deep sleep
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
        totalMs = remMs = lenMs(mode);
    }

    public synchronized void save() {
        sp.edit()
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

    public synchronized long remaining() {
        return running ? Math.max(0, endAt - SystemClock.elapsedRealtime()) : remMs;
    }

    /** Seconds at the end of the current session during which the clock ticks. */
    public int tickWindowSec() {
        if (mode == FOCUS) return tickMin * 60;
        if (!tickBreak || tickMin <= 0) return 0;
        return tickMin >= TICK_ALWAYS ? tickMin * 60 : 60;
    }

    public String sessionLabel() {
        int k = Math.min(done, every);
        int cur = mode == FOCUS ? Math.min(done + 1, every) : k;
        return "Session " + cur + " of " + every;
    }

    private boolean startCore() {
        if (running) return false;
        if (remMs <= 0) remMs = totalMs;
        endAt = SystemClock.elapsedRealtime() + remMs;
        lastSec = (int) Math.ceil(remMs / 1000.0);
        running = true;
        version++;
        return true;
    }

    /** Pass null from the service itself. */
    public synchronized void start(Context c) {
        if (!startCore()) return;
        if (c != null) TimerService.ensure(c);
        TimerService.poke();
    }

    public synchronized void pause() {
        if (!running) return;
        remMs = Math.max(0, endAt - SystemClock.elapsedRealtime());
        running = false;
        version++;
        TimerService.poke();
    }

    public synchronized void reset() {
        running = false;
        remMs = totalMs;
        version++;
        TimerService.poke();
    }

    public synchronized void setMode(int m) {
        running = false;
        mode = m;
        totalMs = remMs = lenMs(m);
        version++;
        TimerService.poke();
    }

    /** Moves to the next session. Keeps running if it was running. Pass null from the service. */
    public synchronized void skip(Context c) {
        boolean was = running;
        advance(false, null);
        if (was) {
            startCore();
            if (c != null) TimerService.ensure(c);
        }
        TimerService.poke();
    }

    public synchronized void applySettings() {
        if (!running && remMs == totalMs) totalMs = remMs = lenMs(mode);
        if (done > every) done = every;
        version++;
        save();
        TimerService.poke();
    }

    private void advance(boolean completed, Sink sink) {
        int was = mode;
        if (completed && sink != null) sink.play(was == FOCUS ? S_END_FOCUS : S_END_BREAK);
        int next = FOCUS;
        if (was == FOCUS) {
            done++;
            if (completed) {
                checkDay();
                todayN++;
                todayM += Math.round(totalMs / 60000f);
            }
            next = done >= every ? LONG : SHORT;
        } else if (was == LONG) {
            done = 0;
        }
        mode = next;
        totalMs = remMs = lenMs(next);
        running = false;
        version++;
        save();
    }

    /** Called about 20 times a second by the service's audio thread. */
    public synchronized void poll(Sink sink) {
        if (!running) return;
        long rem = endAt - SystemClock.elapsedRealtime();
        int s = rem <= 0 ? 0 : (int) Math.ceil(rem / 1000.0);
        if (s != lastSec) {
            onSecond(lastSec, s, sink);
            lastSec = s;
        }
        if (rem <= 0) {
            advance(true, sink);
            if (auto) startCore();
        }
    }

    private void onSecond(int prev, int s, Sink sink) {
        if (s <= 0) return;
        int w = tickWindowSec();
        if (w > 0 && s <= w && prev - s == 1) sink.play(s % 2 == 0 ? S_TICK_HI : S_TICK_LO);
        if (chimeMin > 0) {
            long p = chimeMin * 60L, tot = totalMs / 1000;
            if ((tot - s) / p > (tot - prev) / p) sink.play(S_CHIME);
        }
    }
}
