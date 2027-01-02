package app.shizutalk.transcription;

final class HighBand {
    private static final int STAGES = 4;
    private static final double Q = Math.sqrt(0.5);

    private final double b0;
    private final double a1;
    private final double a2;
    private final double[] state = new double[4 * STAGES];
    private double total;
    private double high;

    HighBand(int hz) {
        double w = 2 * Math.PI * hz / AudioStream.RATE;
        double alpha = Math.sin(w) / (2 * Q);
        b0 = (1 + Math.cos(w)) / 2 / (1 + alpha);
        a1 = -2 * Math.cos(w) / (1 + alpha);
        a2 = (1 - alpha) / (1 + alpha);
    }

    double push(float v) {
        double h = v;
        for (int k = 0; k < state.length; k += 4) {
            double y = b0 * (h - 2 * state[k] + state[k + 1]) - a1 * state[k + 2] - a2 * state[k + 3];
            state[k + 1] = state[k];
            state[k] = h;
            state[k + 3] = state[k + 2];
            state[k + 2] = y;
            h = y;
        }
        total += (double) v * v;
        high += h * h;
        return h;
    }

    double db() {
        return 10 * Math.log10(Math.max(high, 1e-12) / Math.max(total, 1e-12));
    }
}
