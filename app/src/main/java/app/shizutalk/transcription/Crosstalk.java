package app.shizutalk.transcription;

import java.util.Arrays;

final class Crosstalk {
    static final double MARGIN_DB = 4;
    static final int LAG_FRAMES = 25;
    static final int LEAD_FRAMES = 3;
    static final int SMOOTH_FRAMES = 3;
    static final int MIN_RUN_FRAMES = 5;
    static final int CLOSE_GAP_FRAMES = 3;
    static final double LEVEL_PERCENTILE = 0.95;
    static final int LOUDEST_FRAMES = 50;
    static final double USUAL_OF_LOUDEST = 0.25;
    static final double LEAK_MARGIN_DB = 10;
    static final double ACTIVE_LEVEL = 0.1;
    static final double COUPLING_PERCENTILE = 0.5;
    static final int MIN_COUPLING_FRAMES = 50;
    static final double QUIET_COUPLING_PERCENTILE = 0.1;
    static final double OWN_VOICE = 0.05;
    static final int OWN_RUN_FRAMES = 8;
    static final int KEEP_FRAMES = 10;
    static final int HOLE_FRAMES = 20;

    static final int MAX_ECHO_LAG = 100;
    static final int MIN_ENVELOPE_FRAMES = 100;
    static final int SOURCE_REACH = 50;
    static final double MIN_CORRELATION = 0.15;
    static final double MIN_PEAK = 0.12;
    static final int EARLIEST_ECHO = -12;
    static final double MOST_ECHO_GAIN = 2;
    static final double CLEAR_ECHO = 0.3;
    static final double FAINT_COPY = 0.25;
    static final int MIN_COPY_FRAMES = 50;
    static final double LOUD_SOURCE = 0.05;
    static final int MIN_RETURN_LAG = 15;
    static final int TAIL_FRAMES = 20;
    static final double TAIL_DECAY = 0.7;
    static final int JITTER_FRAMES = 2;
    static final double ECHO_MARGIN_DB = 9;
    static final double CLEAN_MARGIN_DB = 20;
    static final double GAIN_PERCENTILE = 0.6;
    private static final double FLOOR = 1e-7;

    private Crosstalk() {
    }

    static final class Echo {
        final int lag;
        final double correlation;
        final boolean intoMine;

        Echo(int lag, double correlation, boolean intoMine) {
            this.lag = lag;
            this.correlation = correlation;
            this.intoMine = intoMine;
        }
    }

    static boolean[][] split(float[] mine, int mineFrames, float[] theirs, int theirsFrames) {
        boolean[] mineEcho = new boolean[mineFrames];
        boolean[] theirsEcho = new boolean[theirsFrames];
        float[] mineClean = Arrays.copyOf(mine, mineFrames);
        float[] theirsClean = Arrays.copyOf(theirs, theirsFrames);
        Echo echo = echo(mine, mineFrames, theirs, theirsFrames);
        if (echo != null && echo.intoMine) {
            double[] e = echoLevel(mine, mineFrames, theirs, theirsFrames, echo.lag);
            if (e != null) {
                mineEcho = below(mine, mineFrames, e, ECHO_MARGIN_DB);
                silence(mineClean, below(mine, mineFrames, e, CLEAN_MARGIN_DB));
            }
        } else if (echo != null) {
            double[] e = echoLevel(theirs, theirsFrames, mine, mineFrames, echo.lag);
            if (e != null) {
                theirsEcho = below(theirs, theirsFrames, e, ECHO_MARGIN_DB);
                silence(theirsClean, below(theirs, theirsFrames, e, CLEAN_MARGIN_DB));
            }
        }
        boolean[] mineOut = or(mineEcho, leaked(mine, mineFrames, theirsClean, theirsFrames));
        boolean[] theirsOut = or(theirsEcho, leaked(theirs, theirsFrames, mineClean, mineFrames));
        closeGaps(mineOut);
        dropShortRuns(mineOut);
        closeGaps(theirsOut);
        dropShortRuns(theirsOut);
        keepOwnWords(mineOut, mine, mineFrames);
        keepOwnWords(theirsOut, theirs, theirsFrames);
        return new boolean[][]{mineOut, theirsOut};
    }

    private static boolean[] below(float[] own, int frames, double[] echo, double marginDb) {
        double margin = Math.pow(10, marginDb / 10);
        boolean[] out = new boolean[frames];
        for (int f = 0; f < frames; f++) out[f] = own[f] >= FLOOR && own[f] < margin * echo[f];
        return out;
    }

