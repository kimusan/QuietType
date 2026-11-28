package dk.schulz.quiettype.accessibility

import androidx.annotation.StringRes
import dk.schulz.quiettype.R

enum class OverlayDictationState {
    Idle,
    Listening,
    Processing,
    Fixing,
}

object QuietTypeAccessibilityPresentation {
    @StringRes
    fun statusText(isEnabled: Boolean): Int = if (isEnabled) {
        R.string.accessibility_status_enabled
    } else {
        R.string.accessibility_status_disabled
    }

    @StringRes
    fun overlayLabel(state: OverlayDictationState): Int = when (state) {
        OverlayDictationState.Idle -> R.string.overlay_label_idle
        OverlayDictationState.Listening -> R.string.overlay_label_listening
        OverlayDictationState.Processing -> R.string.overlay_label_processing
        OverlayDictationState.Fixing -> R.string.overlay_label_fixing
    }

    fun stateAfterStopRequested(wasRecording: Boolean): OverlayDictationState = if (wasRecording) {
        OverlayDictationState.Processing
    } else {
        OverlayDictationState.Idle
    }
}
