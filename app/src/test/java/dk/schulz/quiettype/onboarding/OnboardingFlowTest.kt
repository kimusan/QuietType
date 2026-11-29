package dk.schulz.quiettype.onboarding

import dk.schulz.quiettype.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingFlowTest {
    @Test
    fun onboardingIncludesConcreteSetupActions() {
        val flow = OnboardingFlow.default()

        assertEquals(
            OnboardingAction.OpenAccessibilitySettings,
            flow.steps.first { it.id == OnboardingStepId.InteractionMode }.action,
        )
        assertEquals(
            OnboardingAction.RequestMicrophonePermission,
            flow.steps.first { it.id == OnboardingStepId.Microphone }.action,
        )
        assertEquals(
            OnboardingAction.OpenModels,
            flow.steps.first { it.id == OnboardingStepId.OfflineModel }.action,
        )
    }

    @Test
    fun onboardingActionsHaveUserFacingLabels() {
        val actionableSteps = OnboardingFlow.default().steps.filter { it.action != OnboardingAction.None }

        assertTrue(actionableSteps.all { it.actionLabel != 0 })
        assertEquals(R.string.onboarding_action_open_accessibility, actionableSteps.first { it.action == OnboardingAction.OpenAccessibilitySettings }.actionLabel)
        assertEquals(R.string.onboarding_action_allow_microphone, actionableSteps.first { it.action == OnboardingAction.RequestMicrophonePermission }.actionLabel)
        assertEquals(R.string.onboarding_action_open_models, actionableSteps.first { it.action == OnboardingAction.OpenModels }.actionLabel)
    }

    @Test
    fun onboardingActionLabelsReflectAlreadyGrantedPermissions() {
        val status = OnboardingPermissionStatus(
            isAccessibilityEnabled = true,
            hasMicrophonePermission = true,
            isSelectedModelReady = true,
        )

        assertEquals(
            R.string.onboarding_status_accessibility_enabled,
            OnboardingActionLabel.forStep(
                step = OnboardingFlow.default().steps.first { it.id == OnboardingStepId.InteractionMode },
                status = status,
            ),
        )
        assertEquals(
            R.string.onboarding_status_microphone_allowed,
            OnboardingActionLabel.forStep(
                step = OnboardingFlow.default().steps.first { it.id == OnboardingStepId.Microphone },
                status = status,
            ),
        )
        assertEquals(
            R.string.onboarding_status_model_ready,
            OnboardingActionLabel.forStep(
                step = OnboardingFlow.default().steps.first { it.id == OnboardingStepId.OfflineModel },
                status = status,
            ),
        )
    }

    @Test
    fun setupStepsBlockContinueUntilRequiredTaskIsComplete() {
        val flow = OnboardingFlow.default()
        val missingAll = OnboardingPermissionStatus(
            isAccessibilityEnabled = false,
            hasMicrophonePermission = false,
            isSelectedModelReady = false,
        )
        val completeAll = OnboardingPermissionStatus(
            isAccessibilityEnabled = true,
            hasMicrophonePermission = true,
            isSelectedModelReady = true,
        )

        assertFalse(flow.canContinueFrom(flow.indexOf(OnboardingStepId.InteractionMode), missingAll))
        assertFalse(flow.canContinueFrom(flow.indexOf(OnboardingStepId.Microphone), missingAll))
        // The model download is a "set up later" step by design: a
        // multi-hundred-MB fetch must never block finishing setup.
        assertTrue(flow.canContinueFrom(flow.indexOf(OnboardingStepId.OfflineModel), missingAll))
        assertTrue(flow.canContinueFrom(flow.indexOf(OnboardingStepId.InteractionMode), completeAll))
        assertTrue(flow.canContinueFrom(flow.indexOf(OnboardingStepId.Microphone), completeAll))
        assertTrue(flow.canContinueFrom(flow.indexOf(OnboardingStepId.OfflineModel), completeAll))
    }

    @Test
    fun setupStepsExplainBlockedContinueReason() {
        val flow = OnboardingFlow.default()
        val status = OnboardingPermissionStatus(
            isAccessibilityEnabled = false,
            hasMicrophonePermission = false,
            isSelectedModelReady = false,
        )

        assertEquals(R.string.onboarding_block_accessibility, flow.blockedReason(flow.indexOf(OnboardingStepId.InteractionMode), status))
        assertEquals(R.string.onboarding_block_microphone, flow.blockedReason(flow.indexOf(OnboardingStepId.Microphone), status))
        // The model step never blocks; it guides to Models instead.
        assertNull(flow.blockedReason(flow.indexOf(OnboardingStepId.OfflineModel), status))
    }

}
