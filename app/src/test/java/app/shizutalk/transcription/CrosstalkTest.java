package app.shizutalk.transcription;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CrosstalkTest {
    private static final float QUIET = 1e-9f;

    private static float[] silence(int frames) {
        float[] e = new float[frames];
        java.util.Arrays.fill(e, QUIET);
        return e;
    }

    private static void speak(float[] e, int from, int to, float level) {
        for (int f = from; f < to; f++) e[f] = level;
    }

    private static float[] floor(int frames) {
        float[] e = new float[frames];
        java.util.Random r = new java.util.Random(frames);
        for (int f = 0; f < frames; f++) e[f] = 1e-6f * (0.5f + r.nextFloat());
        return e;
    }

    private static void glide(float[] e, int from, int to, float start, float end) {
        for (int f = from; f < to; f++) e[f] = (float) (start * Math.pow(end / start, (f - from) / (double) (to - from)));
    }

    private static int count(boolean[] mask, int from, int to) {
        int n = 0;
        for (int f = from; f < to; f++) if (mask[f]) n++;
        return n;
    }

    @Test
    public void marksTheOtherSidesVoiceAsLeaked() {
        float[] me = silence(400), them = silence(400);
        speak(me, 0, 100, 0.1f);
        speak(them, 150, 300, 0.1f);
        speak(me, 155, 305, 0.1f * 0.063f);
        speak(them, 5, 105, 0.1f * 0.063f);
        boolean[] mine = Crosstalk.leaked(me, 400, them, 400);
        boolean[] theirs = Crosstalk.leaked(them, 400, me, 400);
        assertEquals(0, count(mine, 0, 100));
        assertTrue(count(mine, 160, 300) > 130);
        assertEquals(0, count(theirs, 150, 300));
        assertTrue(count(theirs, 10, 100) > 85);
    }

    @Test
    public void keepsBothSidesWhenTheyTalkAtOnce() {
        float[] me = silence(300), them = silence(300);
        speak(me, 0, 200, 0.1f);
        speak(them, 100, 300, 0.1f);
        assertEquals(0, count(Crosstalk.leaked(me, 300, them, 300), 0, 300));
        assertEquals(0, count(Crosstalk.leaked(them, 300, me, 300), 0, 300));
    }

    @Test
    public void comparesEachSideToItsOwnLevel() {
        float[] me = silence(400), them = silence(400);
        speak(me, 0, 150, 0.001f);
        speak(them, 200, 350, 0.1f);
        speak(me, 205, 355, 0.001f * 0.063f);
        boolean[] mine = Crosstalk.leaked(me, 400, them, 400);
        assertEquals(0, count(mine, 0, 150));
        assertTrue(count(mine, 210, 350) > 130);
    }

    @Test
    public void keepsTheEndOfMySentenceWhenTheyStartTalkingOverIt() {
        float[] me = floor(500), them = floor(500);
        speak(me, 0, 200, 0.1f);
        glide(me, 200, 240, 0.1f, 0.0005f);
        glide(them, 205, 225, 0.0005f, 0.1f);
        speak(them, 225, 450, 0.1f);
        assertEquals(0, count(Crosstalk.leaked(me, 500, them, 500), 0, 240));
        assertEquals(0, count(Crosstalk.leaked(them, 500, me, 500), 205, 450));
    }

    @Test
    public void stillMarksARealLeakAroundTalkingAtOnce() {
        float[] me = floor(500), them = floor(500);
        speak(me, 0, 200, 0.1f);
        speak(them, 220, 420, 0.1f);
        for (int f = 225; f < 425; f++) me[f] += 0.1f * 0.01f;
        speak(me, 380, 480, 0.1f);
        boolean[] mine = Crosstalk.leaked(me, 500, them, 500);
        assertEquals(0, count(mine, 0, 200));
        assertTrue(count(mine, 230, 375) > 130);
        assertEquals(0, count(mine, 380, 480));
    }

    @Test
    public void marksALeakThatGetsThroughAGatedChannel() {
        float[] me = silence(600), them = floor(600);
        speak(me, 0, 150, 0.1f);
        speak(them, 200, 550, 0.1f);
        for (int f = 210; f < 550; f += 40) speak(me, f, f + 15, 0.1f * 0.01f);
        boolean[] mine = Crosstalk.leaked(me, 600, them, 600);
        assertEquals(0, count(mine, 0, 150));
        int burst = 0;
        for (int f = 210; f < 550; f += 40) burst += count(mine, f, f + 15);
        assertTrue(burst > 100);
    }

    @Test
    public void leavesASilentOtherSideAlone() {
        float[] me = silence(200), them = silence(200);
        speak(me, 20, 180, 0.05f);
        assertFalse(count(Crosstalk.leaked(me, 200, them, 200), 0, 200) > 0);
    }

    @Test
    public void ignoresVeryShortBlips() {
        float[] me = silence(300), them = silence(300);
        speak(me, 0, 300, 0.1f);
        speak(them, 100, 103, 10f);
        assertEquals(0, count(Crosstalk.leaked(me, 300, them, 300), 0, 95));
    }

    private static void turns(float[] a, float[] b, float aLevel, float bLevel, float aIntoB, float bIntoA) {
        int[][] said = {{0, 200}, {220, 420}, {440, 640}, {660, 780}};
        for (int i = 0; i < said.length; i++) {
            float[] own = i % 2 == 0 ? a : b;
            float[] other = i % 2 == 0 ? b : a;
            float level = i % 2 == 0 ? aLevel : bLevel;
            float leak = i % 2 == 0 ? aIntoB : bIntoA;
            for (int f = said[i][0]; f < said[i][1]; f++) {
                own[f] += level;
                if (f + 3 < other.length) other[f + 3] += level * leak;
            }
        }
    }

    @Test
    public void keepsBothSidesWhenOneSideIsMuchQuieter() {
        float[] me = floor(800), them = floor(800);
        turns(me, them, 0.1f * 0.01f, 0.1f, 0f, 0f);
        boolean[][] m = Crosstalk.split(me, 800, them, 800);
        assertEquals(0, count(m[0], 0, 200));
        assertEquals(0, count(m[0], 440, 640));
        assertEquals(0, count(m[1], 220, 420));
        assertEquals(0, count(m[1], 660, 780));
    }

    @Test
    public void keepsBothSidesWhenTheOtherSideIsMuchQuieter() {
        float[] me = floor(800), them = floor(800);
        turns(me, them, 0.1f, 0.1f * 0.01f, 0f, 0f);
        boolean[][] m = Crosstalk.split(me, 800, them, 800);
        assertEquals(0, count(m[0], 0, 200));
        assertEquals(0, count(m[0], 440, 640));
        assertEquals(0, count(m[1], 220, 420));
        assertEquals(0, count(m[1], 660, 780));
    }

    @Test
    public void keepsEachSidesOwnVoiceOnALeakyPhone() {
        float[] me = floor(800), them = floor(800);
        turns(me, them, 0.1f, 0.1f, 0.1f, 0.16f);
        boolean[][] m = Crosstalk.split(me, 800, them, 800);
        assertTrue(count(m[0], 0, 200) < 20);
        assertTrue(count(m[0], 440, 640) < 20);
        assertTrue(count(m[1], 220, 420) < 20);
        assertTrue(count(m[1], 660, 780) < 12);
    }

    @Test
    public void keepsEachSidesOwnVoiceOnALeakyPhoneWithAQuietSide() {
        float[] me = floor(800), them = floor(800);
        turns(me, them, 0.006f, 0.1f, 0.016f, 0.1f);
        boolean[][] m = Crosstalk.split(me, 800, them, 800);
        assertTrue(count(m[0], 0, 200) < 20);
        assertTrue(count(m[0], 440, 640) < 20);
        assertTrue(count(m[1], 220, 420) < 20);
        assertTrue(count(m[1], 660, 780) < 12);
    }

    private static void syllables(float[] e, int from, int to, float level, long seed) {
        java.util.Random r = new java.util.Random(seed);
        int f = from;
        while (f < to) {
            int on = 8 + r.nextInt(25);
            float l = level * (0.3f + 0.7f * r.nextFloat());
            for (int k = f; k < Math.min(to, f + on); k++) e[k] += l;
            f += on + 2 + r.nextInt(6);
        }
    }

    private static void reply(float[] e, int from, int to, float level) {
        glide(e, from, from + 8, level * 0.01f, level);
        speak(e, from + 8, to - 8, level);
        glide(e, to - 8, to, level, level * 0.01f);
    }

    @Test
    public void keepsAShortReplySaidOverTheOtherSideOnALeakyPhone() {
        float[] me = floor(800), them = floor(800);
        syllables(them, 100, 700, 0.1f, 3);
        for (int f = 103; f < 703; f++) me[f] += them[f - 3] * 0.004f;
        speak(me, 0, 80, 0.1f);
        reply(me, 400, 440, 0.1f);
        boolean[][] m = Crosstalk.split(me, 800, them, 800);
        assertEquals(0, count(m[0], 400, 440));
        assertTrue(count(m[0], 120, 380) > 200);
        assertEquals(0, count(m[1], 100, 700));
    }

    @Test
    public void keepsAQuietReplySaidOverTheOtherSideWhenMyLineIsSilentBetweenWords() {
        float[] me = silence(1600), them = floor(1600);
        syllables(me, 0, 300, 0.1f, 9);
        syllables(them, 350, 1550, 0.1f, 10);
        for (int t = 0; t < 4; t++) reply(me, 450 + t * 280, 500 + t * 280, 0.03f);
        boolean[][] m = Crosstalk.split(me, 1600, them, 1600);
        for (int t = 0; t < 4; t++) assertEquals(0, count(m[0], 450 + t * 280, 500 + t * 280));
        assertEquals(0, count(m[1], 350, 1550));
    }

    @Test
    public void linesThatOftenFollowAShortReplyAreNotItsEcho() {
        int n = 7200;
        float[] me = floor(n), them = floor(n);
        for (int t = 0; t < 12; t++) {
            syllables(them, 100 + t * 600, 140 + t * 600, 0.005f, 50 + t);
            syllables(me, 160 + t * 600, 560 + t * 600, 0.1f, 70 + t);
        }
        boolean[] mine = Crosstalk.split(me, n, them, n)[0];
        boolean[] swapped = Crosstalk.split(them, n, me, n)[1];
        for (int f = 0; f < n; f++) if (me[f] > 0.01f) assertTrue(!mine[f] && !swapped[f]);
    }

    @Test
    public void aSideThatRarelySpeaksDoesNotGetTheOthersLines() {
        int n = 19800;
        float[] me = floor(n), them = floor(n);
        for (int t = 0; t < 6; t++) syllables(them, 200 + t * 3300, 900 + t * 3300, 0.1f, 20 + t);
        for (int t = 0; t < 6; t++) syllables(me, 1400 + t * 3300, 1440 + t * 3300, 0.05f, 40 + t);
        for (int f = n - 1; f >= 12; f--) me[f] += them[f - 12] * 0.004f;
        boolean[] mine = Crosstalk.split(me, n, them, n)[0];
        boolean[] swapped = Crosstalk.split(them, n, me, n)[1];
        int leaked = 0;
        for (int t = 0; t < 6; t++) {
            assertEquals(0, count(mine, 1400 + t * 3300, 1440 + t * 3300));
            assertEquals(0, count(swapped, 1400 + t * 3300, 1440 + t * 3300));
            for (int f = 212 + t * 3300; f < 912 + t * 3300; f++) if (me[f] > 2e-5f) leaked++;
        }
        assertTrue(count(mine, 0, n) > leaked * 0.9);
        assertTrue(count(swapped, 0, n) > leaked * 0.9);
    }
}
