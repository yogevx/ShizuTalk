package app.shizutalk.transcription;

import java.util.Arrays;

final class Hum {
    static final int VOICE_HZ = 1600;
    private static final int JOIN = 30;
    private static final int EDGE = 8;
    private static final double SHARE = 6e-5;
    private static final int LEAST = 300;
    private static final int LEAST_PART = 5;
    private static final double PEAK_PERCENTILE = 0.95;

    private Hum() {
    }

    static boolean[] muted(boolean[] leaked, float[] energy, float[] high, int frames) {
        boolean[] voiced = MissedSpeech.voice(energy, frames, leaked);
        boolean[] out = leaked == null ? new boolean[frames] : Arrays.copyOf(leaked, Math.max(leaked.length, frames));
        int all = 0, hums = 0, f = 0;
        while (f < frames) {
            if (!voiced[f]) {
                f++;
                continue;
            }
            int from = f, last = f;
            while (f < frames && f - last <= JOIN) {
                if (voiced[f]) last = f;
                f++;
            }
            all += last + 1 - from;
            if (peak(high, from, last + 1) >= peak(energy, from, last + 1) * SHARE) continue;
            hums += last + 1 - from;
            Arrays.fill(out, Math.max(0, from - EDGE), Math.min(frames, last + 1 + EDGE), true);
        }
        return hums >= LEAST && hums * LEAST_PART >= all ? out : leaked;
    }

    private static double peak(float[] energy, int from, int to) {
        float[] run = Arrays.copyOfRange(energy, from, to);
        Arrays.sort(run);
        return run[(int) ((run.length - 1) * PEAK_PERCENTILE)];
    }
}
