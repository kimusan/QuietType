package dk.schulz.quiettype.accessibility

import dk.schulz.quiettype.R
import org.junit.Assert.assertEquals
import org.junit.Test

class QuietTypeAccessibilityPresentationTest {
    @Test
    fun statusCopyReflectsAccessibilityEnablement() {
        assertEquals(R.string.accessibility_status_enabled, QuietTypeAccessibilityPresentation.statusText(isEnabled = true))
        assertEquals(R.string.accessibility_status_disabled, QuietTypeAccessibilityPresentation.statusText(isEnabled = false))
    }

    @Test
    fun overlayLabelShowsOnlyDictationStateWithoutAppOrFieldName() {
        assertEquals(
            R.string.overlay_label_idle,
            QuietTypeAccessibilityPresentation.overlayLabel(state = OverlayDictationState.Idle),
        )
        assertEquals(
            R.string.overlay_label_listening,
            QuietTypeAccessibilityPresentation.overlayLabel(state = OverlayDictationState.Listening),
        )
        assertEquals(
            R.string.overlay_label_processing,
            QuietTypeAccessibilityPresentation.overlayLabel(state = OverlayDictationState.Processing),
        )
        assertEquals(
            R.string.overlay_label_fixing,
            QuietTypeAccessibilityPresentation.overlayLabel(state = OverlayDictationState.Fixing),
        )
    }

    @Test
    fun stopRequestSwitchesButtonToProcessingImmediately() {
        assertEquals(
            OverlayDictationState.Processing,
            QuietTypeAccessibilityPresentation.stateAfterStopRequested(wasRecording = true),
        )
        assertEquals(
            OverlayDictationState.Idle,
            QuietTypeAccessibilityPresentation.stateAfterStopRequested(wasRecording = false),
        )
    }
}
