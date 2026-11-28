package dk.schulz.quiettype.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dk.schulz.quiettype.R
import dk.schulz.quiettype.onboarding.OnboardingAction
import dk.schulz.quiettype.onboarding.OnboardingActionLabel
import dk.schulz.quiettype.onboarding.OnboardingPermissionStatus
import dk.schulz.quiettype.onboarding.OnboardingStep

@Composable
internal fun QuietTypeOnboardingScreen(
    step: OnboardingStep,
    currentStep: Int,
    totalSteps: Int,
    permissionStatus: OnboardingPermissionStatus,
    canContinue: Boolean,
    blockedReason: Int?,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onStepAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LinearProgressIndicator(
            progress = { (currentStep + 1).toFloat() / totalSteps.toFloat() },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = stringResource(step.eyebrow),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = stringResource(step.title),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(step.body),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
            ),
        ) {
            Text(
                text = stringResource(onboardingHelpText(step)),
                modifier = Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (step.action != OnboardingAction.None) {
            Button(
                onClick = { onStepAction(step.action) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(OnboardingActionLabel.forStep(step, permissionStatus)))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onBack,
                enabled = currentStep > 0,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.onboarding_back))
            }
            Button(
                onClick = onNext,
                enabled = canContinue,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(step.primaryAction))
            }
        }
        if (!canContinue && blockedReason != null) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(blockedReason),
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

private fun onboardingHelpText(step: OnboardingStep): Int = when (step.action) {
    OnboardingAction.OpenAccessibilitySettings -> R.string.onboarding_help_accessibility
    OnboardingAction.RequestMicrophonePermission -> R.string.onboarding_help_microphone
    OnboardingAction.OpenModels -> R.string.onboarding_help_models
    OnboardingAction.None -> R.string.onboarding_help_none
}
