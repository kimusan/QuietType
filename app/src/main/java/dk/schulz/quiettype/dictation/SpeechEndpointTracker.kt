package dk.schulz.quiettype.dictation

/** Result of feeding one audio chunk into speech-endpoint tracking. */
enum class SpeechEndpointEvent {
    /** No endpoint yet; keep recording. */
    Listening,

    /** Speech was detected and has since ended: silence reached the configured duration. */
    SpeechEnded,
}

/** Tracks speech activity for silence-based session auto-stop. */
interface SpeechEndpointTracker : AutoCloseable {
    /** Feeds one PCM chunk and reports whether speech has ended. */
    fun process(chunk: FloatArray): SpeechEndpointEvent

    /** Whether any speech has been detected since the last [reset]. */
    val hasDetectedSpeech: Boolean

    /** Clears all speech state for a fresh session. */
    fun reset()

    override fun close()
}

/** What a toggle-mode recording loop should do after one analyzed chunk. */
enum class SilenceAutoStopDecision {
    /** No endpoint decision; keep recording. */
    KeepRecording,

    /** Speech happened, then the silence threshold was reached: stop and finalize. */
    StopSpeechEnded,

    /** No speech at all so far and the initial-silence budget is spent: stop. */
    StopNoSpeechDetected,
}

object SilenceAutoStopPolicy {
    /**
     * A completed VAD segment is trusted as end-of-speech because the native
     * config sets maxSpeechDuration far above the recording cap, so segments
     * are never force-closed mid-speech. The initial-silence budget applies
     * only before the first speech; afterwards ambient audio is bounded by
     * the existing duration cap.
     */
    fun decide(
        event: SpeechEndpointEvent,
        hasDetectedSpeech: Boolean,
        capturedSamples: Int,
        maxInitialSilenceSamples: Int,
    ): SilenceAutoStopDecision = when {
        event == SpeechEndpointEvent.SpeechEnded -> SilenceAutoStopDecision.StopSpeechEnded
        !hasDetectedSpeech && capturedSamples >= maxInitialSilenceSamples -> SilenceAutoStopDecision.StopNoSpeechDetected
        else -> SilenceAutoStopDecision.KeepRecording
    }
}
