package app.shizutalk.shell

object CaptureModes {
    const val AUTO = 0

    const val SPLIT = 1

    const val MIXED = 2

    fun name(mode: Int) = when (mode) {
        SPLIT -> "split"
        MIXED -> "mixed"
        else -> "auto"
    }
}

object CaptureOptions {
    const val FORMAT = "format"
    const val QUALITY = "quality"
    const val MONO = "mono"
    const val APP_CALL = "appCall"
    const val MUTE_MY_SIDE = "muteMySide"
    const val TEST_LINE_SILENT_MS = "testLineSilentMs"
    const val TEST_MIC_SILENT_STEPS = "testMicSilentSteps"
    const val TEST_LINE_TONE = "testLineTone"
}

object CaptureErrors {
    const val TIMEOUT = "capture:timeout"
    const val NO_SPLIT = "capture:no-split"
    const val NO_AUDIO = "capture:no-audio"
}

object CaptureStats {
    const val MODE = "mode"
    const val CHANNELS = "channels"
    const val CODEC = "codec"
    const val DURATION_MS = "durationMs"
    const val PEAK_LEFT = "peakLeft"
    const val PEAK_RIGHT = "peakRight"
    const val RMS_LEFT = "rmsLeft"
    const val RMS_RIGHT = "rmsRight"
    const val FELL_BACK_AT_MS = "fellBackAtMs"
    const val WIFI_AT_MS = "wifiAtMs"
    const val ERROR = "error"
}
