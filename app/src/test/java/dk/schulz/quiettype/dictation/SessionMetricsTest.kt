package dk.schulz.quiettype.dictation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionMetricsTest {
    @Test
    fun summaryContainsAllAccumulatedTimings() {
        val metrics = DictationSessionMetrics(sessionId = 7).apply {
            modelName = "Parakeet test"
            modelLoadMs = 1200.0
            micOpenMs = 40.0
            capturedAudioMs = 8000.0
            liveDecodeCount = 3
            lastLiveDecodeMs = 900.0
            lastLiveAudioMs = 6000.0
            finalDecodeMs = 800.0
            droppedAudioMs = 150.0
        }

        val summary = metrics.summary()

        assertTrue(summary.contains("session #7"))
        assertTrue(summary.contains("model=Parakeet test"))
        assertTrue(summary.contains("load=1200ms"))
        assertTrue(summary.contains("mic=40.0ms"))
        assertTrue(summary.contains("audio=8000ms"))
        assertTrue(summary.contains("liveDecodes=3"))
        assertTrue(summary.contains("liveRtf=0.15"))
        assertTrue(summary.contains("finalRtf=0.10"))
        assertTrue(summary.contains("dropped=150ms"))
        assertTrue(summary.contains("pss=n/a"))
    }

    @Test
    fun summaryReportsSampledProcessPss() {
        val metrics = DictationSessionMetrics(sessionId = 3).apply {
            pssMb = 512.0
        }

        assertTrue(metrics.summary().contains("pss=512MB"))
    }

    @Test
    fun liveDecodeRecordingTracksLatestValues() {
        val metrics = DictationSessionMetrics(sessionId = 1)

        metrics.recordLiveDecode(decodeMs = 500.0, audioMs = 2000.0)
        metrics.recordLiveDecode(decodeMs = 700.0, audioMs = 4000.0)

        assertEquals(2, metrics.liveDecodeCount)
        assertEquals(700.0, metrics.lastLiveDecodeMs, 0.0)
        assertEquals(4000.0, metrics.lastLiveAudioMs, 0.0)
    }

    @Test
    fun recordFirstTextOnlyKeepsTheFirstOccurrence() {
        val metrics = DictationSessionMetrics(sessionId = 1)

        metrics.recordFirstText()
        val first = metrics.firstTextMs
        metrics.recordFirstText()

        assertEquals(first, metrics.firstTextMs, 0.0)
    }

    @Test
    fun flushWithoutSinkIsASilentNoOp() {
        val metrics = DictationSessionMetrics(sessionId = 2)
        metrics.flush()
        assertTrue(metrics.summary().contains("session #2"))
    }
}
