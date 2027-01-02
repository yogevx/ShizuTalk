package app.shizutalk.transcription;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;

final class TinyEngine {
    private static final String TAG = "ShizuTalkSpeech";
    private static final int RATE = SpeechEngine.RATE;
    private static final int FRAME = RATE / 100;
    private static final int BEAM = 4;

    private static long models;
    private static String loaded;
    private static int threads;

    private TinyEngine() {
    }

    static synchronized List<TimedWords.Word> transcribe(SpeechModel model, File root, String language, boolean latin, String names,
                                                            File audio, int channel, SpeechEngine.Analysis a, boolean[] leaked,
                                                            boolean[] otherVoice, boolean latinCall, float gain, SpeechEngine.Job job)
            throws IOException {
        int big = TinyAsr.pin();
        long file = 0;
        try {
            ensureLoaded(model, root, big > 0 ? big : Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors())));
            job.onProgress(0.05f);
            file = TinyAsr.fileNew(models, language, BEAM, names.getBytes(StandardCharsets.UTF_8));
            List<TimedWords.Word> words = decode(file, audio, channel, a, leaked, gain, job);
            List<TimedWords.Word> kept = words;
            List<TimedWords.Word> missed = new ArrayList<>();
            try {
                boolean doubt = MissedSpeech.doubtsLatin(latin, latinCall, words);
                List<TimedWords.Word> trusted = doubt ? MissedSpeech.trusted(words) : words;
                missed = missed(language, audio, channel, a, leaked, otherVoice, trusted, doubt, job);
                kept = trusted;
            } catch (CancellationException e) {
                throw e;
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "second pass failed", e);
            }
            return MissedSpeech.join(kept, missed);
        } finally {
            if (file != 0) TinyAsr.fileFree(file);
            TinyAsr.unpin();
        }
    }

    static synchronized void release() {
        if (models != 0) TinyAsr.free(models);
        models = 0;
        loaded = null;
    }

    private static void ensureLoaded(SpeechModel model, File root, int wantThreads) throws IOException {
        if (models != 0 && model.id.equals(loaded) && threads == wantThreads) return;
        release();
        long started = System.nanoTime();
        models = TinyAsr.load(model.path(root, 0), model.path(root, 1), wantThreads);
        loaded = model.id;
        threads = wantThreads;
        Log.i(TAG, model.id + " loaded in " + (System.nanoTime() - started) / 1_000_000 + " ms, threads=" + wantThreads);
    }

    private static List<TimedWords.Word> decode(long file, File audio, int channel, SpeechEngine.Analysis a, boolean[] leaked,
                                                   float gain, SpeechEngine.Job job) throws IOException {
        final List<TimedWords.Word> words = new ArrayList<>();
        final float[] buf = new float[RATE];
        final int[] fill = {0};
        final long[] pos = {0};
        AudioStream.decode(audio, channel, (y, n) -> {
            for (int i = 0; i < n; i++) {
                int frame = (int) (pos[0]++ / FRAME);
                boolean muted = leaked != null && frame < leaked.length && leaked[frame];
                buf[fill[0]++] = muted ? 0f : y[i] * gain;
                if (fill[0] == buf.length) {
                    if (job.isCancelled()) throw new CancellationException();
                    TinyAsr.filePush(file, buf, fill[0]);
                    fill[0] = 0;
                    drain(file, words, job);
                    job.onProgress(0.05f + 0.85f * pos[0] / Math.max(1, a.samples));
                }
            }
        });
        if (fill[0] > 0) TinyAsr.filePush(file, buf, fill[0]);
        TinyAsr.fileFinish(file);
        drain(file, words, job);
        return words;
    }

    private static List<TimedWords.Word> missed(String language, File audio, int channel, SpeechEngine.Analysis a, boolean[] leaked,
                                                boolean[] otherVoice, List<TimedWords.Word> words, boolean doubt, SpeechEngine.Job job)
            throws IOException {
        List<TimedWords.Word> found = new ArrayList<>();
        List<MissedSpeech.Span> spans = MissedSpeech.find(a.energy, a.frames, leaked, words);
        if (spans.isEmpty()) return found;
        final float[][] clips = new float[spans.size()][];
        final long[] pos = {0};
        final int[] at = {0};
        AudioStream.decode(audio, channel, (y, n) -> {
            if (job.isCancelled()) throw new CancellationException();
            for (int i = 0; i < n && at[0] < clips.length; i++) {
                long sample = pos[0] + i;
                MissedSpeech.Span span = spans.get(at[0]);
                long from = (long) span.from * FRAME;
                if (sample < from) continue;
                if (clips[at[0]] == null) clips[at[0]] = new float[(span.to - span.from) * FRAME];
                int frame = (int) (sample / FRAME);
                boolean muted = leaked != null && frame < leaked.length && leaked[frame];
                clips[at[0]][(int) (sample - from)] = muted ? 0f : y[i];
                if (sample == (long) span.to * FRAME - 1) at[0]++;
            }
            pos[0] += n;
        });
        List<Integer> silent = new ArrayList<>(), retry = new ArrayList<>();
        for (int i = 0; i < clips.length; i++) {
            if (job.isCancelled()) throw new CancellationException();
            MissedSpeech.Span span = spans.get(i);
            if (clips[i] != null) {
                List<TimedWords.Word> heard = again(language, null, MissedSpeech.level(clips[i]), span.from / 100.0, doubt, job);
                found.addAll(heard);
                if (heard.isEmpty() && span.to - span.from <= MissedSpeech.RETRY_FRAMES) {
                    silent.add(i);
                    if (!MissedSpeech.talking(otherVoice, span) && retry.size() < MissedSpeech.MOST_RETRIES && (long) span.from * FRAME >= RATE / 2) {
                        retry.add(i);
                    }
                }
            }
            job.onProgress(0.9f + 0.05f * (i + 1) / clips.length);
        }
        int first = found.size();
        Map<Integer, float[]> before = new HashMap<>();
        if (!retry.isEmpty()) {
            try {
                float[][] sounds = before(audio, spans, retry, job);
                for (int k = 0; k < sounds.length; k++) {
                    if (job.isCancelled()) throw new CancellationException();
                    int i = retry.get(k);
                    if (sounds[k] != null) {
                        before.put(i, MissedSpeech.level(sounds[k]));
                        List<TimedWords.Word> heard = again(language, sounds[k], clips[i], spans.get(i).from / 100.0, doubt, job);
                        found.addAll(heard);
                        if (!heard.isEmpty()) silent.remove((Integer) i);
                    }
                    job.onProgress(0.95f + 0.02f * (k + 1) / sounds.length);
                }
            } catch (CancellationException e) {
                throw e;
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "listening again with the call before failed", e);
            }
        }
        int second = found.size();
        for (int k = 0; k < silent.size() && k < MissedSpeech.MOST_ALONE; k++) {
            if (job.isCancelled()) throw new CancellationException();
            int i = silent.get(k);
            found.addAll(alone(language, before.get(i), clips[i], spans.get(i).from / 100.0, doubt, job));
            job.onProgress(0.97f + 0.03f * (k + 1) / silent.size());
        }
        Log.i(TAG, "second pass: " + spans.size() + " spans without words, " + first + " words found, " + (second - first)
                + " more with the call before them in " + retry.size() + " retries, " + (found.size() - second) + " more alone");
        return found;
    }

    private static List<TimedWords.Word> alone(String language, float[] before, float[] clip, double at, boolean doubt, SpeechEngine.Job job)
            throws IOException {
        List<TimedWords.Word> brief = once(language, MissedSpeech.once(clip, false), 0, clip.length, at, doubt, job);
        List<TimedWords.Word> longer = once(language, MissedSpeech.once(clip, true), 0, clip.length, at, doubt, job);
        if (MissedSpeech.alike(brief, longer)) return brief;
        if (before == null || brief.isEmpty() && longer.isEmpty()) return new ArrayList<>();
        List<TimedWords.Word> after = once(language, MissedSpeech.once(before, clip, false), before.length, clip.length, at, doubt, job);
        return MissedSpeech.alike(brief, after) ? brief : MissedSpeech.alike(longer, after) ? longer : new ArrayList<>();
    }

    private static List<TimedWords.Word> once(String language, float[] sound, int before, int length, double at, boolean doubt, SpeechEngine.Job job)
            throws IOException {
        List<TimedWords.Word> words = MissedSpeech.placed(listen(language, sound, job), length, at, before);
        return doubt ? MissedSpeech.notLatin(words) : words;
    }

    private static float[][] before(File audio, List<MissedSpeech.Span> spans, List<Integer> retry, SpeechEngine.Job job) throws IOException {
        final float[][] out = new float[retry.size()][];
        final long[] pos = {0};
        AudioStream.decode(audio, -1, (y, n) -> {
            if (job.isCancelled()) throw new CancellationException();
            for (int k = 0; k < out.length; k++) {
                long to = (long) spans.get(retry.get(k)).from * FRAME;
                long from = Math.max(0, to - MissedSpeech.CONTEXT);
                if (pos[0] + n <= from || pos[0] >= to) continue;
                if (out[k] == null) out[k] = new float[(int) (to - from)];
                for (int i = (int) Math.max(0, from - pos[0]); i < n && pos[0] + i < to; i++) out[k][(int) (pos[0] + i - from)] = y[i];
            }
            pos[0] += n;
        });
        return out;
    }

    private static List<TimedWords.Word> again(String language, float[] before, float[] clip, double at, boolean doubt, SpeechEngine.Job job)
            throws IOException {
        List<TimedWords.Word> heard = listen(language, before == null ? MissedSpeech.twice(clip) : MissedSpeech.twice(before, clip), job);
        List<TimedWords.Word> agreed = before == null
                ? MissedSpeech.agreed(heard, clip.length, at)
                : MissedSpeech.agreed(heard, clip.length, at, before.length);
        return doubt ? MissedSpeech.notLatin(agreed) : agreed;
    }

    private static List<TimedWords.Word> listen(String language, float[] sound, SpeechEngine.Job job) throws IOException {
        long file = TinyAsr.fileNew(models, language, BEAM, new byte[0]);
        try {
            TinyAsr.filePush(file, sound, sound.length);
            TinyAsr.fileFinish(file);
            List<TimedWords.Word> heard = new ArrayList<>();
            drain(file, heard, job);
            return heard;
        } finally {
            TinyAsr.fileFree(file);
        }
    }

    private static void drain(long file, List<TimedWords.Word> out, SpeechEngine.Job job) {
        byte[] json;
        while ((json = TinyAsr.fileNext(file)) != null) {
            if (job.isCancelled()) throw new CancellationException();
            try {
                JSONArray words = new JSONArray(new String(json, StandardCharsets.UTF_8));
                for (int i = 0; i < words.length(); i++) {
                    JSONObject w = words.getJSONObject(i);
                    out.add(new TimedWords.Word(w.getString("text"), w.getDouble("start"), w.getDouble("end"), w.optBoolean("join", false)));
                }
            } catch (JSONException e) {
                Log.w(TAG, "unreadable words");
            }
        }
    }
}
