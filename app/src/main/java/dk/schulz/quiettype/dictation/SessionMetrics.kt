package dk.schulz.quiettype.dictation

import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Debug-only timing instrumentation for dictation sessions.
 *
 * Only durations, counts, and model names are ever emitted — never transcript
 * or audio content — preserving the project's no-logging privacy posture.
 * Nothing is emitted unless a sink is installed; the Android services install
 * a Log-based sink in debug builds only. Unit tests run with no sink.
 */
object SessionMetrics {
    private val sessionCounter = AtomicLong(0)

    @Volatile
    var sink: ((String) -> Unit)? = null

    fun nextSessionId(): Long = sessionCounter.incrementAndGet()

    fun log(line: String) {
        sink?.invoke(line)
    }
}

/**
 * Accumulates one dictation session's timings and flushes a single structured
 * summary line at session end. Pure JVM logic; safe to unit test.
 */
class DictationSessionMetrics(
    val sessionId: Long = SessionMetrics.nextSessionId(),
) {
    var modelName: String = ""
    var modelLoadMs: Double = 0.0
    var micOpenMs: Double = 0.0
    var capturedAudioMs: Double = 0.0
    var liveDecodeCount: Int = 0
    var lastLiveDecodeMs: Double = 0.0
    var lastLiveAudioMs: Double = 0.0
    var firstTextMs: Double = 0.0
    var finalDecodeMs: Double = 0.0
    var droppedAudioMs: Double = 0.0

    /**
     * Process PSS in MB sampled at session end (debug builds only, set by the
     * recording service). Carries the resident-recognizer RAM cost per model;
     * stays 0.0 (printed as n/a) when not sampled.
     */
    var pssMb: Double = 0.0

    private val sessionStartMs = nowMs()

    fun nowMs(): Double = System.nanoTime() / 1_000_000.0

    fun measure(block: () -> Double): Double {
        val start = nowMs()
        val result = block()
        return nowMs() - start
    }

    fun recordLiveDecode(decodeMs: Double, audioMs: Double) {
        liveDecodeCount++
        lastLiveDecodeMs = decodeMs
        lastLiveAudioMs = audioMs
    }

    fun recordFirstText() {
        if (firstTextMs == 0.0) {
            firstTextMs = nowMs() - sessionStartMs
        }
    }

    fun flush() {
        SessionMetrics.log(summary())
    }

    fun summary(): String {
        val sessionMs = nowMs() - sessionStartMs
        val liveRtf = if (lastLiveAudioMs > 0.0) lastLiveDecodeMs / lastLiveAudioMs else 0.0
        val finalRtf = if (capturedAudioMs > 0.0) finalDecodeMs / capturedAudioMs else 0.0
        return buildString {
            append("session #").append(sessionId)
            append(" model=").append(modelName.ifEmpty { "unknown" })
            append(" load=").append(format(modelLoadMs))
            append(" mic=").append(format(micOpenMs))
            append(" audio=").append(format(capturedAudioMs))
            append(" liveDecodes=").append(liveDecodeCount)
            append(" lastLive=").append(format(lastLiveDecodeMs))
            append(" liveRtf=").append(String.format(Locale.ROOT, "%.2f", liveRtf))
            append(" firstText=").append(format(firstTextMs))
            append(" final=").append(format(finalDecodeMs))
            append(" finalRtf=").append(String.format(Locale.ROOT, "%.2f", finalRtf))
            append(" dropped=").append(format(droppedAudioMs))
            append(" pss=").append(if (pssMb > 0.0) String.format(Locale.ROOT, "%.0fMB", pssMb) else "n/a")
            append(" total=").append(format(sessionMs))
        }
    }

    private fun format(value: Double): String = when {
        value <= 0.0 -> "n/a"
        value >= 100.0 -> String.format(Locale.ROOT, "%.0fms", value)
        else -> String.format(Locale.ROOT, "%.1fms", value)
    }
}