    private static void silence(float[] energy, boolean[] mask) {
        for (int f = 0; f < energy.length && f < mask.length; f++) if (mask[f]) energy[f] = 0;
    }

    static Echo echo(float[] mine, int mineFrames, float[] theirs, int theirsFrames) {
        double[] a = envelope(mine, mineFrames);
        double[] b = envelope(theirs, theirsFrames);
        if (a == null || b == null) return null;
        int n = Math.min(a.length, b.length);
        int lags = 2 * MAX_ECHO_LAG + 1;
        boolean[] theirsTalking = talking(b, n);
        boolean[] mineTalking = talking(a, n);
        double[] intoMine = new double[lags];
        double[] intoTheirs = new double[lags];
        for (int i = 0; i < lags; i++) {
            intoMine[i] = correlation(a, b, theirsTalking, n, i - MAX_ECHO_LAG);
            intoTheirs[i] = correlation(b, a, mineTalking, n, i - MAX_ECHO_LAG);
        }
        int mineBest = best(intoMine, EARLIEST_ECHO + MAX_ECHO_LAG);
        int theirsBest = best(intoTheirs, MIN_RETURN_LAG + MAX_ECHO_LAG);
        Echo inMine = null, inTheirs = null;
        if (found(intoMine, mineBest)) {
            int lag = mineBest - MAX_ECHO_LAG;
            double c = intoMine[mineBest];
            if (lag < 0 && copied(mine, mineFrames, theirs, theirsFrames, -lag) > copied(theirs, theirsFrames, mine, mineFrames, lag)) {
                if (possible(c, theirs, theirsFrames, mine, mineFrames, -lag)) inMine = new Echo(-lag, c, false);
            } else if (possible(c, mine, mineFrames, theirs, theirsFrames, lag)) {
                inMine = new Echo(lag, c, true);
            }
        }
        if (found(intoTheirs, theirsBest)) {
            int lag = theirsBest - MAX_ECHO_LAG;
            double c = intoTheirs[theirsBest];
            if (possible(c, theirs, theirsFrames, mine, mineFrames, lag)) inTheirs = new Echo(lag, c, false);
        }
        return inTheirs == null || inMine != null && inMine.correlation >= inTheirs.correlation ? inMine : inTheirs;
    }

    private static boolean possible(double correlation, float[] own, int ownFrames, float[] source, int sourceFrames, int lag) {
        return correlation >= CLEAR_ECHO || gain(own, ownFrames, source, sourceFrames, lag) <= MOST_ECHO_GAIN;
    }

    private static double copied(float[] source, int sourceFrames, float[] own, int ownFrames, int lag) {
        double loud = level(source, sourceFrames) * LOUD_SOURCE;
        int n = 0;
        double sx = 0, sy = 0, sxx = 0, syy = 0, sxy = 0;
        for (int f = Math.max(0, lag); f < ownFrames && f - lag < sourceFrames; f++) {
            double v = source[f - lag];
            if (v < loud || own[f] >= v * FAINT_COPY) continue;
            double x = Math.log10(v), y = Math.log10(Math.max(own[f], FLOOR));
            n++;
            sx += x;
            sy += y;
            sxx += x * x;
            syy += y * y;
            sxy += x * y;
        }
        if (n < MIN_COPY_FRAMES) return 0;
        double den = Math.sqrt((sxx - sx * sx / n) * (syy - sy * sy / n));
        return den > 0 ? (sxy - sx * sy / n) / den : 0;
    }

    private static int best(double[] curve, int from) {
        int best = from;
        for (int i = from + 1; i < curve.length; i++) if (curve[i] > curve[best]) best = i;
        return best;
    }

    private static boolean found(double[] curve, int at) {
        return curve[at] >= MIN_CORRELATION && curve[at] - median(curve) >= MIN_PEAK;
    }

    private static boolean[] talking(double[] envelope, int n) {
        int[] sum = new int[n + 1];
        for (int f = 0; f < n; f++) sum[f + 1] = sum[f] + (envelope[f] > 0 ? 1 : 0);
        boolean[] out = new boolean[n];
        for (int f = 0; f < n; f++) {
            int lo = Math.max(0, f - SOURCE_REACH);
            int hi = Math.min(n, f + SOURCE_REACH + 1);
            out[f] = sum[hi] - sum[lo] > 0;
        }
        return out;
    }

