package dk.schulz.quiettype.dictation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionMetricsHistoryTest {
    @Test
    fun snapshotReturnsAddedLinesInOrder() {
        SessionMetricsHistory.clear()

        SessionMetricsHistory.add("session #1 load=100ms")
        SessionMetricsHistory.add("session #2 load=200ms")

        assertEquals(listOf("session #1 load=100ms", "session #2 load=200ms"), SessionMetricsHistory.snapshot())
    }

    @Test
    fun keepsOnlyTheMostRecentLinesWhenFull() {
        SessionMetricsHistory.clear()
        repeat(60) { index -> SessionMetricsHistory.add("session #$index") }

        val snapshot = SessionMetricsHistory.snapshot()

        assertEquals(50, snapshot.size)
        assertEquals("session #10", snapshot.first())
        assertEquals("session #59", snapshot.last())
    }

    @Test
    fun clearEmptiesTheHistory() {
        SessionMetricsHistory.add("session #1")
        SessionMetricsHistory.clear()

        assertTrue(SessionMetricsHistory.snapshot().isEmpty())
    }

    @Test
    fun snapshotIsIsolatedFromLaterMutations() {
        SessionMetricsHistory.clear()
        SessionMetricsHistory.add("session #1")
        val snapshot = SessionMetricsHistory.snapshot()

        SessionMetricsHistory.add("session #2")

        assertEquals(listOf("session #1"), snapshot)
    }
}
