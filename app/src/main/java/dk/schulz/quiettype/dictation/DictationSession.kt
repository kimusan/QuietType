package dk.schulz.quiettype.dictation

enum class DictationBlockReason {
    None,
    MicrophonePermissionMissing,
}

data class DictationSessionState(
    val hasMicrophonePermission: Boolean,
    val isRecording: Boolean,
    val isProcessing: Boolean,
    val blockReason: DictationBlockReason,
    val failureReason: String,
    val latestPartialTranscript: String,
    val latestFinalTranscript: String,
) {
    companion object {
        fun idle(hasMicrophonePermission: Boolean): DictationSessionState = DictationSessionState(
            hasMicrophonePermission = hasMicrophonePermission,
            isRecording = false,
            isProcessing = false,
            blockReason = DictationBlockReason.None,
            failureReason = "",
            latestPartialTranscript = "",
            latestFinalTranscript = "",
        )
    }
}

/**
 * Reduces session events published by the recording service into UI state.
 * The recording service is the single owner of "is dictation running"; UI layers
 * never set recording state optimistically, they only apply these events.
 */
fun DictationSessionState.applyEvent(event: DictationSessionEvent): DictationSessionState = when (event) {
    is DictationSessionEvent.SessionStarted -> copy(
        isRecording = true,
        isProcessing = false,
        blockReason = DictationBlockReason.None,
        failureReason = "",
        latestPartialTranscript = "",
        latestFinalTranscript = "",
    )

    is DictationSessionEvent.SessionFailed -> copy(
        isRecording = false,
        isProcessing = false,
        failureReason = event.reason,
    )

    is DictationSessionEvent.LiveTranscript -> copy(
        isRecording = true,
        latestPartialTranscript = event.transcript,
    )

    is DictationSessionEvent.FinalTranscript -> copy(
        isRecording = false,
        isProcessing = false,
        latestFinalTranscript = event.transcript,
    )

    is DictationSessionEvent.ProcessingStateChanged -> copy(
        isProcessing = event.isProcessing,
    )

    is DictationSessionEvent.SessionEnded -> copy(
        isRecording = false,
        isProcessing = false,
    )

    is DictationSessionEvent.SessionDiscarded -> copy(
        isRecording = false,
        isProcessing = false,
        latestPartialTranscript = "",
    )
}
