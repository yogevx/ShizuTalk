package app.shizutalk.shell

class MuteGate(private val muted: () -> Boolean, private val everyMs: Long = CHECK_EVERY_MS) {
    companion object {
        const val CHECK_EVERY_MS = 100L
    }

    var unreadable = false
        private set
    private var now = false
    private var was = false
    private var checkAt = 0L

    fun apply(frame: ShortArray, atMs: Long): Boolean {
        if (atMs >= checkAt) {
            val read = runCatching(muted)
            unreadable = read.isFailure
            now = read.getOrDefault(false)
            checkAt = atMs + everyMs
        }
        val n = frame.size
        when {
            now && was -> frame.fill(0)
            now -> for (i in 0 until n) frame[i] = (frame[i] * (n - 1 - i) / n).toShort()
            was -> for (i in 0 until n) frame[i] = (frame[i] * i / n).toShort()
        }
        was = now
        return now
    }
}
