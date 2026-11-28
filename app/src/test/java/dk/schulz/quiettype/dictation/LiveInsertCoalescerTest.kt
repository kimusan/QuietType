package dk.schulz.quiettype.dictation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveInsertCoalescerTest {
    private class FakeScheduler {
        val posted = mutableListOf<Pair<Runnable, Long>>()

        fun post(runnable: Runnable, delayMs: Long) {
            posted += runnable to delayMs
        }

        fun cancel(runnable: Runnable) {
            posted.removeAll { it.first === runnable }
        }

        fun fire() {
            val entry = posted.removeAt(posted.lastIndex)
            entry.first.run()
        }
    }

    private val inserted = mutableListOf<String>()

    private fun coalescer(scheduler: FakeScheduler, coalesceMs: Long = 400L) = LiveInsertCoalescer(
        coalesceMs = coalesceMs,
        post = scheduler::post,
        cancel = scheduler::cancel,
        insert = { inserted += it },
    )

    @Test
    fun burstsMergeIntoASingleInsertion() {
        val scheduler = FakeScheduler()
        val coalescer = coalescer(scheduler)

        coalescer.onLiveSegment("hello")
        coalescer.onLiveSegment("world")
        coalescer.onLiveSegment("today")
        assertTrue(inserted.isEmpty())

        scheduler.fire()

        assertEquals(listOf("hello world today"), inserted)
        assertFalse(coalescer.hasPending())
    }

    @Test
    fun eachSegmentRestartsTheTimer() {
        val scheduler = FakeScheduler()
        val coalescer = coalescer(scheduler)

        coalescer.onLiveSegment("hello")
        coalescer.onLiveSegment("world")

        assertEquals(1, scheduler.posted.size)
        assertEquals(400L, scheduler.posted.first().second)
    }

    @Test
    fun flushNowInsertsPendingTextAndCancelsTheTimer() {
        val scheduler = FakeScheduler()
        val coalescer = coalescer(scheduler)

        coalescer.onLiveSegment("hello")
        coalescer.flushNow()

        assertEquals(listOf("hello"), inserted)
        assertTrue(scheduler.posted.isEmpty())

        // A second flush with nothing pending inserts nothing.
        coalescer.flushNow()
        assertEquals(1, inserted.size)
    }

    @Test
    fun discardDropsPendingTextWithoutInserting() {
        val scheduler = FakeScheduler()
        val coalescer = coalescer(scheduler)

        coalescer.onLiveSegment("hello")
        coalescer.discard()

        assertTrue(inserted.isEmpty())
        assertTrue(scheduler.posted.isEmpty())
        assertFalse(coalescer.hasPending())
    }

    @Test
    fun coalescingResumesAfterAFlush() {
        val scheduler = FakeScheduler()
        val coalescer = coalescer(scheduler)

        coalescer.onLiveSegment("hello")
        coalescer.flushNow()
        coalescer.onLiveSegment("world")
        scheduler.fire()

        assertEquals(listOf("hello", "world"), inserted)
    }

    @Test
    fun segmentsSeparatedByANewlineJoinWithoutAnExtraSpace() {
        val scheduler = FakeScheduler()
        val coalescer = coalescer(scheduler)

        coalescer.onLiveSegment("hello world\n")
        coalescer.onLiveSegment("today")
        scheduler.fire()

        assertEquals(listOf("hello world\ntoday"), inserted)
    }
}
