package dk.schulz.quiettype.onboarding

import androidx.annotation.StringRes
import dk.schulz.quiettype.R

enum class OnboardingStepId {
    Welcome,
    Privacy,
    InteractionMode,
    Microphone,
    OfflineModel,
}

enum class OnboardingAction {
    None,
    OpenAccessibilitySettings,
    RequestMicrophonePermission,
    OpenModels,
}

data class OnboardingStep(
    val id: OnboardingStepId,
    @StringRes val eyebrow: Int,
    @StringRes val title: Int,
    @StringRes val body: Int,
    @StringRes val primaryAction: Int = R.string.onboarding_action_continue,
    val action: OnboardingAction = OnboardingAction.None,
    // 0 ("no resource") when [action] is None; never resolved in that case.
    @StringRes val actionLabel: Int = 0,
)

data class OnboardingPermissionStatus(
    val isAccessibilityEnabled: Boolean,
    val hasMicrophonePermission: Boolean,
    val isSelectedModelReady: Boolean,
)

object OnboardingActionLabel {
    @StringRes
    fun forStep(step: OnboardingStep, status: OnboardingPermissionStatus): Int = when (step.action) {
        OnboardingAction.OpenAccessibilitySettings -> if (status.isAccessibilityEnabled) {
            R.string.onboarding_status_accessibility_enabled
        } else {
            step.actionLabel
        }
        OnboardingAction.RequestMicrophonePermission -> if (status.hasMicrophonePermission) {
            R.string.onboarding_status_microphone_allowed
        } else {
            step.actionLabel
        }
        OnboardingAction.OpenModels -> if (status.isSelectedModelReady) {
            R.string.onboarding_status_model_ready
        } else {
            step.actionLabel
        }
        OnboardingAction.None -> step.actionLabel
    }
}

data class OnboardingFlow(
    val steps: List<OnboardingStep>,
) {
    init {
        require(steps.isNotEmpty()) { "Onboarding flow must contain at least one step." }
    }

    val totalSteps: Int = steps.size
    val lastStepIndex: Int = steps.lastIndex

    fun currentStep(index: Int): OnboardingStep = steps[index.coerceIn(0, lastStepIndex)]

    fun nextIndex(index: Int): Int = (index + 1).coerceAtMost(lastStepIndex)

    fun previousIndex(index: Int): Int = (index - 1).coerceAtLeast(0)

    fun indexOf(stepId: OnboardingStepId): Int = steps.indexOfFirst { it.id == stepId }.coerceAtLeast(0)

    fun canContinueFrom(index: Int, status: OnboardingPermissionStatus): Boolean =
        blockedReason(index, status) == null

    @StringRes
    fun blockedReason(index: Int, status: OnboardingPermissionStatus): Int? = when (currentStep(index).id) {
        OnboardingStepId.InteractionMode -> if (status.isAccessibilityEnabled) {
            null
        } else {
            R.string.onboarding_block_accessibility
        }
        OnboardingStepId.Microphone -> if (status.hasMicrophonePermission) {
            null
        } else {
            R.string.onboarding_block_microphone
        }
        // The model download is intentionally NOT a gate: a 465 MB fetch must
        // not block finishing setup. The user can download from the Models
        // tab at any time; dictation prompts until a model is prepared.
        OnboardingStepId.OfflineModel -> null
        else -> null
    }

    fun isComplete(index: Int): Boolean = index >= totalSteps

    companion object {
        fun default(): OnboardingFlow = OnboardingFlow(
            steps = listOf(
                OnboardingStep(
                    id = OnboardingStepId.Welcome,
                    eyebrow = R.string.onboarding_step_1_of_5,
                    title = R.string.onboarding_welcome_title,
                    body = R.string.onboarding_welcome_body,
                    primaryAction = R.string.onboarding_welcome_primary,
                ),
                OnboardingStep(
                    id = OnboardingStepId.Privacy,
                    eyebrow = R.string.onboarding_step_2_of_5,
                    title = R.string.onboarding_privacy_title,
                    body = R.string.onboarding_privacy_body,
                ),
                OnboardingStep(
                    id = OnboardingStepId.InteractionMode,
                    eyebrow = R.string.onboarding_step_3_of_5,
                    title = R.string.onboarding_interaction_title,
                    body = R.string.onboarding_interaction_body,
                    action = OnboardingAction.OpenAccessibilitySettings,
                    actionLabel = R.string.onboarding_action_open_accessibility,
                ),
                OnboardingStep(
                    id = OnboardingStepId.Microphone,
                    eyebrow = R.string.onboarding_step_4_of_5,
                    title = R.string.onboarding_microphone_title,
                    body = R.string.onboarding_microphone_body,
                    action = OnboardingAction.RequestMicrophonePermission,
                    actionLabel = R.string.onboarding_action_allow_microphone,
                ),
                OnboardingStep(
                    id = OnboardingStepId.OfflineModel,
                    eyebrow = R.string.onboarding_step_5_of_5,
                    title = R.string.onboarding_model_title,
                    body = R.string.onboarding_model_body,
                    primaryAction = R.string.onboarding_model_primary,
                    action = OnboardingAction.OpenModels,
                    actionLabel = R.string.onboarding_action_open_models,
                ),
            ),
        )
    }
}
