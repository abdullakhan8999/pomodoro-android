package com.pomodoro.tomato;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.Arrays;

/**
 * Foreground service that owns the timer notification and keeps the timer alive with the screen off.
 *
 * The notification stays in the panel for as long as the app is open or in recent apps, running or not.
 * If the user clears it, it is posted again. It goes away when the app is swiped out of recents.
 *
 * While a session runs, an audio thread streams sound continuously (silence between ticks and bells),
 * which both paces the timer and keeps the phone from pausing it.
 */
public class TimerService extends Service implements Engine.Sink {
    static final String CH = "timer";
    static final String A_PAUSE = "com.pomodoro.tomato.PAUSE";
    static final String A_SKIP = "com.pomodoro.tomato.SKIP";
    static final String A_START = "com.pomodoro.tomato.START";
    static final String A_REPOST = "com.pomodoro.tomato.REPOST";
    static final String A_TOGGLE = "com.pomodoro.tomato.TOGGLE"; // the widgets' Start/Pause button
    static final String A_RESET = "com.pomodoro.tomato.RESET";   // the session board's Reset button
    private static final int NID = 1;

    private static volatile TimerService inst;

    private static final class Voice {
        final float[] b;
        int p;
        Voice(float[] b) { this.b = b; }
    }

    private final Handler h = new Handler(Looper.getMainLooper());
    private final ArrayList<Voice> voices = new ArrayList<>();
    private Thread th;
    private volatile boolean alive;   // the audio thread keeps going while true
    private volatile boolean created; // the service is up and owns the notification
    private PowerManager pm;
    private PowerManager.WakeLock wl;

    /** Starts the service (or delivers a fresh start to it) so the notification is showing. */
    static void ensure(Context c) {
        try {
            c.startForegroundService(new Intent(c, TimerService.class));
        } catch (Exception ignored) {
        }
    }

    /** Asks a running service to redraw its notification after the timer state changed. */
    static void poke() {
        TimerService s = inst;
        if (s != null) s.h.post(s::refresh);
    }

