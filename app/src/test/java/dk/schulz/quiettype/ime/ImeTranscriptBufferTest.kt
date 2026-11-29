package dk.schulz.quiettype.ime

import org.junit.Assert.assertEquals
import org.junit.Test

class ImeTranscriptBufferTest {
    @Test
    fun liveDeltasComposeIntoOneGrowingGhostText() {
        val buffer = ImeTranscriptBuffer()

        assertEquals(ImeTextAction.Compose("Hello"), buffer.onLiveDelta("Hello"))
        assertEquals(ImeTextAction.Compose("Hello world"), buffer.onLiveDelta(" world"))
    }

    @Test
    fun finalDeltaCommitsEverythingAndClearsTheBuffer() {
        val buffer = ImeTranscriptBuffer()
        buffer.onLiveDelta("Hello")

        assertEquals(ImeTextAction.Commit("Hello world."), buffer.onFinalDelta(" world."))

        // The buffer is empty: a second terminal action commits nothing.
        assertEquals(ImeTextAction.None, buffer.onEnded())
    }

    @Test
    fun blankLiveDeltasAreIgnored() {
        val buffer = ImeTranscriptBuffer()

        assertEquals(ImeTextAction.None, buffer.onLiveDelta("  \n "))
    }

    @Test
    fun sessionEndedCommitsPendingComposingText() {
        val buffer = ImeTranscriptBuffer()
        buffer.onLiveDelta("last words")

        assertEquals(ImeTextAction.Commit("last words"), buffer.onEnded())
    }

    @Test
    fun failureCommitsRecognizedWordsInsteadOfLosingThem() {
        val buffer = ImeTranscriptBuffer()
        buffer.onLiveDelta("partial")

        assertEquals(ImeTextAction.Commit("partial"), buffer.onFailed())
    }

    @Test
    fun discardWithdrawsOnlyTheComposingText() {
        val buffer = ImeTranscriptBuffer()
        buffer.onLiveDelta("mistake")

        assertEquals(ImeTextAction.ClearComposing, buffer.onDiscarded())
        assertEquals(ImeTextAction.None, buffer.onDiscarded())
    }

    @Test
    fun discardAfterCommitLeavesCommittedTextAlone() {
        val buffer = ImeTranscriptBuffer()
        buffer.onLiveDelta("keep")
        assertEquals(ImeTextAction.Commit("keep this"), buffer.onFinalDelta(" this"))

        assertEquals(ImeTextAction.None, buffer.onDiscarded())
    }
}
