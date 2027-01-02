package app.shizutalk.calls

import android.content.Context
import android.media.AudioManager
import android.os.Bundle
import android.os.ParcelFileDescriptor
import app.shizutalk.BuildConfig
import app.shizutalk.R
import app.shizutalk.access.Access
import app.shizutalk.access.AccessText
import app.shizutalk.data.CallRecord
import app.shizutalk.data.CallStore
import app.shizutalk.data.Direction
import app.shizutalk.data.Settings
import app.shizutalk.shell.AudioQuality
import app.shizutalk.shell.CaptureErrors
import app.shizutalk.shell.CaptureModes
import app.shizutalk.shell.CaptureOptions
import app.shizutalk.shell.CaptureStats
import android.util.Log
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Recorder {
    private const val TAG = "Recorder"
    private const val REPLACED_MS = 400L
    private val lock = Mutex()

    private fun accessProblem(context: Context): String =
        context.getString(AccessText.problem(Access.way(context), runCatching { Access.status(context) }.getOrNull()))

    private fun captureProblem(context: Context, error: String): String = when (error) {
        CaptureErrors.TIMEOUT -> context.getString(R.string.capture_error_timeout)
        CaptureErrors.NO_SPLIT -> context.getString(R.string.capture_error_no_split)
        CaptureErrors.NO_AUDIO -> context.getString(AccessText.noAudio(Access.way(context)))
        else -> error
    }

    fun newId(now: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date(now))

    suspend fun start(context: Context, direction: Direction, number: String?, discardable: Boolean = false, appCall: Boolean = false): String? = lock.withLock {
        val settings = Settings.get(context)
        if (appCall && !settings.appCall) return null
        CallStore.init(context)
        settings.activeCallId?.let { active ->
            val running = runCatching { Access.capture(context).isRecording }.getOrDefault(false)
            if (running) return null
            finish(context, active, Bundle().apply { putString(CaptureStats.ERROR, "The recording was interrupted") })
        }
        val service = try {
            Access.capture(context)
        } catch (t: Throwable) {
            Access.nudge(context)
            try {
                Access.capture(context)
            } catch (again: Throwable) {
                return accessProblem(context)
            }
        }
        val now = System.currentTimeMillis()
        val id = newId(now)
        val format = settings.recordFormat
        val file = CallStore.newAudioFile(id, extension(AudioQuality.captureFormat(format)))
        val options = Bundle().apply {
            putString(CaptureOptions.FORMAT, AudioQuality.captureFormat(format))
            putInt(CaptureOptions.QUALITY, AudioQuality.captureQuality(format, settings.recordQuality))
            putBoolean(CaptureOptions.MONO, settings.recordMono)
            putBoolean(CaptureOptions.APP_CALL, settings.appCall)
            putBoolean(CaptureOptions.MUTE_MY_SIDE, settings.muteMySide && !settings.recordMono)
            if (BuildConfig.DEBUG) {
                putBoolean(CaptureOptions.TEST_LINE_TONE, File(context.filesDir, "debug/line-tone").exists())
                val test = runCatching { File(context.filesDir, "debug/silent-line").readText().trim().split(' ').map { it.toInt() } }.getOrDefault(emptyList())
                putInt(CaptureOptions.TEST_LINE_SILENT_MS, test.getOrElse(0) { 0 })
                putInt(CaptureOptions.TEST_MIC_SILENT_STEPS, test.getOrElse(1) { 0 })
            }
        }
        val pfd = ParcelFileDescriptor.open(
            file,
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE or ParcelFileDescriptor.MODE_READ_WRITE,
        )
        val error = try {
            service.startWith(pfd, CaptureModes.AUTO, options)
        } catch (replaced: Exception) {
            Log.w(TAG, "the capture service was replaced, trying the new one", replaced)
            delay(REPLACED_MS)
            runCatching { Access.capture(context).startWith(pfd, CaptureModes.AUTO, options) }
                .getOrElse { context.getString(R.string.capture_error_stopped) }
        } finally {
            pfd.close()
        }
        if (error != null) {
            file.delete()
            return captureProblem(context, error)
        }
        CallStore.save(
            CallRecord(
                id = id, startedAt = now, number = number,
                name = CallLogLookup.contactName(context, number), direction = direction, audioFile = file.name,
                monoSetting = settings.recordMono,
            ),
        )
        settings.activeCallId = id
        CallApps.watch(context, id, number, discardable)
        Buzz.started(context)
        Log.i(TAG, "recording $id, audio route ${route(context)}")
        null
    }

    private fun route(context: Context): String = runCatching {
        val am = context.getSystemService(AudioManager::class.java)
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type }.distinct().sorted()
        "call=${am.communicationDevice?.type ?: -1} mode=${am.mode} outputs=$outputs"
    }.getOrDefault("unknown")

    fun extension(codec: String?): String = AudioQuality.extension(codec)

    suspend fun stop(context: Context): CallRecord? {
        val saved = stopCapture(context) ?: return null
        return toChosenFormat(context, saved)
    }

    suspend fun stopCapture(context: Context): CallRecord? = lock.withLock {
        val settings = Settings.get(context)
        CallStore.init(context)
        val id = settings.activeCallId ?: return null
        val stats = try {
            Access.capture(context).stop()
        } catch (t: Throwable) {
            Bundle().apply { putString(CaptureStats.ERROR, t.message ?: "The capture service stopped") }
        }
        if (!CallApps.discarding(id)) Buzz.stopped(context)
        Log.i(TAG, "stopped $id, audio route ${route(context)}")
        finish(context, id, stats)
    }

    internal suspend fun toChosenFormat(context: Context, record: CallRecord): CallRecord {
        val settings = Settings.get(context)
        val format = settings.recordFormat
        if (format != AudioQuality.MP3 || record.error != null || record.durationMs <= 0 || Formats.of(record) == format) return record
        val converted = withContext(Dispatchers.IO) {
            runCatching { Formats.convert(context, record.id, format, settings.recordQuality) }.getOrDefault(false)
        }
        if (!converted) Log.w(TAG, "MP3 conversion failed for ${record.id}, kept ${record.audioFile}")
        return CallStore.get(record.id) ?: record
    }

    private suspend fun finish(context: Context, id: String, stats: Bundle): CallRecord? {
        val settings = Settings.get(context)
        settings.activeCallId = null
        CallApps.settle(id)
        if (CallApps.discarded(id)) {
            CallStore.delete(id)
            Log.i(TAG, "discarded $id, its app is not recorded")
            return null
        }
        val record = CallStore.get(id) ?: return null
        if (!stats.containsKey(CaptureStats.CODEC) && !stats.containsKey(CaptureStats.ERROR)) {
            val file = CallStore.audio(record)
            val settled = FileSettle.await({ if (file.isFile) file.length() else 0L })
            Log.w(TAG, "capture did not confirm the end of $id, file settled=$settled at ${file.length()} bytes")
        }
        val found = CallLogLookup.find(context, record.startedAt)
        val outcome = CallApps.afterCall(context, CallStore.get(id)?.appPackage ?: record.appPackage, !record.number.isNullOrBlank(), found, record.startedAt)
        val log = found?.takeIf { outcome.logIsThisCall }
        val now = System.currentTimeMillis()
        var audioFile = record.audioFile
        val codec = stats.getString(CaptureStats.CODEC)
        if (codec != null && !audioFile.endsWith("." + extension(codec))) {
            val from = CallStore.audio(record)
            val to = CallStore.newAudioFile(id, extension(codec))
            if (from.renameTo(to)) audioFile = to.name
        }
        var duration = stats.getLong(CaptureStats.DURATION_MS, now - record.startedAt)
        var fellBack = stats.getLong(CaptureStats.FELL_BACK_AT_MS, -1)
        val error = stats.getString(CaptureStats.ERROR)
        val direction = log?.direction?.takeIf { it != Direction.UNKNOWN } ?: record.direction
        val lead = RingTrim.leadMs(direction, duration, log?.durationSec ?: 0)
        if (lead > 0 && error == null && AudioTrim.dropStart(CallStore.audio(record.copy(audioFile = audioFile)), lead)) {
            duration -= lead
            fellBack = RingTrim.shift(fellBack, lead)
        }
        val saved = record.copy(
            endedAt = now,
            durationMs = duration,
            number = log?.number ?: record.number,
            name = log?.name ?: record.name.takeIf { outcome.appPackage != null || !record.number.isNullOrBlank() },
            direction = direction,
            audioFile = audioFile,
            codec = codec,
            captureMode = stats.getInt(CaptureStats.MODE, CaptureModes.MIXED),
            channels = stats.getInt(CaptureStats.CHANNELS, 1),
            peakLeft = stats.getFloat(CaptureStats.PEAK_LEFT, 0f),
            peakRight = stats.getFloat(CaptureStats.PEAK_RIGHT, 0f),
            fellBackAtMs = fellBack,
            wifiAtMs = stats.getLong(CaptureStats.WIFI_AT_MS, -1),
            error = if (duration > 0) null else error,
            appPackage = outcome.appPackage,
        )
        CallStore.save(saved)
        AppCalls.watch(context)
        return saved
    }
}
