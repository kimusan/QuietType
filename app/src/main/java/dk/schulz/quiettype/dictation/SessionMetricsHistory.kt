package dk.schulz.quiettype.dictation

/**
 * Debug-only in-process ring of recent session metric summaries, so they can
 * be read on-device (Settings → Session metrics) instead of only via Logcat.
 * Like [SessionMetrics] it only ever holds durations, counts, and model names
 * — never transcript or audio content.
 */
object SessionMetricsHistory {
    private const val CAPACITY = 50

    private val lock = Any()
    private val lines = ArrayDeque<String>()

    fun add(line: String) {
        synchronized(lock) {
            if (lines.size == CAPACITY) lines.removeFirst()
            lines.addLast(line)
        }
    }

    fun snapshot(): List<String> = synchronized(lock) {
        lines.toList()
    }

    fun clear() {
        synchronized(lock) {
            lines.clear()
        }
    }
}
