package dk.schulz.quiettype.dictation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoundedChunkBufferTest {
    private fun chunk(size: Int) = FloatArray(size)

    @Test
    fun keepsChunksWhileUnderTheCap() {
        val buffer = BoundedChunkBuffer(maxSamples = 100)

        buffer.append(chunk(40))
        buffer.append(chunk(40))

        assertEquals(80, buffer.totalSamples())
        assertEquals(2, buffer.drain().size)
    }

    @Test
    fun dropsOldestChunksWhenTheCapIsExceeded() {
        val buffer = BoundedChunkBuffer(maxSamples = 100)

        buffer.append(chunk(40))
        buffer.append(chunk(40))
        buffer.append(chunk(40))

        assertEquals(80, buffer.totalSamples())
        val drained = buffer.drain()
        assertEquals(2, drained.size)
        assertEquals(40, drained.last().size)
    }

    @Test
    fun drainEmptiesTheBuffer() {
        val buffer = BoundedChunkBuffer(maxSamples = 100)

        buffer.append(chunk(10))
        buffer.drain()

        assertEquals(0, buffer.totalSamples())
        assertTrue(buffer.drain().isEmpty())
    }

    @Test
    fun alwaysKeepsAtLeastOneChunkEvenIfItExceedsTheCap() {
        val buffer = BoundedChunkBuffer(maxSamples = 10)

        buffer.append(chunk(50))

        assertEquals(1, buffer.drain().size)
    }
}
