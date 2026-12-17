package com.pomodoro.tomato;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

import java.util.Random;

/** All sounds are generated in code: a clock tick, a soft chime and two bells. */
final class Sounds {
    static final int SR = 44100;
    private static float[][] bank;

    private Sounds() {}

    static synchronized float[][] bank() {
        if (bank == null) {
            float[][] b = new float[5][];
            b[Engine.S_TICK_HI] = tick(true);
            b[Engine.S_TICK_LO] = tick(false);
            b[Engine.S_CHIME] = norm(mix(bell(1047, 1.4, 0.22, 0), bell(1319, 1.6, 0.18, 0.2)), 0.7f);
            float[][] f = new float[6][];
            for (int k = 0; k < 3; k++) {
                f[k * 2] = bell(784, 1.6, 0.42, k * 0.9);
                f[k * 2 + 1] = bell(988, 1.6, 0.3, k * 0.9 + 0.15);
            }
            b[Engine.S_END_FOCUS] = norm(mix(f), 0.9f);
            int[] notes = {523, 659, 784, 1047};
            float[][] a = new float[notes.length][];
            for (int i = 0; i < notes.length; i++) a[i] = bell(notes[i], 1.8, 0.32, i * 0.17);
            b[Engine.S_END_BREAK] = norm(mix(a), 0.9f);
            bank = b;
        }
        return bank;
    }

    static float gain(int vol) {
        return (float) Math.pow(vol / 100.0, 1.5);
    }

    /** A short wooden click: band-passed noise plus a quick sine ping. */
    private static float[] tick(boolean hi) {
        int n = (int) (SR * 0.06);
        float[] o = new float[n];
        Random r = new Random(hi ? 7 : 11);
        double f0 = hi ? 3400 : 2500, q = 4;
        double w0 = 2 * Math.PI * f0 / SR, al = Math.sin(w0) / (2 * q);
        double a0 = 1 + al, a1 = -2 * Math.cos(w0), a2 = 1 - al;
        double x1 = 0, x2 = 0, y1 = 0, y2 = 0;
        double fc = hi ? 1250 : 950;
        for (int i = 0; i < n; i++) {
            double x = (r.nextDouble() * 2 - 1) * Math.exp(-i / (SR * 0.004));
            double y = (al * x - al * x2 - a1 * y1 - a2 * y2) / a0;
            x2 = x1; x1 = x; y2 = y1; y1 = y;
            double c = 0.3 * Math.sin(2 * Math.PI * fc * i / SR) * Math.exp(-i / (SR * 0.008));
            o[i] = (float) (y * 1.5 + c);
        }
        return norm(o, 0.75f);
    }

    private static float[] bell(double f, double dur, double amp, double delay) {
        int st = (int) (delay * SR);
        int n = st + (int) ((dur + 0.1) * SR);
        float[] o = new float[n];
        double[][] parts = {{1, 1}, {2.76, 0.45}, {5.4, 0.2}, {8.9, 0.08}};
        for (double[] p : parts) {
            double d = dur / Math.sqrt(p[0]);
            double k = Math.log(1e4) / d;
            double w = 2 * Math.PI * f * p[0] / SR;
            int len = Math.min(n - st, (int) (d * SR));
            for (int i = 0; i < len; i++) {
                double t = (double) i / SR;
                double env = t < 0.006 ? t / 0.006 : Math.exp(-(t - 0.006) * k);
                o[st + i] += (float) (amp * p[1] * env * Math.sin(w * i));
            }
        }
        return o;
    }

    private static float[] mix(float[]... a) {
        int n = 0;
        for (float[] x : a) n = Math.max(n, x.length);
        float[] o = new float[n];
        for (float[] x : a) for (int i = 0; i < x.length; i++) o[i] += x[i];
        return o;
    }

    private static float[] norm(float[] o, float peak) {
        float m = 0;
        for (float v : o) m = Math.max(m, Math.abs(v));
        if (m > 0) {
            float s = peak / m;
            for (int i = 0; i < o.length; i++) o[i] *= s;
        }
        return o;
    }

    /** Plays on the alarm stream, like the phone's own clock timer. */
    static AudioTrack track(int transferMode, int bytes) {
        return new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SR)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build())
                .setTransferMode(transferMode)
                .setBufferSizeInBytes(bytes)
                .build();
    }

    /** Plays a sound once for the test buttons. A tick test plays four ticks. */
    static void preview(final int id, final int vol) {
        new Thread(() -> {
            float[] seq = bank()[id];
            if (id == Engine.S_TICK_HI || id == Engine.S_TICK_LO) {
                float[] hi = bank()[Engine.S_TICK_HI], lo = bank()[Engine.S_TICK_LO];
                seq = new float[SR * 3 + hi.length];
                for (int k = 0; k < 4; k++) {
                    float[] t = k % 2 == 0 ? hi : lo;
                    System.arraycopy(t, 0, seq, k * SR, t.length);
                }
            }
            float g = gain(vol);
            short[] s = new short[seq.length];
            for (int i = 0; i < seq.length; i++) s[i] = (short) (Math.max(-1f, Math.min(1f, seq[i] * g)) * 32767);
            AudioTrack t = null;
            try {
                t = track(AudioTrack.MODE_STATIC, s.length * 2);
                t.write(s, 0, s.length);
                t.play();
                Thread.sleep(s.length * 1000L / SR + 300);
            } catch (Exception ignored) {
            } finally {
                if (t != null) t.release();
            }
        }, "pomodoro-preview").start();
    }
}
