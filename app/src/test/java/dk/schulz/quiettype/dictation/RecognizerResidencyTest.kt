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
    fun acquireWithSameKeyTransfersOwnershipOutOfTheCache() {
        val scheduler = FakeScheduler()
        val residency = cache(scheduler)
        val recognizer = FakeRecognizer()
        residency.retain("parakeet", recognizer) { (it as FakeRecognizer).release() }
        assertEquals(1, scheduler.posted.size)

        val cached = residency.acquire("parakeet") as FakeRecognizer

        assertTrue(cached === recognizer)
        assertTrue(!cached.released)
        assertTrue(scheduler.posted.isEmpty())
        // Ownership left the cache; until retain() puts it back, the slot is
        // empty so a failure-path direct release cannot leave a dangling entry.
        assertNull(residency.residentKey())
    }

    @Test
    fun retainAfterAcquireKeepsTheSameRecognizerAliveAndResident() {
        // The crash regression: session 2 gets a cache hit, then retains the
        // SAME instance at session end. The old code released the stale slot
        // unconditionally, freeing the recognizer the new slot still held;
        // session 3 then acquired a use-after-free native object and the
        // process died. The same instance must never be released by retain.
        val scheduler = FakeScheduler()
        val residency = cache(scheduler)
        val recognizer = FakeRecognizer()
        val releaser: (Any) -> Unit = { (it as FakeRecognizer).release() }
        residency.retain("parakeet", recognizer, releaser)

        val cached = residency.acquire("parakeet")!!
        residency.retain("parakeet", cached, releaser)

        assertTrue(!recognizer.released)
        assertEquals("parakeet", residency.residentKey())
        assertEquals(1, scheduler.posted.size)
    }

    @Test
    fun failedSessionDirectReleaseAfterAcquireLeavesNoDanglingEntry() {
        // Session 2 hits the cache and then fails: the service releases the
        // recognizer directly. The cache must not hand the freed object to a
        // later session.
        val scheduler = FakeScheduler()
        val residency = cache(scheduler)
        val recognizer = FakeRecognizer()
        residency.retain("parakeet", recognizer) { (it as FakeRecognizer).release() }

        val cached = residency.acquire("parakeet") as FakeRecognizer
        cached.release()

        assertTrue(cached.released)
        assertNull(residency.acquire("parakeet"))
    }

    @Test
    fun retainingTheSameInstanceTwiceDoesNotReleaseIt() {
        val scheduler = FakeScheduler()
        val residency = cache(scheduler)
        val recognizer = FakeRecognizer()
        val releaser: (Any) -> Unit = { (it as FakeRecognizer).release() }

        residency.retain("parakeet", recognizer, releaser)
        residency.retain("parakeet", recognizer, releaser)

        assertTrue(!recognizer.released)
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
