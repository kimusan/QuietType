package dk.schulz.quiettype.dictation

import org.junit.Assert.assertEquals
import org.junit.Test

class PcmWindowAssemblerTest {
    @Test
    fun exactMultipleChunksProduceWholeWindowsWithNoRemainder() {
        val assembler = PcmWindowAssembler(windowSize = 4)
        val windows = mutableListOf<List<Float>>()

        assembler.offer(floatArrayOf(1f, 2f, 3f, 4f)) { w -> windows += w.toList() }
        assembler.offer(floatArrayOf(5f, 6f, 7f, 8f)) { w -> windows += w.toList() }

        assertEquals(listOf(listOf(1f, 2f, 3f, 4f), listOf(5f, 6f, 7f, 8f)), windows)
    }

    @Test
    fun partialWindowsAreHeldUntilTheNextChunkCompletesThem() {
        val assembler = PcmWindowAssembler(windowSize = 4)
        val windows = mutableListOf<List<Float>>()

        assembler.offer(floatArrayOf(1f, 2f)) { w -> windows += w.toList() }
        assertEquals(emptyList<List<Float>>(), windows)

        assembler.offer(floatArrayOf(3f)) { w -> windows += w.toList() }
        assertEquals(emptyList<List<Float>>(), windows)

        assembler.offer(floatArrayOf(4f, 5f, 6f, 7f, 8f, 9f)) { w -> windows += w.toList() }
        assertEquals(
            listOf(
                listOf(1f, 2f, 3f, 4f),
                listOf(5f, 6f, 7f, 8f),
            ),
            windows,
        )
        // 9f is still pending.
        assembler.offer(floatArrayOf(10f, 11f, 12f)) { w -> windows += w.toList() }
        assertEquals(listOf(listOf(9f, 10f, 11f, 12f)), windows.drop(2))
    }

    @Test
    fun chunksSmallerThanTheWindowSpanMultipleChunks() {
        val assembler = PcmWindowAssembler(windowSize = 2)
        val windows = mutableListOf<List<Float>>()

        assembler.offer(floatArrayOf(1f, 2f, 3f, 4f, 5f)) { w -> windows += w.toList() }

        assertEquals(
            listOf(listOf(1f, 2f), listOf(3f, 4f)),
            windows,
        )
    }

    @Test
    fun resetDiscardsThePartialWindow() {
        val assembler = PcmWindowAssembler(windowSize = 4)
        val windows = mutableListOf<List<Float>>()

        assembler.offer(floatArrayOf(1f, 2f)) { w -> windows += w.toList() }
        assembler.reset()
        assembler.offer(floatArrayOf(3f, 4f)) { w -> windows += w.toList() }

        // The 1f,2f partial window was discarded; 3f,4f alone never completes.
        assertEquals(emptyList<List<Float>>(), windows)
    }
}
