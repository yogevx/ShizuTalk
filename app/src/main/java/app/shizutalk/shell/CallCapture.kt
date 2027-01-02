package app.shizutalk.shell

import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import app.shizutalk.BuildConfig
import android.os.ParcelFileDescriptor
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.sqrt

class CallCapture(
    context: Context?,
    private val requestedMode: Int,
    private val out: ParcelFileDescriptor,
    private val options: Bundle = Bundle(),
) {
    companion object {
        private const val TAG = "ShizuTalkCapture"
        const val RATE = 48_000
        const val FRAME = RATE / 50
        private const val CHECK_AFTER_MS = 8_000L
        private const val MAX_REOPENS = 20
        private const val MAX_GAP_FRAMES = 500
        private const val MIN_GAP_MS = 100L
        private const val GRACE_MS = 800L
        private const val REOPEN_EVERY_MS = 1_000L
        private const val PROBE_AFTER_MS = 5_000L
        private const val PROBE_AT_MOST_MS = 60_000L
        private const val LINE_PROBE_MS = 1_000L
        private val MIC_SOURCES = listOf(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION, MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC,
        )

        fun open(context: Context?, source: Int): AudioRecord? {
            val r = ShellAudioRecord.create(context, source, RATE, AudioFormat.CHANNEL_IN_MONO, 1) ?: return null
            try {
                r.startRecording()
            } catch (e: Exception) {
                r.release()
                return null
            }
            if (r.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                r.release()
                return null
            }
            return r
        }

        fun shellContext(context: Context?): Context? =
            (context ?: ShellAudioRecord.systemContext())?.let { ShellAudioRecord.ShellContext(it) }
    }

    private val ctx = shellContext(context)
    private val mute = if (options.getBoolean(CaptureOptions.MUTE_MY_SIDE)) {
        runCatching { ctx?.getSystemService(AudioManager::class.java) }.getOrNull()?.let { audio -> MuteGate({ audio.isMicrophoneMute }) }
            .also { if (it == null) Log.w(TAG, "no audio service, my side is recorded while the microphone is muted") }
    } else {
        null
    }
    @Volatile private var running = false
    @Volatile private var up: AudioRecord? = null
    @Volatile private var down: AudioRecord? = null
    @Volatile private var mixed: AudioRecord? = null
    private var sides: WifiSides? = null
    private var thread: Thread? = null
    private val started = CountDownLatch(1)
    @Volatile private var startError: String? = null
    @Volatile private var stats = Bundle()

    val isRunning: Boolean get() = running && thread?.isAlive == true

    fun start(): String? {
        running = true
        thread = Thread(::run, "shizutalk-capture").apply { start() }
        if (!started.await(5, TimeUnit.SECONDS)) {
            running = false
            return CaptureErrors.TIMEOUT
        }
        return startError
    }

    fun stop(): Bundle {
        val t0 = SystemClock.elapsedRealtime()
        running = false
        val t = thread ?: return stats
        t.join(400)
        if (t.isAlive) {
            Log.i(TAG, "stop: capture thread still reading, stopping the sources")
            listOf(up, down, mixed).forEach { r -> try { r?.stop() } catch (_: Exception) {} }
            t.join(10_000)
        }
        Log.i(TAG, "stop: took ${SystemClock.elapsedRealtime() - t0} ms, alive=${t.isAlive}, stats=${stats.keySet()}")
        return stats
    }

    private fun run() {
        if (Looper.myLooper() == null) Looper.prepare()
        val s = Bundle()
        var writer: AudioWriter? = null
        try {
            val mono = options.getBoolean(CaptureOptions.MONO)
            var mode = if (mono) CaptureModes.MIXED else requestedMode
            if (mode != CaptureModes.MIXED) {
                up = open(ctx, MediaRecorder.AudioSource.VOICE_UPLINK)
                down = open(ctx, MediaRecorder.AudioSource.VOICE_DOWNLINK)
                if (up == null || down == null) {
                    up?.release(); down?.release(); up = null; down = null
                    if (mode == CaptureModes.SPLIT) {
                        startError = CaptureErrors.NO_SPLIT
                        return
                    }
                    mode = CaptureModes.MIXED
                } else {
                    mode = CaptureModes.SPLIT
                }
            }
            if (mode == CaptureModes.MIXED) {
                mixed = open(ctx, MediaRecorder.AudioSource.VOICE_CALL)
                if (mixed == null && mono) {
                    up = open(ctx, MediaRecorder.AudioSource.VOICE_UPLINK)
                    down = open(ctx, MediaRecorder.AudioSource.VOICE_DOWNLINK)
                    if (up != null && down != null) mode = CaptureModes.SPLIT
                    else { up?.release(); down?.release(); up = null; down = null }
                }
                if (mixed == null && mode == CaptureModes.MIXED) {
                    startError = CaptureErrors.NO_AUDIO
                    return
                }
            }
            val channels = if (mode == CaptureModes.SPLIT && !mono) 2 else 1
            writer = AudioWriter(
                out.fileDescriptor, RATE, channels,
                options.getString(CaptureOptions.FORMAT), options.getInt(CaptureOptions.QUALITY, AudioQuality.STANDARD),
            )
            Log.i(TAG, "recording: mode=${CaptureModes.name(mode)} channels=$channels codec=${writer.codec} bitrate=${writer.bitRate}")
            if (mute != null && mode == CaptureModes.MIXED) Log.w(TAG, "both sides come in one line, my side is recorded while the microphone is muted")
            started.countDown()
            loop(writer, mode, channels, s)
            Log.i(TAG, "loop ended after ${writer.durationMs} ms")
        } catch (t: Throwable) {
            if (started.count > 0) startError = t.message ?: t.javaClass.simpleName
            else s.putString(CaptureStats.ERROR, t.message ?: t.javaClass.simpleName)
        } finally {
            listOf(up, down, mixed).forEach { r -> try { r?.release() } catch (_: Exception) {} }
            up = null; down = null; mixed = null
            sides?.close()
            sides = null
            if (writer != null) {
                val f0 = SystemClock.elapsedRealtime()
                try {
                    writer.finish()
                    Log.i(TAG, "file finished in ${SystemClock.elapsedRealtime() - f0} ms")
                } catch (t: Throwable) {
                    s.putString(CaptureStats.ERROR, "Could not finish the file: ${t.message}")
                }
                s.putString(CaptureStats.CODEC, writer.codec)
                s.putLong(CaptureStats.DURATION_MS, writer.durationMs)
            }
            try { out.close() } catch (_: Exception) {}
            stats = s
            running = false
            started.countDown()
        }
    }

    private fun loop(writer: AudioWriter, startMode: Int, channels: Int, s: Bundle) {
        val a = ShortArray(FRAME)
        val b = ShortArray(FRAME)
        val stereo = ShortArray(FRAME * 2)
        val left = Meter()
        val right = Meter()
        var mode = startMode
        var elapsedMs = 0L
        var checked = startMode != CaptureModes.SPLIT || requestedMode != CaptureModes.AUTO || channels == 1
        var fellBackAt = -1L
        var reopens = 0
        val silence = ShortArray(FRAME * channels)
        val internet = InternetCall(ctx) { running }
        val route = SilentCall(if (options.getBoolean(CaptureOptions.APP_CALL)) SilentCall.APP_CALL_QUIET_MS else SilentCall.PHONE_CALL_QUIET_MS)
        var wifiAt = -1L
        var lineClosed = false
        var probeMs = Long.MAX_VALUE
        var probeAfterMs = PROBE_AFTER_MS
        var theirsSilentMs = 0L
        var wifiMs = 0L
        var upPeak = 0
        var downPeak = 0
        var lineHeard = false
        var reopenAt = 0L
        var next = 0L
        fun closeLine() {
            listOf(up, down, mixed).forEach { r -> try { r?.release() } catch (_: Exception) {} }
            up = null; down = null; mixed = null
            lineClosed = true
            theirsSilentMs = 0
            next = SystemClock.elapsedRealtime() + 20
        }
        val theirs = ShortArray(FRAME)
        val spare = ShortArray(FRAME)
        fun wifi(x: ShortArray, y: ShortArray?): Boolean {
            if (BuildConfig.DEBUG && options.getBoolean(CaptureOptions.TEST_LINE_TONE)) {
                tone(x, 440, elapsedMs)
                y?.let { tone(it, 660, elapsedMs) }
            }
            if (BuildConfig.DEBUG && elapsedMs < options.getInt(CaptureOptions.TEST_LINE_SILENT_MS)) {
                x.fill(0)
                y?.fill(0)
            }
            val before = sides != null
            val mine = peak(x)
            val other = y?.let(::peak) ?: 0
            upPeak = maxOf(upPeak, mine)
            downPeak = maxOf(downPeak, other)
            val loud = maxOf(mine, other) > SilentCall.SILENCE
            if (loud) lineHeard = true
            val use = route.next(maxOf(mine, other), 20, internet::now)
            if (use && !before) {
                Log.i(TAG, "both sides silent at $elapsedMs ms, $internet, using playback and microphone")
                if (wifiAt < 0) wifiAt = elapsedMs
                sides = WifiSides()
                probeMs = Long.MAX_VALUE
            } else if (!use && before) {
                Log.i(TAG, "call audio is back at $elapsedMs ms, $internet")
                sides?.close()
                sides = null
                probeMs = Long.MAX_VALUE
            }
            if (!use) return false
            if (loud) {
                probeMs = Long.MAX_VALUE
                sides!!.read(spare, theirs)
                return false
            }
            sides!!.read(x, theirs)
            wifiMs += 20
            if (sides!!.takeCloseWish() && !lineHeard) closeLine()
            if (probeMs != Long.MAX_VALUE) {
                probeMs -= 20
                if (probeMs <= 0) closeLine()
            }
            return true
        }
        var mutedNow = false
        var muteUnreadable = false
        fun write(mine: ShortArray, other: ShortArray) {
            if (mute != null && mine !== other) {
                val muted = mute.apply(mine, elapsedMs)
                if (mute.unreadable != muteUnreadable) {
                    muteUnreadable = mute.unreadable
                    if (muteUnreadable) {
                        Log.w(TAG, "mute state cannot be read at $elapsedMs ms, my side is recorded while the microphone is muted")
                    } else {
                        Log.i(TAG, "mute state can be read again at $elapsedMs ms")
                    }
                }
                if (muted != mutedNow) {
                    mutedNow = muted
                    Log.i(TAG, if (muted) "microphone muted at $elapsedMs ms, my side is silent" else "microphone unmuted at $elapsedMs ms")
                }
            }
            if (channels == 2) {
                left.add(mine)
                right.add(other)
                for (i in 0 until FRAME) {
                    stereo[2 * i] = mine[i]
                    stereo[2 * i + 1] = other[i]
                }
                writer.write(stereo, FRAME)
            } else {
                for (i in 0 until FRAME) mine[i] = (mine[i] + other[i]).coerceIn(-32768, 32767).toShort()
                left.add(mine)
                writer.write(mine, FRAME)
            }
        }
        var lastGood = SystemClock.elapsedRealtime()
        var gapFrom = -1L
        fun settleGap() {
            if (gapFrom < 0) return
            val ms = SystemClock.elapsedRealtime() - gapFrom - 20
            gapFrom = -1
            if (ms < MIN_GAP_MS) return
            val frames = (ms / 20).toInt().coerceIn(0, MAX_GAP_FRAMES)
            repeat(frames) { writer.write(silence, FRAME) }
            elapsedMs += frames * 20L
            Log.i(TAG, "bridged a gap of ${frames * 20} ms")
        }
        fun hungUp(): Boolean {
            val until = SystemClock.elapsedRealtime() + GRACE_MS
            while (running && SystemClock.elapsedRealtime() < until) SystemClock.sleep(50)
            return !running
        }
        fun lost(): Boolean {
            if (!running || reopens >= MAX_REOPENS) return false
            if (gapFrom < 0) gapFrom = lastGood
            if (hungUp()) return false
            reopens++
            return true
        }
        while (running) {
            if (lineClosed) {
                val wait = next - SystemClock.elapsedRealtime()
                if (wait > 0) SystemClock.sleep(wait)
                next += 20
                sides!!.read(a, theirs)
                sides!!.takeCloseWish()
                wifiMs += 20
                theirsSilentMs = if (peak(theirs) > SilentCall.SILENCE) 0 else theirsSilentMs + 20
                write(a, theirs)
                elapsedMs += 20
                lastGood = SystemClock.elapsedRealtime()
                val moved = !internet.now()
                if ((moved || theirsSilentMs >= probeAfterMs) && SystemClock.elapsedRealtime() >= reopenAt) {
                    reopenAt = SystemClock.elapsedRealtime() + REOPEN_EVERY_MS
                    if (!moved) probeAfterMs = minOf(probeAfterMs * 2, PROBE_AT_MOST_MS)
                    theirsSilentMs = 0
                    if (if (mode == CaptureModes.SPLIT) reopenSplit(1) else reopenMixed(1)) {
                        lineClosed = false
                        probeMs = if (moved) Long.MAX_VALUE else LINE_PROBE_MS
                    }
                }
                continue
            }
            if (mode == CaptureModes.SPLIT) {
                if (readFully(up!!, a) < FRAME || readFully(down!!, b) < FRAME) {
                    if (!lost()) break
                    Log.w(TAG, "split sources stopped at $elapsedMs ms, reopening")
                    when {
                        reopenSplit() -> Log.i(TAG, "split sources reopened")
                        reopenMixed() -> {
                            mode = CaptureModes.MIXED
                            if (fellBackAt < 0) fellBackAt = elapsedMs
                            Log.i(TAG, "split sources gone, using call audio from $elapsedMs ms")
                        }
                        sides != null -> closeLine()
                        else -> break
                    }
                    continue
                }
                settleGap()
                if (wifi(a, b)) write(a, theirs) else write(a, b)
                elapsedMs += 20
                lastGood = SystemClock.elapsedRealtime()
                if (!checked && sides == null && elapsedMs - wifiMs >= CHECK_AFTER_MS) {
                    checked = true
                    val oneSideDead = (upPeak == 0 && downPeak > 0) || (downPeak == 0 && upPeak > 0)
                    if (oneSideDead) {
                        val m = open(ctx, MediaRecorder.AudioSource.VOICE_CALL)
                        if (m != null) {
                            mixed = m
                            up?.release(); down?.release(); up = null; down = null
                            mode = CaptureModes.MIXED
                            fellBackAt = elapsedMs
                        }
                    }
                }
            } else {
                if (readFully(mixed!!, a) < FRAME) {
                    if (!lost()) break
                    Log.w(TAG, "call audio stopped at $elapsedMs ms, reopening")
                    if (!reopenMixed()) {
                        if (sides == null) break
                        closeLine()
                    }
                    continue
                }
                settleGap()
                if (wifi(a, null)) {
                    write(a, theirs)
                } else if (channels == 2) {
                    write(a, a)
                } else {
                    left.add(a)
                    writer.write(a, FRAME)
                }
                elapsedMs += 20
                lastGood = SystemClock.elapsedRealtime()
            }
        }
        s.putInt(CaptureStats.MODE, if (fellBackAt >= 0 || channels == 1) CaptureModes.MIXED else startMode)
        s.putInt(CaptureStats.CHANNELS, channels)
        s.putFloat(CaptureStats.PEAK_LEFT, left.peak / 32768f)
        s.putFloat(CaptureStats.RMS_LEFT, left.rms())
        if (channels == 2) {
            s.putFloat(CaptureStats.PEAK_RIGHT, right.peak / 32768f)
            s.putFloat(CaptureStats.RMS_RIGHT, right.rms())
        }
        if (fellBackAt >= 0) s.putLong(CaptureStats.FELL_BACK_AT_MS, fellBackAt)
        if (wifiAt >= 0) s.putLong(CaptureStats.WIFI_AT_MS, wifiAt)
    }

    private fun reopenSplit(tries: Int = 3): Boolean {
        listOf(up, down).forEach { r -> try { r?.release() } catch (_: Exception) {} }
        up = null
        down = null
        repeat(tries) { attempt ->
            if (!running) return false
            val u = open(ctx, MediaRecorder.AudioSource.VOICE_UPLINK)
            val d = open(ctx, MediaRecorder.AudioSource.VOICE_DOWNLINK)
            if (u != null && d != null) {
                up = u
                down = d
                return true
            }
            u?.release()
            d?.release()
            if (tries > 1) SystemClock.sleep(200L * (attempt + 1))
        }
        return false
    }

    private fun reopenMixed(tries: Int = 3): Boolean {
        try { mixed?.release() } catch (_: Exception) {}
        mixed = null
        repeat(tries) { attempt ->
            if (!running) return false
            open(ctx, MediaRecorder.AudioSource.VOICE_CALL)?.let {
                mixed = it
                return true
            }
            if (tries > 1) SystemClock.sleep(200L * (attempt + 1))
        }
        return false
    }

    private fun readFully(r: AudioRecord, buf: ShortArray): Int {
        var off = 0
        while (off < buf.size && running) {
            val n = r.read(buf, off, buf.size - off, AudioRecord.READ_BLOCKING)
            if (n <= 0) return off
            off += n
        }
        return off
    }

    private fun tone(x: ShortArray, hz: Int, atMs: Long) {
        val start = atMs * RATE / 1000
        for (i in x.indices) x[i] = (8_000 * kotlin.math.sin(2 * Math.PI * hz * (start + i) / RATE)).toInt().toShort()
    }

    private fun peak(x: ShortArray): Int {
        var most = 0
        for (v in x) most = maxOf(most, abs(v.toInt()))
        return most
    }

    private inner class WifiSides {
        private val theirs = PlaybackSide.open(ctx)
        private var mine: Side? = MicSide.open(ctx, MIC_SOURCES[0])
        private val tries = MicTries(last = MIC_SOURCES.lastIndex)
        private var closeWish = false

        init {
            Log.i(TAG, "playback=${theirs != null} microphone=${mine != null}")
        }

        fun read(x: ShortArray, y: ShortArray) {
            if (mine == null) x.fill(0) else mine!!.read(x)
            if (theirs == null) y.fill(0) else theirs.read(y)
            if (BuildConfig.DEBUG && tries.step < options.getInt(CaptureOptions.TEST_MIC_SILENT_STEPS)) x.fill(0)
            if (!tries.next(peak(x), 20)) return
            Log.i(TAG, "microphone silent, trying source ${MIC_SOURCES[tries.step]}")
            mine?.close()
            mine = MicSide.open(ctx, MIC_SOURCES[tries.step])
            closeWish = true
        }

        fun takeCloseWish(): Boolean = closeWish.also { closeWish = false }

        fun close() {
            mine?.close()
            theirs?.close()
        }
    }

    private class Meter {
        var peak = 0
        private var sum = 0.0
        private var count = 0L
        fun add(x: ShortArray) {
            for (v in x) {
                val m = abs(v.toInt())
                if (m > peak) peak = m
                val f = v / 32768.0
                sum += f * f
            }
            count += x.size
        }
        fun rms(): Float = if (count == 0L) 0f else sqrt(sum / count).toFloat()
    }
}
