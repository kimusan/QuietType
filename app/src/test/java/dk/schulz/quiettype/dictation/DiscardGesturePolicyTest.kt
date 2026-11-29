package dk.schulz.quiettype.dictation

import dk.schulz.quiettype.settings.DictationInteraction
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscardGesturePolicyTest {
    @Test
    fun dragUpPastTheThresholdDiscardsWhileHoldingToTalk() {
        assertTrue(
            DiscardGesturePolicy.shouldDiscard(
                interaction = DictationInteraction.HoldToTalk,
                isRecording = true,
                dragUpDp = DiscardGesturePolicy.ThresholdDp,
            ),
        )
        assertTrue(
            DiscardGesturePolicy.shouldDiscard(
                interaction = DictationInteraction.HoldToTalk,
                isRecording = true,
                dragUpDp = DiscardGesturePolicy.ThresholdDp + 40f,
            ),
        )
    }

    @Test
    fun shortDragsNeverDiscard() {
        assertFalse(
            DiscardGesturePolicy.shouldDiscard(
                interaction = DictationInteraction.HoldToTalk,
                isRecording = true,
                dragUpDp = DiscardGesturePolicy.ThresholdDp - 0.5f,
            ),
        )
        // Dragging down is a negative drag-up.
        assertFalse(
            DiscardGesturePolicy.shouldDiscard(
                interaction = DictationInteraction.HoldToTalk,
                isRecording = true,
                dragUpDp = -80f,
            ),
        )
    }

    @Test
    fun tapToToggleHasNoDiscardGesture() {
        assertFalse(
            DiscardGesturePolicy.shouldDiscard(
                interaction = DictationInteraction.TapToToggle,
                isRecording = true,
                dragUpDp = DiscardGesturePolicy.ThresholdDp * 3,
            ),
        )
    }

    @Test
    fun dragWithoutAnActiveRecordingNeverDiscards() {
        assertFalse(
            DiscardGesturePolicy.shouldDiscard(
                interaction = DictationInteraction.HoldToTalk,
                isRecording = false,
                dragUpDp = DiscardGesturePolicy.ThresholdDp * 3,
            ),
        )
    }
}