    @Override
    public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationChannel ch = new NotificationChannel(CH, "Timer", NotificationManager.IMPORTANCE_LOW);
        ch.setSound(null, null);
        ch.setShowBadge(false);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        pm = getSystemService(PowerManager.class);
        created = true;
        inst = this;
    }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        Engine e = Engine.get(this);
        String a = i == null ? null : i.getAction();
        if (A_PAUSE.equals(a)) e.pause();
        else if (A_SKIP.equals(a)) e.skip(null);
        else if (A_START.equals(a)) e.startShown();
        else if (A_TOGGLE.equals(a)) { if (e.running) e.pause(); else e.startShown(); }
        else if (A_RESET.equals(a)) e.resetMode(e.notifMode());
        // A_REPOST (the user cleared the notification) needs nothing more: it is posted again below.
        Notification n = build(e);
        if (Build.VERSION.SDK_INT >= 29) startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(NID, n);
        if (e.running) {
            startThread();
        } else {
            Widgets.updateAll(this);
            // Tapped on a widget with the app never opened, and nothing is running: no notification to keep.
            if (!MainActivity.opened && (th == null || !th.isAlive())) {
                created = false;
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
            }
        }
        return START_NOT_STICKY;
    }

    /** The app was swiped out of recent apps: stop the timer and remove the notification. */
    @Override
    public void onTaskRemoved(Intent rootIntent) {
        Engine.get(this).pause();
        Widgets.updateAll(this);
        created = false;
        alive = false;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        alive = false;
        created = false;
        if (inst == this) inst = null;
        super.onDestroy();
    }

    /** Engine.Sink: queue a sound to mix into the stream. Runs on the audio thread. */
    @Override
    public void play(int sound) {
        voices.add(new Voice(Sounds.bank()[sound]));
    }

    private void startThread() {
        if (th != null && th.isAlive()) return;
        alive = true;
        th = new Thread(this::run, "pomodoro-audio");
        th.start();
    }

    private void run() {
        Engine e = Engine.get(this);
        wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pomodoro:timer");
        wl.acquire(6 * 3600 * 1000L);
        int postedVersion = -1;
        long postedSec = -1;
        AudioTrack t = null;
        try {
            short[] out = new short[Sounds.SR / 20]; // 50 ms per chunk
            float[] acc = new float[out.length];
            int min = AudioTrack.getMinBufferSize(Sounds.SR, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            t = Sounds.track(AudioTrack.MODE_STREAM, Math.max(min, out.length * 4));
            t.play();
            int idle = 0;
            while (alive) {
                e.poll(this);
                mixInto(out, acc, Sounds.gain(e.volume));
                if (t.write(out, 0, out.length) < 0) throw new IllegalStateException("audio write failed");
                // Redraw the notification when the state changes, and every second while the screen is on.
                long sec = (e.remaining() + 999) / 1000;
                int v = e.version;
                if (v != postedVersion || (sec != postedSec && pm.isInteractive())) {
                    postedVersion = v;
                    postedSec = sec;
                    h.post(this::refresh);
                }
                if (!e.running && voices.isEmpty()) {
                    if (++idle > 6) break;
                } else idle = 0;
            }
        } catch (Exception ex) {
            // No audio: keep the timer itself running silently.
            while (alive && e.running) {
                voices.clear();
                e.poll(this);
                long sec = (e.remaining() + 999) / 1000;
                int v = e.version;
                if (v != postedVersion || (sec != postedSec && pm.isInteractive())) {
                    postedVersion = v;
                    postedSec = sec;
                    h.post(this::refresh);
                }
                SystemClock.sleep(200);
            }
        } finally {
            if (t != null) {
                try { t.stop(); } catch (Exception ignored) { }
                t.release();
            }
            if (wl.isHeld()) wl.release();
            h.post(this::threadEnded);
        }
    }

    private void mixInto(short[] out, float[] acc, float g) {
        Arrays.fill(acc, 0f);
        for (int k = voices.size() - 1; k >= 0; k--) {
            Voice v = voices.get(k);
            int n = Math.min(acc.length, v.b.length - v.p);
            for (int i = 0; i < n; i++) acc[i] += v.b[v.p + i];
            v.p += n;
            if (v.p >= v.b.length) voices.remove(k);
        }
        for (int i = 0; i < out.length; i++) {
            float x = Math.max(-1f, Math.min(1f, acc[i] * g));
            out[i] = (short) (x * 32767);
        }
    }

    /** The session stopped (paused, finished, or reset). The service and its notification stay. */
    private void threadEnded() {
        if (!created) return;
        if (Engine.get(this).running) { startThread(); return; }
        refresh();
        // Started from the widget with the app never opened: nothing to keep a notification for once paused.
        if (!MainActivity.opened) {
            created = false;
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
    }

    private int widgetVersion = -1;
    private long widgetAt = 0;

    private void refresh() {
        if (!created) return;
        Engine e = Engine.get(this);
        getSystemService(NotificationManager.class).notify(NID, build(e));
        // Widget countdowns tick by themselves; redraw when the timer's state changes,
        // and every 30 seconds while running so the ring and progress bar move on.
        long now = SystemClock.elapsedRealtime();
        if (e.version != widgetVersion || (e.running && now - widgetAt >= 30000)) {
            widgetVersion = e.version;
            widgetAt = now;
            Widgets.updateAll(this);
        }
    }

    private Notification build(Engine e) {
        int m = e.notifMode();
        long rem = e.remaining(m), tot = Math.max(1, e.total(m));
        String time = TomatoView.fmt(rem);
        String name = Engine.NAMES[m];
        String text;
        if (e.running) text = e.sessionLabel();
        else if (rem < tot) text = "Paused · " + e.sessionLabel();
        else text = "Ready to start · " + e.sessionLabel();

        Intent open = new Intent(this, MainActivity.class)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification.Builder b = new Notification.Builder(this, CH)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(time + "  ·  " + name)
                .setContentText(text)
                .setProgress((int) (tot / 1000), (int) ((tot - rem) / 1000), false)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setContentIntent(pi)
                .setDeleteIntent(service(A_REPOST, 3))
                .setColor(MainActivity.COL[m])
                .setVisibility(Notification.VISIBILITY_PUBLIC);
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        if (e.running) b.addAction(action("Pause", A_PAUSE, 1));
        else b.addAction(action(rem < tot ? "Resume" : "Start", A_START, 4));
        b.addAction(action("Skip", A_SKIP, 2));
        return b.build();
    }

    private PendingIntent service(String act, int rc) {
        Intent i = new Intent(this, TimerService.class).setAction(act);
        return PendingIntent.getForegroundService(this, rc, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification.Action action(String title, String act, int rc) {
        return new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), title,
                service(act, rc)).build();
    }
}
