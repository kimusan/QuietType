package dk.schulz.quiettype.dictation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecognizerResidencyTest {
    private class FakeRecognizer {
        var released = false
        fun release() {
            released = true
        }
    }

    private class FakeScheduler {
        val posted = mutableListOf<Pair<Runnable, Long>>()

        fun schedule(runnable: Runnable, delayMs: Long) {
            posted += runnable to delayMs
        }

        fun cancel(runnable: Runnable) {
            posted.removeAll { it.first === runnable }
        }

        fun fireLatest() {
            val latest = posted.removeAt(posted.lastIndex)
            latest.first.run()
        }
    }

    private fun cache(scheduler: FakeScheduler) = RecognizerResidency(
        idleEvictionMs = 1_000,
        scheduleIdleEviction = scheduler::schedule,
        cancelIdleEviction = scheduler::cancel,
    )

    @Test
    fun acquireReturnsNullWhenNothingIsResident() {
        val residency = cache(FakeScheduler())

        assertNull(residency.acquire("parakeet"))
    }

    @Test
    fun retainThenAcquireWithSameKeyReturnsRecognizerAndCancelsTimer() {
        val scheduler = FakeScheduler()
        val residency = cache(scheduler)
        val recognizer = FakeRecognizer()

        residency.retain("parakeet", recognizer) { (it as FakeRecognizer).release() }
        assertEquals(1, scheduler.posted.size)

        val cached = residency.acquire("parakeet") as FakeRecognizer

        assertTrue(cached === recognizer)
        assertTrue(!cached.released)
        assertTrue(scheduler.posted.isEmpty())
        assertEquals("parakeet", residency.residentKey())
    }

    @Test
    fun acquireWithDifferentKeyReleasesStaleRecognizerAndReturnsNull() {
        val residency = cache(FakeScheduler())
        val recognizer = FakeRecognizer()
        residency.retain("parakeet", recognizer) { (it as FakeRecognizer).release() }

        val cached = residency.acquire("whisper-tiny")

        assertNull(cached)
        assertTrue(recognizer.released)
        assertNull(residency.residentKey())
    }

    @Test
    fun idleEvictionReleasesResidentRecognizer() {
        val scheduler = FakeScheduler()
        val residency = cache(scheduler)
        val recognizer = FakeRecognizer()
        residency.retain("parakeet", recognizer) { (it as FakeRecognizer).release() }

        scheduler.fireLatest()

        assertTrue(recognizer.released)
        assertNull(residency.residentKey())
    }

    @Test
    fun evictAllReleasesResidentRecognizerOnce() {
        val scheduler = FakeScheduler()
        val residency = cache(scheduler)
        val recognizer = FakeRecognizer()
        residency.retain("parakeet", recognizer) { (it as FakeRecognizer).release() }

        residency.evictAll()
        residency.evictAll()

        assertTrue(recognizer.released)
        assertTrue(scheduler.posted.isEmpty())
    }

    @Test
    fun retainReplacesPreviousEntryAndReleasesIt() {
        val scheduler = FakeScheduler()
        val residency = cache(scheduler)
        val first = FakeRecognizer()
        val second = FakeRecognizer()
        residency.retain("parakeet", first) { (it as FakeRecognizer).release() }

        residency.retain("parakeet", second) { (it as FakeRecognizer).release() }

        assertTrue(first.released)
        assertTrue(!second.released)
        assertEquals(1, scheduler.posted.size)
        assertTrue(residency.acquire("parakeet") === second)
    }

    @Test
    fun staleIdleTimerFiringAfterReplacementIsANoOp() {
        val scheduler = FakeScheduler()
        val residency = cache(scheduler)
        val first = FakeRecognizer()
        val second = FakeRecognizer()
        residency.retain("parakeet", first) { (it as FakeRecognizer).release() }
        val staleTimer = scheduler.posted.first().first
        residency.retain("parakeet", second) { (it as FakeRecognizer).release() }

        staleTimer.run()

        assertTrue(!second.released)
        assertEquals("parakeet", residency.residentKey())
    }
}
