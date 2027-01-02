package app.shizutalk.transcription;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class SideCopy {
    static final int WORDS = 3;
    static final double SURE_ECHO = 0.45;
    private static final double APART = 0.6;
    private static final double FAINTER = 0.5;
    private static final double EARLIER = 0.06;
    private static final double LATER = 0.14;
    private static final double SPREAD = 0.25;

    private SideCopy() {
    }

    static List<TimedWords.Word> without(List<TimedWords.Word> own, float[] ownEnergy, int ownFrames, List<TimedWords.Word> other,
                                         float[] otherEnergy, int otherFrames, Crosstalk.Echo intoOwn) {
        if (intoOwn == null || intoOwn.correlation < SURE_ECHO) return own;
        List<TimedWords.Word> out = new ArrayList<>();
        int i = 0;
        while (i < own.size()) {
            List<TimedWords.Word> heard = new ArrayList<>(), said = new ArrayList<>();
            int at = 0;
            for (int j = i; j < own.size(); j++) {
                TimedWords.Word w = own.get(j);
                if (j > i && w.start - own.get(j - 1).end >= TimedWords.PAUSE) break;
                int same = same(w, other, at);
                if (same < 0) break;
                heard.add(w);
                said.add(other.get(same));
                at = same + 1;
            }
            if (kinds(heard) >= WORDS && follows(heard, said, intoOwn.lag / 100.0)
                    && power(heard, ownEnergy, ownFrames) < FAINTER * power(said, otherEnergy, otherFrames)) {
                i += heard.size();
                continue;
            }
            out.add(own.get(i));
            i++;
        }
        return out;
    }

    private static int same(TimedWords.Word word, List<TimedWords.Word> other, int from) {
        for (int k = from; k < other.size(); k++) {
            TimedWords.Word w = other.get(k);
            if (w.start > word.start + APART) return -1;
            if (w.start >= word.start - APART && MissedSpeech.alike(List.of(word), List.of(w))) return k;
        }
        return -1;
    }

    private static int kinds(List<TimedWords.Word> words) {
        Set<String> out = new HashSet<>();
        for (TimedWords.Word w : words) out.add(MissedSpeech.plain(List.of(w)));
        return out.size();
    }

    private static boolean follows(List<TimedWords.Word> heard, List<TimedWords.Word> said, double lag) {
        double sum = 0, least = Double.MAX_VALUE, most = -Double.MAX_VALUE;
        for (int k = 0; k < heard.size(); k++) {
            double apart = heard.get(k).start - said.get(k).start;
            sum += apart;
            least = Math.min(least, apart);
            most = Math.max(most, apart);
        }
        double late = sum / heard.size() - lag;
        return late >= -EARLIER && late <= LATER && most - least <= SPREAD;
    }

    private static double power(List<TimedWords.Word> words, float[] energy, int frames) {
        double sum = 0;
        int n = 0;
        for (TimedWords.Word w : words) {
            for (int f = Math.max(0, (int) (w.start * 100)); f < frames && f < w.end * 100; f++) {
                sum += energy[f];
                n++;
            }
        }
        return n > 0 ? sum / n : 0;
    }
}
