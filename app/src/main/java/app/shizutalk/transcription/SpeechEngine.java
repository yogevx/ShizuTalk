package app.shizutalk.transcription;

import app.shizutalk.data.WordTime;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CancellationException;

final class SpeechEngine {
    interface Job {
        void onProgress(float fraction);

        boolean isCancelled();
    }

    static final class Piece {
        final long from;
        final long to;
        final String text;
        final List<WordTime> words;

        Piece(long from, long to, String text, List<WordTime> words) {
            this.from = from;
            this.to = to;
            this.text = text;
            this.words = words;
        }
    }

    static final int RATE = AudioStream.RATE;
    private static final int FRAME = RATE / 100;
    private static final float SILENT_PEAK = 1e-3f;

    private SpeechEngine() {
    }

    static List<TimedWords.Word> transcribe(File root, File audio, int channel, SpeechPack pack, String names, Job job, Analysis a,
                                            boolean[] leaked, boolean[] otherVoice, boolean latinCall) throws IOException {
        if (isSilent(a)) return Collections.emptyList();
        return TinyEngine.transcribe(pack.model, root, pack.code, pack.writesLatin(), names, audio, channel, a,
                Hum.muted(leaked, a.energy, a.high, a.frames), otherVoice, latinCall, levelGain(a.peak), job);
    }

    static List<Piece> lines(List<TimedWords.Word> words, Analysis a, List<TimedWords.Word> otherSide) {
        return TimedWords.pieces(words, a.samples, TimedWords.starts(otherSide));
    }

    static boolean isSilent(Analysis a) {
        return a.samples < RATE / 4 || a.peak <= SILENT_PEAK;
    }

    static final class Analysis {
        float[] energy = new float[4096];
        float[] high = new float[4096];
        int frames;
        long samples;
        float peak;
        int inputRate;
        int inputChannels;
        final HighBand band = new HighBand(4500);
        final HighBand voice = new HighBand(Hum.VOICE_HZ);
    }

    static Analysis analyse(File audio, int channel, Job job) throws IOException {
        Analysis a = new Analysis();
        final double[] acc = {0, 0};
        final int[] inFrame = {0};
        int[] format = AudioStream.decode(audio, channel, (y, n) -> {
            if (job.isCancelled()) throw new CancellationException();
            for (int i = 0; i < n; i++) {
                float v = y[i];
                float abs = Math.abs(v);
                if (abs > a.peak) a.peak = abs;
                acc[0] += v * v;
                a.band.push(v);
                double h = a.voice.push(v);
                acc[1] += h * h;
                if (++inFrame[0] == FRAME) {
                    if (a.frames == a.energy.length) {
                        a.energy = Arrays.copyOf(a.energy, a.frames * 2);
                        a.high = Arrays.copyOf(a.high, a.frames * 2);
                    }
                    a.high[a.frames] = (float) (acc[1] / FRAME);
                    a.energy[a.frames++] = (float) (acc[0] / FRAME);
                    acc[0] = 0;
                    acc[1] = 0;
                    inFrame[0] = 0;
                }
            }
            a.samples += n;
        });
        a.inputRate = format[0];
        a.inputChannels = format[1];
        return a;
    }

    private static float levelGain(float peak) {
        float gain = Math.min(0.89f / peak, 100f);
        return gain <= 1.05f ? 1f : gain;
    }
}
