package app.shizutalk.transcription;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class MissedSpeech {
    static final class Span {
        final int from;
        final int to;

        Span(int from, int to) {
            this.from = from;
            this.to = to;
        }
    }

    static final int RATE = SpeechEngine.RATE;
    static final int MOST_SPANS = 400;
    static final int MOST_FRAMES = 18_000;
    static final int MOST_RETRIES = 40;
    static final int RETRY_FRAMES = 150;
    static final int CONTEXT = RATE * 2;
    static final int MOST_ALONE = 120;
    static final int LATIN_CALL = 20;
    private static final float PEAK = 0.7f;
    private static final float MOST_GAIN = 100f;
    private static final double FLOOR_PERCENTILE = 0.1;
    private static final double LOUD_PERCENTILE = 0.95;
    private static final double ABOVE_FLOOR_DB = 12;
    private static final double BELOW_LOUD_DB = 26;
    private static final double SILENCE = 1e-9;
    private static final int SHORTEST = 16;
    private static final int LONGEST = 600;
    private static final int JOIN = 30;
    private static final int EDGE = 8;
    private static final int AROUND = 25;
    private static final double SAME_WORD = 0.5;
    private static final double FIRST_HEARD = 0.1;
    private static final int LEAD = RATE * 2 / 5;
    private static final int GAP = RATE / 10;
    private static final int TAIL = RATE / 10;
    private static final int LONG_TAIL = RATE * 4 / 5;
    private static final int LATIN_SENTENCE = 4;
    private static final int LATIN_LONG_WORD = 4;
    private static final int LATIN_KINDS = 5;
    private static final int LATIN_WORDS = 100;

    private MissedSpeech() {
    }

    static List<Span> find(float[] energy, int frames, boolean[] leaked, List<TimedWords.Word> words) {
        List<Span> out = new ArrayList<>();
        double threshold = threshold(energy, frames, leaked);
        if (threshold <= 0) return out;
        boolean[] said = new boolean[frames];
        for (TimedWords.Word w : words) {
            int from = Math.max(0, (int) (w.start * 100) - AROUND);
            int to = Math.min(frames, (int) Math.ceil(w.end * 100) + AROUND);
            if (from < to) Arrays.fill(said, from, to, true);
        }
        int f = 0, total = 0;
        while (f < frames && out.size() < MOST_SPANS && total < MOST_FRAMES) {
            if (!voiced(energy, leaked, f, threshold)) {
                f++;
                continue;
            }
            int start = f, last = f, loud = 0, covered = 0;
            while (f < frames && f - last <= JOIN) {
                if (voiced(energy, leaked, f, threshold)) {
                    last = f;
                    loud++;
                    if (said[f]) covered++;
                }
                f++;
            }
            if (loud >= SHORTEST && last - start < LONGEST && covered * 3 < loud) {
                Span span = new Span(Math.max(0, start - EDGE), Math.min(frames, last + 1 + EDGE));
                total += span.to - span.from;
                out.add(span);
            }
        }
        return out;
    }

    private static boolean voiced(float[] energy, boolean[] leaked, int f, double threshold) {
        return energy[f] >= threshold && (leaked == null || f >= leaked.length || !leaked[f]);
    }

    static boolean[] voice(float[] energy, int frames, boolean[] leaked) {
        boolean[] out = new boolean[frames];
        double threshold = threshold(energy, frames, leaked);
        if (threshold <= 0) return out;
        for (int f = 0; f < frames; f++) out[f] = voiced(energy, leaked, f, threshold);
        return out;
    }

    static boolean talking(boolean[] voice, Span span) {
        if (voice == null) return false;
        int voiced = 0;
        for (int f = span.from; f < span.to && f < voice.length; f++) if (voice[f]) voiced++;
        return voiced * 10 > span.to - span.from;
    }

    private static double threshold(float[] energy, int frames, boolean[] leaked) {
        double[] heard = new double[frames];
        int n = 0;
        for (int f = 0; f < frames; f++) {
            if (energy[f] > SILENCE && (leaked == null || f >= leaked.length || !leaked[f])) heard[n++] = energy[f];
        }
        if (n == 0) return 0;
        Arrays.sort(heard, 0, n);
        double floor = heard[(int) ((n - 1) * FLOOR_PERCENTILE)];
        double loud = heard[(int) ((n - 1) * LOUD_PERCENTILE)];
        return Math.max(floor * Math.pow(10, ABOVE_FLOOR_DB / 10), loud * Math.pow(10, -BELOW_LOUD_DB / 10));
    }

    static float[] level(float[] clip) {
        float peak = 0;
        for (float v : clip) peak = Math.max(peak, Math.abs(v));
        float gain = peak > 0 ? Math.min(PEAK / peak, MOST_GAIN) : 1f;
        for (int i = 0; i < clip.length; i++) clip[i] *= gain;
        return clip;
    }

    static float[] twice(float[] clip) {
        return twice(new float[LEAD], clip);
    }

    static float[] twice(float[] before, float[] clip) {
        float[] out = new float[before.length + clip.length + GAP + clip.length + TAIL];
        System.arraycopy(before, 0, out, 0, before.length);
        System.arraycopy(clip, 0, out, before.length, clip.length);
        System.arraycopy(clip, 0, out, before.length + clip.length + GAP, clip.length);
        return out;
    }

    static float[] once(float[] clip, boolean longer) {
        return once(new float[LEAD], clip, longer);
    }

    static float[] once(float[] before, float[] clip, boolean longer) {
        float[] out = new float[before.length + clip.length + (longer ? LONG_TAIL : TAIL)];
        System.arraycopy(before, 0, out, 0, before.length);
        System.arraycopy(clip, 0, out, before.length, clip.length);
        return out;
    }

    static List<TimedWords.Word> placed(List<TimedWords.Word> heard, int length, double at, int before) {
        int lead = before > 0 ? before : LEAD;
        List<TimedWords.Word> out = new ArrayList<>();
        for (TimedWords.Word w : after(heard, lead)) out.add(moved(w, length, at, lead));
        return out;
    }

    static boolean alike(List<TimedWords.Word> a, List<TimedWords.Word> b) {
        String x = plain(a), y = plain(b);
        if (x.isEmpty() || y.isEmpty()) return false;
        return x.equals(y) || Math.min(x.length(), y.length()) >= 3 && oneApart(x, y);
    }

    private static boolean oneApart(String a, String b) {
        if (Math.abs(a.length() - b.length()) > 1) return false;
        int from = 0;
        while (from < a.length() && from < b.length() && a.charAt(from) == b.charAt(from)) from++;
        int x = a.length(), y = b.length();
        while (x > from && y > from && a.charAt(x - 1) == b.charAt(y - 1)) {
            x--;
            y--;
        }
        return x - from <= 1 && y - from <= 1;
    }

    private static List<TimedWords.Word> after(List<TimedWords.Word> heard, int lead) {
        if (lead <= LEAD) return heard;
        List<TimedWords.Word> out = new ArrayList<>();
        for (TimedWords.Word w : heard) if (w.start >= (double) lead / RATE - FIRST_HEARD) out.add(w);
        return out;
    }

    private static TimedWords.Word moved(TimedWords.Word w, int length, double at, int lead) {
        double end = at + (double) length / RATE;
        double start = clamp(at + w.start - (double) lead / RATE, at, end);
        return new TimedWords.Word(w.text, start, clamp(at + w.end - (double) lead / RATE, start, end), w.join);
    }

    static List<TimedWords.Word> agreed(List<TimedWords.Word> heard, int length, double at) {
        return agreed(heard, length, at, LEAD);
    }

    static List<TimedWords.Word> agreed(List<TimedWords.Word> heard, int length, double at, int lead) {
        heard = after(heard, lead);
        String all = plain(heard);
        String said = all.substring(0, all.length() / 2);
        if (said.isEmpty() || !all.equals(said + said)) return new ArrayList<>();
        int half = 1;
        while (half < heard.size() && plain(heard.subList(0, half)).length() < said.length()) half++;
        List<TimedWords.Word> first = heard.subList(0, half);
        if (!plain(first).equals(said)) return new ArrayList<>();
        List<TimedWords.Word> out = new ArrayList<>();
        for (TimedWords.Word w : first) out.add(moved(w, length, at, lead));
        return out;
    }

    private static double clamp(double v, double low, double high) {
        return Math.max(low, Math.min(high, v));
    }

    static String plain(List<TimedWords.Word> words) {
        StringBuilder out = new StringBuilder();
        for (TimedWords.Word w : words) {
            w.text.toLowerCase(Locale.ROOT).codePoints().filter(Character::isLetterOrDigit).forEach(out::appendCodePoint);
        }
        return out.toString();
    }

    private static boolean heard(List<TimedWords.Word> words, TimedWords.Word found) {
        String said = plain(Collections.singletonList(found));
        for (TimedWords.Word w : words) {
            double apart = Math.max(w.start, found.start) - Math.min(w.end, found.end);
            if (apart < -0.05 || apart < SAME_WORD && said.equals(plain(Collections.singletonList(w)))) return true;
        }
        return false;
    }

    static boolean doubtsLatin(boolean languageIsLatin, boolean latinCall, List<TimedWords.Word> words) {
        if (languageIsLatin) return false;
        int latin = 0, other = 0;
        for (TimedWords.Word w : words) {
            latin += letters(w.text, true);
            other += letters(w.text, false);
        }
        return latin <= other || latin < LATIN_CALL || !latinCall && !spokenLatin(words);
    }

    static boolean spokenLatin(List<TimedWords.Word> words) {
        Set<String> kinds = new HashSet<>();
        int said = 0, i = 0;
        while (i < words.size() && said < LATIN_WORDS) {
            int j = i + 1;
            while (j < words.size() && words.get(j).start - words.get(j - 1).end < TimedWords.PAUSE) j++;
            if (j - i >= LATIN_SENTENCE) {
                for (int k = i; k < j; k++) {
                    if (letters(words.get(k).text, true) == 0) continue;
                    said++;
                    if (letters(words.get(k).text, true) >= LATIN_LONG_WORD) kinds.add(plain(words.subList(k, k + 1)));
                }
            }
            i = j;
        }
        return kinds.size() >= LATIN_KINDS && kinds.size() * LATIN_KINDS >= said;
    }

    static List<TimedWords.Word> notLatin(List<TimedWords.Word> found) {
        List<TimedWords.Word> out = new ArrayList<>();
        for (TimedWords.Word w : found) if (letters(w.text, false) > 0 || letters(w.text, true) == 0) out.add(w);
        return out;
    }

    static List<TimedWords.Word> trusted(List<TimedWords.Word> words) {
        List<TimedWords.Word> out = new ArrayList<>();
        double lastOwn = Double.NEGATIVE_INFINITY;
        int i = 0;
        while (i < words.size()) {
            TimedWords.Word w = words.get(i);
            if (letters(w.text, false) > 0 || letters(w.text, true) == 0) {
                if (letters(w.text, false) > 0) lastOwn = w.end;
                out.add(w);
                i++;
                continue;
            }
            int j = i;
            while (j < words.size() && letters(words.get(j).text, false) == 0) j++;
            double nextOwn = j < words.size() ? words.get(j).start : Double.POSITIVE_INFINITY;
            boolean alone = w.start - lastOwn >= TimedWords.PAUSE && nextOwn - words.get(j - 1).end >= TimedWords.PAUSE;
            for (int k = i; k < j; k++) if (!alone || letters(words.get(k).text, true) == 0) out.add(words.get(k));
            i = j;
        }
        return out;
    }

    private static int letters(String text, boolean latin) {
        int n = 0;
        for (int i = 0; i < text.length(); ) {
            int c = text.codePointAt(i);
            if (Character.isLetter(c) && (Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN) == latin) n++;
            i += Character.charCount(c);
        }
        return n;
    }

    static List<TimedWords.Word> join(List<TimedWords.Word> words, List<TimedWords.Word> found) {
        List<TimedWords.Word> out = new ArrayList<>(words);
        for (TimedWords.Word w : found) if (!heard(words, w)) out.add(w);
        out.sort((a, b) -> Double.compare(a.start, b.start));
        return out;
    }
}
