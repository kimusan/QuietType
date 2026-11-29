package dk.schulz.quiettype.dictation

import dk.schulz.quiettype.settings.DictationInteraction

object DictationInteractionController {

    fun onButtonDown(interaction: DictationInteraction, isRecording: Boolean): DictationCommand = when (interaction) {
        DictationInteraction.HoldToTalk -> if (isRecording) DictationCommand.None else DictationCommand.StartRecording
        DictationInteraction.TapToToggle -> DictationCommand.None
    }

    fun onButtonUp(interaction: DictationInteraction, isRecording: Boolean, wasDragging: Boolean): DictationCommand = when (interaction) {
        DictationInteraction.HoldToTalk -> if (isRecording) DictationCommand.StopRecording else DictationCommand.None
        DictationInteraction.TapToToggle -> if (!wasDragging) DictationCommand.ToggleRecording else DictationCommand.None
    }
}

enum class DictationCommand {
    None,
    StartRecording,
    StopRecording,
    DiscardRecording,
    ToggleRecording,
}

/**
 * Drag-to-discard: while holding the mic in hold-to-talk mode, dragging it
 * upward past the threshold arms the discard — the release then drops the
 * buffer instead of inserting it. Tap-to-toggle has no hold gesture, so it
 * is excluded (its cancel path is the notification's Discard action).
 */
object DiscardGesturePolicy {
    const val ThresholdDp = 120f

    fun shouldDiscard(
        interaction: DictationInteraction,
        isRecording: Boolean,
        dragUpDp: Float,
    ): Boolean = interaction == DictationInteraction.HoldToTalk &&
        isRecording &&
        dragUpDp >= ThresholdDp
}
