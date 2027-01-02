package app.shizutalk.transcription;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;

import org.junit.Test;

public class HumTest {
    private static final int FRAME = MissedSpeech.RATE / 100;

    private static float[][] sound(int frames, int from, int to, double... hz) {
        HighBand band = new HighBand(Hum.VOICE_HZ);
        float[] energy = new float[frames], high = new float[frames];
        for (int f = 0; f < frames; f++) {
            double all = 0, above = 0;
            for (int i = 0; i < FRAME; i++) {
                double v = 1e-4 * Math.sin(i * 12.9898 + f);
                if (f >= from && f < to) for (double h : hz) v += 0.1 * Math.sin(2 * Math.PI * h * (f * FRAME + i) / MissedSpeech.RATE);
                double y = band.push((float) v);
                all += v * v;
                above += y * y;
            }
            energy[f] = (float) (all / FRAME);
            high[f] = (float) (above / FRAME);
        }
        return new float[][]{energy, high};
    }

    @Test
    public void aLowToneIsNotSpeech() {
        float[][] s = sound(900, 100, 600, 140, 280);
        boolean[] muted = Hum.muted(null, s[0], s[1], 900);
        for (int f = 100; f < 600; f++) assertTrue(muted[f]);
        assertFalse(muted[50]);
        assertFalse(muted[700]);
    }

    @Test
    public void aVoiceIsKept() {
        float[][] s = sound(900, 100, 600, 140, 800, 2200);
        assertNull(Hum.muted(null, s[0], s[1], 900));
    }

    @Test
    public void oneDullWordIsKept() {
        float[][] s = sound(900, 100, 200, 140, 280);
        assertNull(Hum.muted(null, s[0], s[1], 900));
    }

    @Test
    public void dullWordsOfATalkerAreKept() {
        float[][] voice = sound(4000, 500, 3900, 140, 800, 2200);
        float[][] dull = sound(4000, 50, 400, 140, 280);
        System.arraycopy(dull[0], 0, voice[0], 0, 450);
        System.arraycopy(dull[1], 0, voice[1], 0, 450);
        assertNull(Hum.muted(null, voice[0], voice[1], 4000));
    }

    @Test
    public void whatLeakedStaysMuted() {
        float[][] voice = sound(900, 100, 600, 140, 800, 2200);
        boolean[] leaked = new boolean[900];
        Arrays.fill(leaked, 10, 40, true);
        assertSame(leaked, Hum.muted(leaked, voice[0], voice[1], 900));
        float[][] tone = sound(900, 100, 600, 140);
        boolean[] muted = Hum.muted(leaked, tone[0], tone[1], 900);
        assertTrue(muted[20] && muted[350]);
        boolean[] before = new boolean[900];
        Arrays.fill(before, 10, 40, true);
        assertArrayEquals(before, leaked);
    }
}
