package dk.schulz.quiettype.dictation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IncrementalLiveTranscriptTrackerTest {
    private val maxWindowSamples = 10_000

    @Test
    fun stableWordsCommitAcrossWindowsWithoutDuplicating() {
        val tracker = IncrementalLiveTranscriptTracker(maxWindowSamples)

        // The segmenter commits up to the last space of each decode, so words
        // appear as soon as a later word makes them stable.
        assertEquals("hello", tracker.onWindowDecoded("hello world", windowEndSamples = 2_000))
        assertEquals("world", tracker.onWindowDecoded("hello world today", windowEndSamples = 4_000))
        // Re-emitted committed text is never committed again.
        assertEquals("today", tracker.onWindowDecoded("hello world today friends", windowEndSamples = 6_000))
    }

    @Test
    fun finalTailCommitsTheRemainingText() {
        val tracker = IncrementalLiveTranscriptTracker(maxWindowSamples)

        assertEquals("hello", tracker.onWindowDecoded("hello world", windowEndSamples = 2_000))
        assertEquals("world", tracker.onWindowDecoded("hello world today", windowEndSamples = 4_000))

        assertEquals("today", tracker.onFinalTailDecoded("hello world today"))
        assertNull(tracker.onFinalTailDecoded("hello world today"))
    }

    @Test
    fun windowCapForceCommitsAndStartsAFreshRegion() {
        val tracker = IncrementalLiveTranscriptTracker(maxWindowSamples)

        // Region reaches the cap: everything decoded so far is committed and
        // the region restarts at the current audio end.
        val delta = tracker.onWindowDecoded("hello world today", windowEndSamples = maxWindowSamples)

        assertEquals("hello world today", delta)
        assertEquals(maxWindowSamples, tracker.regionStart())

        // The next region decodes fresh audio; its text commits independently.
        assertEquals("brand", tracker.onWindowDecoded("brand new", windowEndSamples = maxWindowSamples + 2_000))
        assertEquals("new", tracker.onWindowDecoded("brand new region", windowEndSamples = maxWindowSamples + 4_000))
    }

    @Test
    fun revisedTextBeforeTheCommitPointIsNotReCommitted() {
        val tracker = IncrementalLiveTranscriptTracker(maxWindowSamples)

        assertEquals("hello", tracker.onWindowDecoded("hello world", windowEndSamples = 2_000))
        assertEquals("world", tracker.onWindowDecoded("hello world today", windowEndSamples = 4_000))

        // The model revises a word the user already saw inserted; the tail has
        // no new stable word, so nothing further is committed.
        assertNull(tracker.onWindowDecoded("helo world today", windowEndSamples = 5_000))
    }

    @Test
    fun blankWindowsCommitNothingAndDoNotDisturbState() {
        val tracker = IncrementalLiveTranscriptTracker(maxWindowSamples)

        assertNull(tracker.onWindowDecoded("", windowEndSamples = 2_000))
        assertNull(tracker.onWindowDecoded("   ", windowEndSamples = 4_000))
        assertEquals(0, tracker.regionStart())
    }

    @Test
    fun blankWindowAtTheCapStillAdvancesTheRegion() {
        val tracker = IncrementalLiveTranscriptTracker(maxWindowSamples)

        // Silence up to the cap: nothing to commit, but the region must still
        // advance so the next window stays bounded.
        val delta = tracker.onWindowDecoded("", windowEndSamples = maxWindowSamples)

        assertNull(delta)
        assertEquals(maxWindowSamples, tracker.regionStart())
    }

    @Test
    fun forceCommitAtTheLastWindowThenEmptyTailEndsWithoutAFinalDelta() {
        // Device session 8 regression ("Thinking" stuck after toggle-off with
        // live insertion on): the last live decode force-commits right at the
        // audio end, the stop leaves no tail audio, and the final decode is
        // skipped. The empty tail transcript must end the session cleanly —
        // onFinalTailDecoded returns null so the service publishes
        // SessionEnded instead of throwing or re-committing text.
        val tracker = IncrementalLiveTranscriptTracker(maxWindowSamples)

        assertEquals(
            "hello world today",
            tracker.onWindowDecoded("hello world today", windowEndSamples = maxWindowSamples),
        )
        assertEquals(maxWindowSamples, tracker.regionStart())

        assertNull(tracker.onFinalTailDecoded(""))
    }
}
