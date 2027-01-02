package app.shizutalk.transcription;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HighBandTest {
    private static double db(double... hz) {
        HighBand b = new HighBand(4500);
        for (int i = 0; i < 16000; i++) {
            double v = 0;
            for (double f : hz) v += Math.sin(2 * Math.PI * f * i / 16000.0);
            b.push((float) (0.3 * v / hz.length));
        }
        return b.db();
    }

    @Test
    public void narrowbandSpeechHasAlmostNothingAbove4500Hz() {
        assertTrue(db(300, 1000, 2500) < -40);
    }

    @Test
    public void widebandSpeechShowsUp() {
        assertTrue(db(1000, 6000) > -10);
        assertTrue(db(7000) > -4);
    }
}
