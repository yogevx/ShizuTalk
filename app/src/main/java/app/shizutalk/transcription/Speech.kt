package app.shizutalk.transcription

import android.content.Context
import android.util.Log
import app.shizutalk.data.CallRecord
import app.shizutalk.data.CallSides
import app.shizutalk.data.Segment
import app.shizutalk.data.Settings
import app.shizutalk.data.Speaker
import app.shizutalk.data.Transcript
import app.shizutalk.data.WordTimes
import java.io.File
import java.util.Locale

object Speech {
    private const val TAG = "ShizuTalkSpeech"
    private var root: File? = null

    fun modelsRoot(context: Context): File =
        root ?: File(context.filesDir, "speech").also { it.mkdirs(); root = it }

    fun pack(context: Context): SpeechPack {
        val fallback = SpeechPack.forLocale(Locale.getDefault())
        return Settings.get(context).packId?.let { SpeechPack.bySavedId(it, fallback) } ?: fallback
    }

    fun pack(context: Context, asked: String?): SpeechPack = asked?.let { SpeechPack.bySavedId(it, null) } ?: pack(context)

    fun anyInstalled(context: Context): Boolean = SpeechPack.entries.any { it.isInstalled(modelsRoot(context)) }

    fun isInstalled(context: Context, pack: SpeechPack): Boolean = pack.isInstalled(modelsRoot(context))

    fun download(context: Context, pack: SpeechPack, onProgress: (Long, Long) -> Unit, cancelled: () -> Boolean) {
        PackDownloader.download(pack.model, modelsRoot(context), object : PackDownloader.Progress {
            override fun onProgress(done: Long, total: Long) = onProgress(done, total)
            override fun isCancelled(): Boolean = cancelled()
        })
    }

    @Synchronized
    fun delete(context: Context, pack: SpeechPack) {
        TinyEngine.release()
        PackDownloader.delete(pack.model, modelsRoot(context))
        Settings.get(context).packLostAt = 0L
    }

    @Synchronized
    fun dropOldModels(context: Context) {
        val deleted = PackDownloader.deleteUnknown(modelsRoot(context))
        if (deleted && !isInstalled(context, pack(context))) Settings.get(context).packLostAt = System.currentTimeMillis()
    }

    fun missedSince(now: Long, packLostAt: Long): Long {
        val day = now - 24 * 3600_000L
        return if (packLostAt > 0) minOf(packLostAt, day) else day
    }

