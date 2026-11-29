package dk.schulz.quiettype.dictation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioChunkRegionTest {
    @Test
    fun zeroStartReturnsAllChunksUntouched() {
        val chunks = listOf(floatArrayOf(1f, 2f), floatArrayOf(3f))

        assertSame(chunks, audioChunksFrom(chunks, 0))
    }

    @Test
    fun startOnAChunkBoundaryReturnsTheChunksFromThatPoint() {
        val first = floatArrayOf(1f, 2f)
        val second = floatArrayOf(3f, 4f)
        val chunks = listOf(first, second)

        val region = audioChunksFrom(chunks, 2)

        assertEquals(listOf<FloatArray>(second), region)
    }

    @Test
    fun startInsideAChunkSlicesFromThatChunkOnward() {
        val chunks = listOf(floatArrayOf(1f, 2f, 3f), floatArrayOf(4f, 5f))

        val region = audioChunksFrom(chunks, 2)

        assertEquals(2, region.size)
        assertTrue(region[0].contentEquals(floatArrayOf(3f)))
        assertTrue(region[1].contentEquals(floatArrayOf(4f, 5f)))
    }

    @Test
    fun startAtTheFinalSampleReturnsAnEmptyRegion() {
        // Device session 8 regression: a force-commit on the last live decode
        // starts the region at the final sample, so the tail decode must be
        // skipped instead of feeding the recognizer an empty window.
        val chunks = listOf(FloatArray(100), FloatArray(100))

        assertTrue(audioChunksFrom(chunks, 200).isEmpty())
    }

    @Test
    fun startPastTheEndReturnsAnEmptyRegion() {
        val chunks = listOf(FloatArray(100))

        assertTrue(audioChunksFrom(chunks, 150).isEmpty())
    }
}
