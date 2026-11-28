package dk.schulz.quiettype.dictation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class BoundedAudioQueueTest {
    private fun chunk(size: Int) = FloatArray(size)

    @Test
    fun pollReturnsOfferedChunksInOrder() {
        val queue = BoundedAudioQueue(maxSamples = 100)

        queue.offer(chunk(10))
        queue.offer(chunk(20))

        assertEquals(10, queue.poll(0)?.size)
        assertEquals(20, queue.poll(0)?.size)
        assertEquals(0, queue.totalSamples())
    }

    @Test
    fun dropsOldestChunksWhenTheCapIsExceeded() {
        val queue = BoundedAudioQueue(maxSamples = 100)

        queue.offer(chunk(40))
        queue.offer(chunk(40))
        queue.offer(chunk(40))

        assertEquals(80, queue.totalSamples())
        assertEquals(40, queue.droppedSamplesTotal())
        assertEquals(40, queue.poll(0)?.size)
        assertEquals(40, queue.poll(0)?.size)
    }

    @Test
    fun pollTimesOutAndReturnsNullWhenEmpty() {
        val queue = BoundedAudioQueue(maxSamples = 100)

        val start = System.currentTimeMillis()
        val result = queue.poll(50)

        assertNull(result)
        assertTrue(System.currentTimeMillis() - start >= 40)
    }

    @Test
    fun pollReturnsRemainingChunksAfterCloseThenNull() {
        val queue = BoundedAudioQueue(maxSamples = 100)

        queue.offer(chunk(10))
        queue.close()

        assertEquals(10, queue.poll(0)?.size)
        assertNull(queue.poll(0))
    }

    @Test
    fun pollBlocksUntilAChunkArrives() {
        val queue = BoundedAudioQueue(maxSamples = 100)
        val offered = CountDownLatch(1)

        val consumer = Thread {
            assertEquals(10, queue.poll(5_000)?.size)
            offered.countDown()
        }.apply { start() }

        Thread.sleep(100)
        queue.offer(chunk(10))

        assertTrue(offered.await(5, TimeUnit.SECONDS))
        consumer.join(5_000)
    }

    @Test
    fun offerAfterCloseIsIgnored() {
        val queue = BoundedAudioQueue(maxSamples = 100)

        queue.close()
        queue.offer(chunk(10))

        assertNull(queue.poll(0))
        assertEquals(0, queue.totalSamples())
    }

    @Test
    fun alwaysKeepsAtLeastOneChunkEvenIfItExceedsTheCap() {
        val queue = BoundedAudioQueue(maxSamples = 10)

        queue.offer(chunk(50))

        assertEquals(50, queue.poll(0)?.size)
        assertEquals(0, queue.droppedSamplesTotal())
    }
}
