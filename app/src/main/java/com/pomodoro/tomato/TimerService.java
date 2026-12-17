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
 * Foreground service that keeps the timer alive with the screen off.
 * An audio thread streams sound continuously (silence between ticks and bells),
 * which both paces the timer and keeps the phone from pausing it.
 */
public class TimerService extends Service implements Engine.Sink {
    static final String CH = "timer";
    static final String A_PAUSE = "com.pomodoro.tomato.PAUSE";
    static final String A_SKIP = "com.pomodoro.tomato.SKIP";
    private static final int NID = 1;

    private static final class Voice {
        final float[] b;
        int p;
        Voice(float[] b) { this.b = b; }
    }

    private final Handler h = new Handler(Looper.getMainLooper());
    private final ArrayList<Voice> voices = new ArrayList<>();
    private Thread th;
    private volatile boolean alive;
    private PowerManager.WakeLock wl;

    static void ensure(Context c) {
        try {
            c.startForegroundService(new Intent(c, TimerService.class));
        } catch (Exception ignored) {
        }
    }

    @Override
    public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationChannel ch = new NotificationChannel(CH, "Timer", NotificationManager.IMPORTANCE_LOW);
        ch.setSound(null, null);
        ch.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        Engine e = Engine.get(this);
        String a = i == null ? null : i.getAction();
        if (A_PAUSE.equals(a)) e.pause();
        else if (A_SKIP.equals(a)) e.skip(null);
        Notification n = build(e);
        if (Build.VERSION.SDK_INT >= 29) startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(NID, n);
        startThread();
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        alive = false;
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
        PowerManager pm = getSystemService(PowerManager.class);
        wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pomodoro:timer");
        wl.acquire(6 * 3600 * 1000L);
        int posted = -1;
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
                int v = e.version;
                if (v != posted) { posted = v; h.post(this::refresh); }
                if (!e.running && voices.isEmpty()) {
                    if (++idle > 6) break;
                } else idle = 0;
            }
        } catch (Exception ex) {
            // No audio: keep the timer itself running silently.
            while (alive && e.running) {
                voices.clear();
                e.poll(this);
                int v = e.version;
                if (v != posted) { posted = v; h.post(this::refresh); }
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

    private void threadEnded() {
        if (!alive) return;
        if (Engine.get(this).running) { startThread(); return; }
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void refresh() {
        if (!alive) return;
        Engine e = Engine.get(this);
        if (e.running) getSystemService(NotificationManager.class).notify(NID, build(e));
    }

    private Notification build(Engine e) {
        Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = new Notification.Builder(this, CH)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(Engine.NAMES[e.mode])
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pi)
                .setColor(MainActivity.COL[e.mode])
                .setVisibility(Notification.VISIBILITY_PUBLIC);
        if (e.running) {
            b.setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .setShowWhen(true)
                    .setWhen(System.currentTimeMillis() + e.remaining())
                    .setContentText(e.sessionLabel())
                    .addAction(action("Pause", A_PAUSE, 1))
                    .addAction(action("Skip", A_SKIP, 2));
        } else {
            b.setContentText("Paused");
        }
        return b.build();
    }

    private Notification.Action action(String title, String act, int rc) {
        Intent i = new Intent(this, TimerService.class).setAction(act);
        PendingIntent p = PendingIntent.getForegroundService(this, rc, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), title, p).build();
    }
}
