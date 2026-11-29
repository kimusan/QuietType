package dk.schulz.quiettype.dictation

import dk.schulz.quiettype.settings.DictationInteraction

/**
 * Gesture decisions for the collapsed mic-only overlay bubble. The bubble is
 * both the mic and its own move handle, so a press must first resolve into
 * one of: a drag (reposition the bubble), a hold (start dictation), or a tap
 * (the expanded mic's tap semantics). The hold-to-talk start is delayed by
 * [StartDelayMs] so a press that immediately turns into a drag never starts
 * a session.
 */
object CollapsedOverlayGesturePolicy {
    const val StartDelayMs = 150L

    // Movement below this is still a tap; beyond it the press becomes a drag.
    const val MoveSlopDp = 8f

    /** A press turned into a drag once it moved at least [MoveSlopDp]. */
    fun shouldStartMove(movedDp: Float): Boolean = movedDp >= MoveSlopDp

    enum class PendingUpOutcome {
        /** Quick tap in hold-to-talk: mirror the expanded mic (start + stop). */
        StartAndStop,
        /** Quick tap in tap-to-toggle. */
        Toggle,
        /** The press was a drag; the bubble moves instead. */
        PersistPosition,
    }

    fun onPendingUp(interaction: DictationInteraction, movedDp: Float): PendingUpOutcome = when {
        shouldStartMove(movedDp) -> PendingUpOutcome.PersistPosition
        interaction == DictationInteraction.HoldToTalk -> PendingUpOutcome.StartAndStop
        else -> PendingUpOutcome.Toggle
    }
}