    static double[] echoLevel(float[] own, int ownFrames, float[] other, int otherFrames, int lag) {
        double[] predicted = predicted(other, otherFrames, ownFrames, lag);
        double gain = gain(own, ownFrames, predicted, level(other, otherFrames) * LOUD_SOURCE);
        if (gain < 0) return null;
        for (int f = 0; f < ownFrames; f++) predicted[f] *= gain;
        return predicted;
    }

    private static double gain(float[] own, int ownFrames, float[] other, int otherFrames, int lag) {
        return gain(own, ownFrames, predicted(other, otherFrames, ownFrames, lag), level(other, otherFrames) * LOUD_SOURCE);
    }

    private static double gain(float[] own, int ownFrames, double[] predicted, double loud) {
        int active = 0;
        for (double v : predicted) if (v > 0) active++;
        if (active < 20) return -1;
        double[] on = new double[active];
        int k = 0;
        for (double v : predicted) if (v > 0) on[k++] = v;
        double half = Math.max(percentile(on, active, 0.5), loud);
        double[] ratios = new double[active];
        int r = 0;
        for (int f = 0; f < ownFrames; f++) {
            if (predicted[f] > 0 && predicted[f] >= half && own[f] >= FLOOR) ratios[r++] = own[f] / predicted[f];
        }
        if (r < 20) return -1;
        return percentile(ratios, r, GAIN_PERCENTILE);
    }

    static double[] predicted(float[] other, int otherFrames, int frames, int lag) {
        double[] out = new double[frames];
        double[] decay = new double[TAIL_FRAMES + 1];
        decay[0] = 1;
        for (int i = 1; i <= TAIL_FRAMES; i++) decay[i] = decay[i - 1] * TAIL_DECAY;
        for (int f = 0; f < frames; f++) {
            int c = f - lag;
            int lo = Math.max(0, c - TAIL_FRAMES);
            int hi = Math.min(otherFrames - 1, c + JITTER_FRAMES);
            double best = 0;
            for (int j = lo; j <= hi; j++) {
                int age = c - j;
                double v = other[j] * (age > 0 ? decay[age] : 1);
                if (v > best) best = v;
            }
            out[f] = best;
        }
        return out;
    }

    static double[] envelope(float[] energy, int frames) {
        int voiced = 0;
        for (int f = 0; f < frames; f++) if (energy[f] >= FLOOR) voiced++;
        if (voiced < 50) return null;
        double[] logs = new double[voiced];
        int k = 0;
        for (int f = 0; f < frames; f++) if (energy[f] >= FLOOR) logs[k++] = Math.log10(energy[f]);
        double floor = percentile(logs, voiced, 0.2);
        double[] out = new double[frames];
        for (int f = 0; f < frames; f++) out[f] = energy[f] >= FLOOR ? Math.max(0, Math.log10(energy[f]) - floor) : 0;
        return out;
    }

    private static double correlation(double[] own, double[] source, boolean[] region, int n, int lag) {
        int from = Math.max(0, lag);
        int to = Math.min(n, n + lag);
        int len = 0;
        double sx = 0, sy = 0;
        for (int f = from; f < to; f++) {
            if (!region[f - lag]) continue;
            sx += source[f - lag];
            sy += own[f];
            len++;
        }
        if (len < MIN_ENVELOPE_FRAMES) return 0;
        double mx = sx / len, my = sy / len;
        double xy = 0, xx = 0, yy = 0;
        for (int f = from; f < to; f++) {
            if (!region[f - lag]) continue;
            double x = source[f - lag] - mx;
            double y = own[f] - my;
            xy += x * y;
            xx += x * x;
            yy += y * y;
        }
        double den = Math.sqrt(xx * yy);
        return den > 0 ? xy / den : 0;
    }

    private static double median(double[] values) {
        return percentile(values.clone(), values.length, 0.5);
    }

    private static double percentile(double[] values, int n, double p) {
        Arrays.sort(values, 0, n);
        return values[Math.min(n - 1, (int) (n * p))];
    }

    private static boolean[] or(boolean[] a, boolean[] b) {
        boolean[] out = a.clone();
        for (int f = 0; f < out.length && f < b.length; f++) out[f] |= b[f];
        return out;
    }

