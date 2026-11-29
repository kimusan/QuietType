package dk.schulz.quiettype.dictation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DictationSessionTest {
    private fun idle(permission: Boolean = true) = DictationSessionState.idle(hasMicrophonePermission = permission)

    @Test
    fun sessionStartedMarksStateRecordingAndClearsPreviousSession() {
        val afterFailure = idle().applyEvent(DictationSessionEvent.SessionFailed("model missing"))

        val result = afterFailure.applyEvent(DictationSessionEvent.SessionStarted("Parakeet"))

        assertTrue(result.isRecording)
        assertFalse(result.isProcessing)
        assertEquals(DictationBlockReason.None, result.blockReason)
        assertEquals("", result.failureReason)
    }

    @Test
    fun sessionFailedClearsRecordingAndExposesReason() {
        val recording = idle().applyEvent(DictationSessionEvent.SessionStarted("Parakeet"))

        val result = recording.applyEvent(DictationSessionEvent.SessionFailed("Download and prepare the model."))

        assertFalse(result.isRecording)
        assertFalse(result.isProcessing)
        assertEquals("Download and prepare the model.", result.failureReason)
    }

    @Test
    fun liveTranscriptUpdatesPartialWhileRecording() {
        val recording = idle().applyEvent(DictationSessionEvent.SessionStarted("Parakeet"))

        val result = recording.applyEvent(DictationSessionEvent.LiveTranscript("hello"))

        assertTrue(result.isRecording)
        assertEquals("hello", result.latestPartialTranscript)
    }

    @Test
    fun finalTranscriptEndsSessionAndStoresText() {
        val recording = idle()
            .applyEvent(DictationSessionEvent.SessionStarted("Parakeet"))
            .applyEvent(DictationSessionEvent.ProcessingStateChanged(isProcessing = true))

        val result = recording.applyEvent(DictationSessionEvent.FinalTranscript("hello QuietType"))

        assertFalse(result.isRecording)
        assertFalse(result.isProcessing)
        assertEquals("hello QuietType", result.latestFinalTranscript)
    }

    @Test
    fun sessionEndedClearsRecordingWithoutFailureOrTranscript() {
        val recording = idle()
            .applyEvent(DictationSessionEvent.SessionStarted("Parakeet"))
            .applyEvent(DictationSessionEvent.ProcessingStateChanged(isProcessing = true))

        val result = recording.applyEvent(DictationSessionEvent.SessionEnded)

        assertFalse(result.isRecording)
        assertFalse(result.isProcessing)
        assertEquals(DictationBlockReason.None, result.blockReason)
        assertEquals("", result.failureReason)
        assertEquals("", result.latestFinalTranscript)
    }

    @Test
    fun sessionEndedAfterFinalTranscriptKeepsTheTranscriptAndClearsState() {
        // The recording service now always follows FinalTranscript with
        // SessionEnded so every success path ends in a terminal event; the
        // reducer must treat the pair idempotently.
        val recording = idle()
            .applyEvent(DictationSessionEvent.SessionStarted("Parakeet"))
            .applyEvent(DictationSessionEvent.ProcessingStateChanged(isProcessing = true))

        val result = recording
            .applyEvent(DictationSessionEvent.FinalTranscript("hello QuietType"))
            .applyEvent(DictationSessionEvent.SessionEnded)

        assertFalse(result.isRecording)
        assertFalse(result.isProcessing)
        assertEquals("hello QuietType", result.latestFinalTranscript)
    }

    @Test
    fun sessionDiscardedClearsStateAndPartialWithoutErrorOrTranscript() {
        val recording = idle()
            .applyEvent(DictationSessionEvent.SessionStarted("Parakeet"))
            .applyEvent(DictationSessionEvent.LiveTranscript("hello"))
            .applyEvent(DictationSessionEvent.ProcessingStateChanged(isProcessing = true))

        val result = recording.applyEvent(DictationSessionEvent.SessionDiscarded)

        assertFalse(result.isRecording)
        assertFalse(result.isProcessing)
        assertEquals("", result.failureReason)
        assertEquals("", result.latestPartialTranscript)
        assertEquals("", result.latestFinalTranscript)
    }

    @Test
    fun processingStateChangesWithoutAffectingRecording() {
        val recording = idle().applyEvent(DictationSessionEvent.SessionStarted("Parakeet"))

        val processing = recording.applyEvent(DictationSessionEvent.ProcessingStateChanged(isProcessing = true))
        val idleAgain = processing.applyEvent(DictationSessionEvent.ProcessingStateChanged(isProcessing = false))

        assertTrue(processing.isProcessing)
        assertTrue(idleAgain.isRecording)
        assertFalse(idleAgain.isProcessing)
    }
}