    @Synchronized
    fun transcribe(
        context: Context,
        record: CallRecord,
        audio: File,
        pack: SpeechPack,
        onProgress: (Float) -> Unit,
        cancelled: () -> Boolean,
    ): Transcript {
        val root = modelsRoot(context)
        fun job(from: Float, span: Float) = object : SpeechEngine.Job {
            override fun onProgress(fraction: Float) = onProgress(from + span * fraction)
            override fun isCancelled(): Boolean = cancelled()
        }
        val names = record.name.orEmpty().trim()
        val started = System.nanoTime()
        val kept: List<Segment>
        val raw: List<Segment>
        val silent: Boolean
        val analysis: SpeechEngine.Analysis
        if (record.sidesSeparated) {
            val mine = SpeechEngine.analyse(audio, 0, job(0f, 0f))
            val theirs = SpeechEngine.analyse(audio, 1, job(0f, 0f))
            onProgress(0.1f)
            val (mineLeaked, theirsLeaked) = Crosstalk.split(mine.energy, mine.frames, theirs.energy, theirs.frames)
            val heard = TwoSides.transcribe(
                root, audio, pack, names, mine, mineLeaked, theirs, theirsLeaked,
                Crosstalk.echo(mine.energy, mine.frames, theirs.energy, theirs.frames), job(0.1f, 0.45f), job(0.55f, 0.45f),
            )
            val me = SpeechEngine.lines(heard.mine, mine, heard.theirs).map { it.toSegment(Speaker.ME) }
            val them = SpeechEngine.lines(heard.theirs, theirs, heard.mine).map { it.toSegment(Speaker.THEM) }
            val levels = mapOf(Speaker.ME to level(mine), Speaker.THEM to level(theirs))
            raw = TranscriptMerge.merge(me, them)
            kept = SpeechGate.clean(raw, record.durationMs) { levels[it.speaker]?.snrDb(it.startMs, it.endMs) }
            silent = SpeechEngine.isSilent(mine) && SpeechEngine.isSilent(theirs)
            analysis = mine
        } else if (CallSides.splitUntilMs(record) > 0) {
            val mine = SpeechEngine.analyse(audio, 0, job(0f, 0f))
            val theirs = SpeechEngine.analyse(audio, 1, job(0f, 0f))
            val all = SpeechEngine.analyse(audio, -1, job(0f, 0f))
            onProgress(0.1f)
            val cut = SideCut.frames(CallSides.splitUntilMs(record))
            val (mineLeaked, theirsLeaked) = Crosstalk.split(mine.energy, minOf(cut, mine.frames), theirs.energy, minOf(cut, theirs.frames))
            val mineMuted = SideCut.mutedFrom(mineLeaked, cut, mine.frames)
            val theirsMuted = SideCut.mutedFrom(theirsLeaked, cut, theirs.frames)
            val heard = TwoSides.transcribe(
                root, audio, pack, names, mine, mineMuted, theirs, theirsMuted,
                Crosstalk.echo(mine.energy, minOf(cut, mine.frames), theirs.energy, minOf(cut, theirs.frames)), job(0.1f, 0.3f), job(0.4f, 0.3f),
            )
            val me = SpeechEngine.lines(heard.mine, mine, heard.theirs).map { it.toSegment(Speaker.ME) }
            val them = SpeechEngine.lines(heard.theirs, theirs, heard.mine).map { it.toSegment(Speaker.THEM) }
            val rest = SpeechEngine.lines(
                SpeechEngine.transcribe(root, audio, -1, pack, names, job(0.7f, 0.3f), all, SideCut.mutedBefore(cut, all.frames), null, false),
                all, emptyList(),
            ).map { it.toSegment(Speaker.UNKNOWN) }
            val levels = mapOf(Speaker.ME to level(mine), Speaker.THEM to level(theirs), Speaker.UNKNOWN to level(all))
            raw = TranscriptMerge.merge(me, them, rest)
            kept = SpeechGate.clean(raw, record.durationMs) { levels[it.speaker]?.snrDb(it.startMs, it.endMs) }
            silent = SpeechEngine.isSilent(all)
            analysis = all
        } else {
            val all = SpeechEngine.analyse(audio, -1, job(0f, 0f))
            val pieces = SpeechEngine.lines(SpeechEngine.transcribe(root, audio, -1, pack, names, job(0f, 1f), all, null, null, false), all, emptyList())
                .map { it.toSegment(Speaker.UNKNOWN) }
            val level = level(all)
            raw = TranscriptMerge.merge(pieces)
            kept = SpeechGate.clean(raw, record.durationMs) { level.snrDb(it.startMs, it.endMs) }
            silent = SpeechEngine.isSilent(all)
            analysis = all
        }
        onProgress(1f)
        val tookMs = (System.nanoTime() - started) / 1_000_000
        val audioMs = analysis.samples * 1000 / SpeechEngine.RATE
        Log.i(
            TAG,
            "pack=${pack.id} in=${analysis.inputRate}Hz/${analysis.inputChannels}ch out=${SpeechEngine.RATE}Hz " +
                "above4500Hz=${"%.0f".format(Locale.ROOT, analysis.band.db())}dB audio=${audioMs}ms took=${tookMs}ms " +
                "rtf=${"%.3f".format(Locale.ROOT, tookMs.toFloat() / audioMs.coerceAtLeast(1))} " +
                "names=${names.isNotEmpty()}",
        )
        val shown = TranscriptMerge.shown(raw, kept)
        return Transcript(
            pack.id, pack.id, shown.segments, System.currentTimeMillis(),
            silent = silent && shown.segments.isEmpty(),
            dropped = shown.dropped,
        )
    }

    @Synchronized
    fun release() {
        TinyEngine.release()
    }

    private fun level(a: SpeechEngine.Analysis) = SpeechGate.Level(a.energy, a.frames)

    private fun SpeechEngine.Piece.toSegment(speaker: Speaker) =
        Segment(from * 1000 / SpeechEngine.RATE, to * 1000 / SpeechEngine.RATE, speaker, text, WordTimes.encode(words))
}
