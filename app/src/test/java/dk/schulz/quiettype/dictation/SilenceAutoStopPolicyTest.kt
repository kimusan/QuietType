package dk.schulz.quiettype.dictation

import org.junit.Assert.assertEquals
import org.junit.Test

class SilenceAutoStopPolicyTest {
    private val maxInitialSilenceSamples = 160_000 // 10 s at 16 kHz

    @Test
    fun completedSpeechSegmentStopsTheSession() {
        assertEquals(
            SilenceAutoStopDecision.StopSpeechEnded,
            SilenceAutoStopPolicy.decide(
                event = SpeechEndpointEvent.SpeechEnded,
                hasDetectedSpeech = true,
                capturedSamples = 48_000,
                maxInitialSilenceSamples = maxInitialSilenceSamples,
            ),
        )
    }

    @Test
    fun silenceBeforeAnySpeechOnlyStopsAfterTheInitialBudget() {
        val listening = SilenceAutoStopPolicy.decide(
            event = SpeechEndpointEvent.Listening,
            hasDetectedSpeech = false,
            capturedSamples = maxInitialSilenceSamples - 1,
            maxInitialSilenceSamples = maxInitialSilenceSamples,
        )
        assertEquals(SilenceAutoStopDecision.KeepRecording, listening)

        val overBudget = SilenceAutoStopPolicy.decide(
            event = SpeechEndpointEvent.Listening,
            hasDetectedSpeech = false,
            capturedSamples = maxInitialSilenceSamples,
            maxInitialSilenceSamples = maxInitialSilenceSamples,
        )
        assertEquals(SilenceAutoStopDecision.StopNoSpeechDetected, overBudget)
    }

    @Test
    fun silenceAfterSpeechDoesNotRefireTheInitialBudget() {
        // Speech already happened; a long tail without a completed segment
        // stays at the mercy of the duration cap, not the initial-silence rule.
        val decision = SilenceAutoStopPolicy.decide(
            event = SpeechEndpointEvent.Listening,
            hasDetectedSpeech = true,
            capturedSamples = maxInitialSilenceSamples * 2,
            maxInitialSilenceSamples = maxInitialSilenceSamples,
        )
        assertEquals(SilenceAutoStopDecision.KeepRecording, decision)
    }
}
