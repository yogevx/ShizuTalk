package app.shizutalk.transcription;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.Test;

public class SideCopyTest {
    private static final int FRAMES = 6000;
    private static final Crosstalk.Echo ECHO = new Crosstalk.Echo(15, 0.6, true);

    private static List<TimedWords.Word> line(double at, String... words) {
        List<TimedWords.Word> out = new ArrayList<>();
        for (int i = 0; i < words.length; i++) out.add(new TimedWords.Word(words[i], at + i * 0.4, at + i * 0.4 + 0.3, false));
        return out;
    }

    private static float[] level(double db) {
        float[] out = new float[FRAMES];
        Arrays.fill(out, (float) (0.01 * Math.pow(10, db / 10)));
        return out;
    }

    private static List<TimedWords.Word> without(List<TimedWords.Word> own, double db, List<TimedWords.Word> other, Crosstalk.Echo echo) {
        return SideCopy.without(own, level(db), FRAMES, other, level(0), FRAMES, echo);
    }

    private static String text(List<TimedWords.Word> words) {
        StringBuilder out = new StringBuilder();
        for (TimedWords.Word w : words) out.append(out.length() > 0 ? " " : "").append(w.text);
        return out.toString();
    }

    private static float[] talk(int from, int to, double level, long seed) {
        Random random = new Random(seed);
        float[] out = new float[FRAMES];
        for (int f = 0; f < FRAMES; f++) out[f] = 1e-6f;
        int f = from;
        while (f < to) {
            int on = 8 + random.nextInt(20);
            float loud = (float) (level * (0.2 + 0.8 * random.nextDouble()));
            for (int k = f; k < Math.min(to, f + on); k++) out[k] += loud;
            f += on + 3 + random.nextInt(10);
        }
        return out;
    }

    @Test
    public void aFaintCopyOfTheOtherSidesLineIsLeftOut() {
        List<TimedWords.Word> theirs = line(5, "We", "meet", "at", "the", "station", "tomorrow");
        List<TimedWords.Word> mine = new ArrayList<>(line(1, "Fine,", "good"));
        mine.addAll(line(5.55, "meet", "at", "the", "station,"));
        mine.addAll(line(12, "See", "you"));
        assertEquals("Fine, good See you", text(without(mine, -20, theirs, ECHO)));
        assertEquals("Fine, good See you", text(without(mine, -6, theirs, ECHO)));
        assertEquals(mine.size(), without(mine, -1, theirs, ECHO).size());
    }

    @Test
    public void theSameWordsSaidTogetherByAQuieterVoiceAreKept() {
        List<TimedWords.Word> theirs = line(5, "okay", "thanks", "bye");
        for (double db : new double[]{-3, -5, -8, -14}) {
            for (double apart : new double[]{-0.4, -0.2, 0, 0.1, 0.3, 0.5}) {
                assertEquals(3, without(line(5 + apart, "okay", "thanks", "bye"), db, theirs, null).size());
                assertEquals(3, without(line(5 + apart, "okay", "thanks", "bye"), db, theirs, new Crosstalk.Echo(15, 0.3, true)).size());
            }
        }
    }

    @Test
    public void inACallWithAnEchoWordsOffItsTimingAreKept() {
        List<TimedWords.Word> theirs = line(5, "okay", "thanks", "bye");
        assertEquals(3, without(line(5, "okay", "thanks", "bye"), -6, theirs, ECHO).size());
        assertEquals(3, without(line(5.4, "okay", "thanks", "bye"), -6, theirs, ECHO).size());
        List<TimedWords.Word> uneven = Arrays.asList(new TimedWords.Word("okay", 5, 5.3, false), new TimedWords.Word("thanks", 5.55, 5.9, false),
                new TimedWords.Word("bye", 6.1, 6.4, false));
        assertEquals(3, without(uneven, -6, theirs, ECHO).size());
    }

    @Test
    public void oneWordSaidOverAndOverIsKept() {
        assertEquals(3, without(line(5.2, "yes", "yes", "yes"), -6, line(5, "yes", "yes", "yes"), ECHO).size());
    }

    @Test
    public void aShortReplyInTheSameWordsIsKept() {
        assertEquals(2, without(line(5.2, "see", "you"), -20, line(5, "see", "you"), ECHO).size());
    }

    @Test
    public void wordsAcrossAPauseAreNotOneCopy() {
        List<TimedWords.Word> theirs = new ArrayList<>(line(5, "fine", "then"));
        theirs.addAll(line(8, "see", "you"));
        List<TimedWords.Word> mine = new ArrayList<>(line(5.2, "fine", "then"));
        mine.addAll(line(8.2, "see", "you"));
        assertEquals(4, without(mine, -6, theirs, ECHO).size());
    }

    @Test
    public void twoVoicesTogetherAreNoEchoAndAFaintCopyIsOne() {
        float[] theirs = new float[FRAMES], quiet = new float[FRAMES], copy = new float[FRAMES];
        for (int t = 0; t < 8; t++) {
            float[] a = talk(200 + t * 700, 440 + t * 700, 0.02, t), b = talk(200 + t * 700 + (t % 3 - 1) * 20, 440 + t * 700, 0.005, 50 + t);
            for (int f = 0; f < FRAMES; f++) {
                theirs[f] += a[f];
                quiet[f] += b[f];
            }
        }
        for (int f = 15; f < FRAMES; f++) copy[f] = theirs[f - 15] * 0.005f + 1e-6f;
        Crosstalk.Echo together = Crosstalk.echo(quiet, FRAMES, theirs, FRAMES);
        assertTrue(together == null || together.correlation < SideCopy.SURE_ECHO);
        Crosstalk.Echo leak = Crosstalk.echo(copy, FRAMES, theirs, FRAMES);
        assertNotNull(leak);
        assertTrue(leak.intoMine && leak.correlation >= SideCopy.SURE_ECHO);
        List<TimedWords.Word> said = line(2.1, "see", "you", "tomorrow", "then"), heard = line(2.1 + leak.lag / 100.0, "see", "you", "tomorrow", "then");
        assertFalse(said.isEmpty());
        assertEquals(4, SideCopy.without(heard, quiet, FRAMES, said, theirs, FRAMES, together).size());
        assertEquals(0, SideCopy.without(heard, copy, FRAMES, said, theirs, FRAMES, leak).size());
    }
}
