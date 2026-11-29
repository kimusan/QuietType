package dk.schulz.quiettype.dictation

import dk.schulz.quiettype.settings.DictationInteraction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CollapsedOverlayGesturePolicyTest {
    @Test
    fun smallMovementIsStillATapAndLargeMovementIsADrag() {
        assertFalse(CollapsedOverlayGesturePolicy.shouldStartMove(4f))
        assertFalse(CollapsedOverlayGesturePolicy.shouldStartMove(0f))
        assertTrue(CollapsedOverlayGesturePolicy.shouldStartMove(12f))
        assertTrue(CollapsedOverlayGesturePolicy.shouldStartMove(120f))
    }

    @Test
    fun holdToTalkTapMirrorsTheExpandedMicStartStopPair() {
        assertEquals(
            CollapsedOverlayGesturePolicy.PendingUpOutcome.StartAndStop,
            CollapsedOverlayGesturePolicy.onPendingUp(DictationInteraction.HoldToTalk, movedDp = 2f),
        )
    }

    @Test
    fun tapToToggleTapToggles() {
        assertEquals(
            CollapsedOverlayGesturePolicy.PendingUpOutcome.Toggle,
            CollapsedOverlayGesturePolicy.onPendingUp(DictationInteraction.TapToToggle, movedDp = 2f),
        )
    }

    @Test
    fun aDragNeverTriggersDictationCommands() {
        DictationInteraction.entries.forEach { interaction ->
            assertEquals(
                CollapsedOverlayGesturePolicy.PendingUpOutcome.PersistPosition,
                CollapsedOverlayGesturePolicy.onPendingUp(interaction, movedDp = 20f),
            )
        }
    }
}
