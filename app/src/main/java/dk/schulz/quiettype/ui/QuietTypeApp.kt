package dk.schulz.quiettype.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dk.schulz.quiettype.R
import dk.schulz.quiettype.models.ModelDownloadConfirmation
import dk.schulz.quiettype.onboarding.OnboardingAction
import dk.schulz.quiettype.onboarding.OnboardingFlow
import dk.schulz.quiettype.onboarding.OnboardingPermissionStatus
import dk.schulz.quiettype.ui.screens.QuietTypeAboutScreen
import dk.schulz.quiettype.ui.screens.QuietTypeHistoryScreen
import dk.schulz.quiettype.ui.screens.QuietTypeModelsScreen
import dk.schulz.quiettype.ui.screens.QuietTypeOnboardingScreen
import dk.schulz.quiettype.ui.screens.QuietTypeSettingsScreen
import dk.schulz.quiettype.ui.theme.QuietTypeTheme

@Composable
fun QuietTypeApp(
    state: QuietTypeUiState = QuietTypeUiState(),
    events: QuietTypeUiEvents = QuietTypeUiEvents(),
) {
    QuietTypeTheme {
        QuietTypeHomeScreen(state = state, events = events)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuietTypeHomeScreen(
    state: QuietTypeUiState,
    events: QuietTypeUiEvents,
    modifier: Modifier = Modifier,
) {
    val appSettings = state.appSettings
    val dictationState = state.dictationState
    val modelCatalogState = state.modelCatalogState
    val onboardingFlow = remember { OnboardingFlow.default() }
    var currentStep by rememberSaveable { mutableIntStateOf(0) }
    var selectedSection by rememberSaveable {
        mutableIntStateOf(if (appSettings.onboardingComplete) 1 else 0)
    }
    val onboardingPermissionStatus = OnboardingPermissionStatus(
        isAccessibilityEnabled = state.isAccessibilityEnabled,
        hasMicrophonePermission = dictationState.hasMicrophonePermission,
        isSelectedModelReady = modelCatalogState.isReadyForDictation,
    )

    // Rendered above every section so downloads that auto-start from a
    // profile switch confirm no matter which tab is showing.
    state.pendingDownload?.let { pending ->
        ModelDownloadConfirmationDialog(
            confirmation = pending,
            onConfirm = events.onConfirmPendingDownload,
            onDismiss = events.onCancelPendingDownload,
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.app_name)) })
        },
        bottomBar = {
            SectionNavigationBar(
                selectedSection = selectedSection,
                onSelectedSectionChange = { selectedSection = it },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (selectedSection == 2) {
                QuietTypeModelsScreen(
                    appSettings = appSettings,
                    modelCatalogState = modelCatalogState,
                    modelDownloadStatus = state.modelDownloadStatus,
                    modelDownloadProgress = state.modelDownloadProgress,
                    modelStorageBytes = state.modelStorageBytes,
                    isModelDownloadActive = state.isModelDownloadActive,
                    onSelectModel = events.onSelectModel,
                    onSelectLanguageProfile = events.onSelectLanguageProfile,
                    onDownloadModel = events.onDownloadModel,
                    onCancelModelDownload = events.onCancelModelDownload,
                    onDeleteModel = events.onDeleteModel,
                    onSelectCorrectionModel = events.onSelectCorrectionModel,
                    onDeleteCorrectionModel = events.onDeleteCorrectionModel,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    when (selectedSection) {
                        0 -> QuietTypeOnboardingScreen(
                            step = onboardingFlow.currentStep(currentStep),
                            currentStep = currentStep,
                            totalSteps = onboardingFlow.totalSteps,
                            permissionStatus = onboardingPermissionStatus,
                            canContinue = onboardingFlow.canContinueFrom(currentStep, onboardingPermissionStatus),
                            blockedReason = onboardingFlow.blockedReason(currentStep, onboardingPermissionStatus),
                            onBack = { currentStep = onboardingFlow.previousIndex(currentStep) },
                            onNext = {
                                if (currentStep == onboardingFlow.lastStepIndex) {
                                    // Functional notifications (mic-live indicators)
                                    // need POST_NOTIFICATIONS on Android 13+.
                                    events.onRequestNotificationPermission()
                                    events.onSettingsChange(appSettings.completeOnboarding())
                                    selectedSection = 1
                                } else {
                                    currentStep = onboardingFlow.nextIndex(currentStep)
                                }
                            },
                            onStepAction = { action ->
                                when (action) {
                                    OnboardingAction.OpenAccessibilitySettings -> events.onOpenAccessibilitySettings()
                                    OnboardingAction.RequestMicrophonePermission -> events.onRequestMicrophonePermission()
                                    OnboardingAction.OpenModels -> selectedSection = 2
                                    OnboardingAction.None -> Unit
                                }
                            },
                        )

                        1 -> QuietTypeSettingsScreen(
                            appSettings = appSettings,
                            isAccessibilityEnabled = state.isAccessibilityEnabled,
                            dictationState = dictationState,
                            onSettingsChange = events.onSettingsChange,
                            onOpenAccessibilitySettings = events.onOpenAccessibilitySettings,
                            onOpenImeSettings = events.onOpenImeSettings,
                            onRequestMicrophonePermission = events.onRequestMicrophonePermission,
                            onStartRecordingShell = events.onStartRecordingShell,
                            onStopRecordingShell = events.onStopRecordingShell,
                        )

                        3 -> QuietTypeHistoryScreen(
                            historyEntries = state.historyEntries,
                            historyEnabled = appSettings.transcriptHistoryEnabled,
                            onCopyHistoryEntry = events.onCopyHistoryEntry,
                            onDeleteHistoryEntry = events.onDeleteHistoryEntry,
                            onClearHistory = events.onClearHistory,
                            onEnableHistory = {
                                events.onSettingsChange(appSettings.copy(transcriptHistoryEnabled = true))
                            },
                        )

                        else -> QuietTypeAboutScreen()
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelDownloadConfirmationDialog(
    confirmation: ModelDownloadConfirmation,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.models_download_confirm_title, confirmation.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(
                        R.string.models_download_confirm_body,
                        confirmation.sizeMegabytes,
                        confirmation.downloadHost,
                        confirmation.license,
                    ),
                )
                if (confirmation.isNetworkMetered) {
                    Text(
                        text = stringResource(R.string.models_download_confirm_metered),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.models_download_confirm_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun SectionNavigationBar(
    selectedSection: Int,
    onSelectedSectionChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationBar(modifier = modifier.fillMaxWidth()) {
        listOf(
            R.string.nav_setup,
            R.string.nav_settings,
            R.string.nav_models,
            R.string.nav_history,
            R.string.nav_about,
        ).forEachIndexed { index, labelRes ->
            NavigationBarItem(
                selected = selectedSection == index,
                onClick = { onSelectedSectionChange(index) },
                label = { Text(stringResource(labelRes)) },
                icon = { Text(sectionIcon(index)) },
            )
        }
    }
}

private fun sectionIcon(index: Int): String = when (index) {
    0 -> "①"
    1 -> "⚙"
    2 -> "↓"
    3 -> "↺"
    else -> "ℹ"
}

@Preview(showBackground = true)
@Composable
private fun QuietTypeHomeScreenPreview() {
    QuietTypeTheme(dynamicColor = false) {
        QuietTypeHomeScreen(state = QuietTypeUiState(), events = QuietTypeUiEvents())
    }
}