    static boolean[] leaked(float[] own, int ownFrames, float[] other, int otherFrames) {
        boolean[] out = new boolean[ownFrames];
        double ownLevel = level(own, ownFrames);
        double otherLevel = level(other, otherFrames);
        if (ownLevel <= 0 || otherLevel <= 0) return out;
        double[] mine = smooth(own, ownFrames, ownLevel);
        double[] theirs = smooth(other, otherFrames, otherLevel);
        double[] loudest = new double[ownFrames];
        for (int f = 0; f < ownFrames; f++) {
            int from = Math.max(0, f - LAG_FRAMES);
            int to = Math.min(otherFrames - 1, f + LEAD_FRAMES);
            for (int g = from; g <= to; g++) loudest[f] = Math.max(loudest[f], theirs[g]);
        }
        double ratio = Math.pow(10, MARGIN_DB / 10);
        double reach = coupling(own, mine, loudest, ownFrames) * Math.pow(10, LEAK_MARGIN_DB / 10);
        for (int f = 0; f < ownFrames; f++) {
            if (own[f] < FLOOR) continue;
            out[f] = mine[f] * ratio < loudest[f] && mine[f] < reach * loudest[f];
        }
        closeGaps(out);
        dropShortRuns(out);
        return out;
    }

    static double coupling(float[] own, double[] mine, double[] loudest, int frames) {
        double[] ratios = new double[frames];
        int n = 0, active = 0;
        for (int f = 0; f < frames; f++) {
            if (loudest[f] >= ACTIVE_LEVEL) active++;
            if (own[f] >= FLOOR && loudest[f] >= ACTIVE_LEVEL) ratios[n++] = mine[f] / loudest[f];
        }
        if (n < MIN_COUPLING_FRAMES) return Double.MAX_VALUE;
        return percentile(ratios, n, n * 2 < active ? QUIET_COUPLING_PERCENTILE : COUPLING_PERCENTILE);
    }

    static void keepOwnWords(boolean[] mask, float[] energy, int frames) {
        double voice = level(energy, frames) * OWN_VOICE;
        if (voice <= 0) return;
        int n = Math.min(mask.length, frames);
        boolean[] own = new boolean[n];
        int f = 0;
        while (f < n) {
            if (mask[f] || energy[f] < voice) {
                f++;
                continue;
            }
            int end = f;
            while (end < n && !mask[end] && energy[end] >= voice) end++;
            if (end - f >= OWN_RUN_FRAMES) Arrays.fill(own, f, end, true);
            f = end;
        }
        int last = -1;
        for (f = 0; f < n; f++) {
            if (!own[f]) continue;
            if (last >= 0 && f - last - 1 <= HOLE_FRAMES) Arrays.fill(mask, last + 1, f, false);
            last = f;
        }
        boolean[] keep = own.clone();
        for (f = 0; f < n; f++) {
            if (!own[f]) continue;
            if (f > 0 && !own[f - 1]) Arrays.fill(keep, Math.max(0, f - KEEP_FRAMES), f, true);
            if (f + 1 < n && !own[f + 1]) Arrays.fill(keep, f + 1, Math.min(n, f + 1 + KEEP_FRAMES), true);
        }
        for (f = 0; f < n; f++) if (keep[f]) mask[f] = false;
    }

    static double level(float[] energy, int frames) {
        int n = 0;
        float[] voiced = new float[frames];
        for (int f = 0; f < frames; f++) if (energy[f] >= FLOOR) voiced[n++] = energy[f];
        if (n == 0) return 0;
        Arrays.sort(voiced, 0, n);
        double loudest = voiced[Math.max(0, n - 1 - LOUDEST_FRAMES)];
        return Math.max(voiced[Math.min(n - 1, (int) (n * LEVEL_PERCENTILE))], loudest * USUAL_OF_LOUDEST);
    }

    private static double[] smooth(float[] energy, int frames, double level) {
        double[] out = new double[frames];
        double sum = 0;
        for (int f = 0; f < frames; f++) {
            sum += energy[f];
            if (f >= SMOOTH_FRAMES) sum -= energy[f - SMOOTH_FRAMES];
            out[f] = sum / Math.min(f + 1, SMOOTH_FRAMES) / level;
        }
        return out;
    }

    private static void closeGaps(boolean[] mask) {
        int f = 0;
        while (f < mask.length) {
            if (mask[f]) {
                f++;
                continue;
            }
            int end = f;
            while (end < mask.length && !mask[end]) end++;
            if (f > 0 && end < mask.length && end - f <= CLOSE_GAP_FRAMES) Arrays.fill(mask, f, end, true);
            f = end;
        }
    }

    private static void dropShortRuns(boolean[] mask) {
        int f = 0;
        while (f < mask.length) {
            if (!mask[f]) {
                f++;
                continue;
            }
            int end = f;
            while (end < mask.length && mask[end]) end++;
            if (end - f < MIN_RUN_FRAMES) Arrays.fill(mask, f, end, false);
            f = end;
        }
    }
}
