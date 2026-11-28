package dk.schulz.quiettype.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import dk.schulz.quiettype.dictation.DictationSessionState
import dk.schulz.quiettype.history.DictationHistoryEntry
import dk.schulz.quiettype.models.ModelCatalogState
import dk.schulz.quiettype.models.ModelDownloadProgress
import dk.schulz.quiettype.onboarding.OnboardingAction
import dk.schulz.quiettype.onboarding.OnboardingFlow
import dk.schulz.quiettype.onboarding.OnboardingPermissionStatus
import dk.schulz.quiettype.settings.AppSettings
import dk.schulz.quiettype.ui.screens.QuietTypeAboutScreen
import dk.schulz.quiettype.ui.screens.QuietTypeHistoryScreen
import dk.schulz.quiettype.ui.screens.QuietTypeModelsScreen
import dk.schulz.quiettype.ui.screens.QuietTypeOnboardingScreen
import dk.schulz.quiettype.ui.screens.QuietTypeSettingsScreen
import dk.schulz.quiettype.ui.theme.QuietTypeTheme

@Composable
fun QuietTypeApp(
    appSettings: AppSettings = AppSettings.default(),
    dictationState: DictationSessionState = DictationSessionState.idle(hasMicrophonePermission = false),
    modelCatalogState: ModelCatalogState = ModelCatalogState.default(),
    modelDownloadStatus: String? = null,
    modelDownloadProgress: ModelDownloadProgress? = null,
    isModelDownloadActive: Boolean = false,
    isAccessibilityEnabled: Boolean = false,
    historyEntries: List<DictationHistoryEntry> = emptyList(),
    onSettingsChange: (AppSettings) -> Unit = {},
    onOpenAccessibilitySettings: () -> Unit = {},
    onRequestMicrophonePermission: () -> Unit = {},
    onStartRecordingShell: () -> Unit = {},
    onStopRecordingShell: () -> Unit = {},
    onSelectModel: (String) -> Unit = {},
    onSelectLanguageProfile: (String) -> Unit = {},
    onDownloadModel: (String) -> Unit = {},
    onDeleteModel: (String) -> Unit = {},
    onSelectCorrectionModel: (String) -> Unit = {},
    onDeleteCorrectionModel: (String) -> Unit = {},
    onCopyHistoryEntry: (DictationHistoryEntry) -> Unit = {},
    onDeleteHistoryEntry: (String) -> Unit = {},
    onClearHistory: () -> Unit = {},
) {
    QuietTypeTheme {
        QuietTypeHomeScreen(
            appSettings = appSettings,
            dictationState = dictationState,
            modelCatalogState = modelCatalogState,
            modelDownloadStatus = modelDownloadStatus,
            modelDownloadProgress = modelDownloadProgress,
            isModelDownloadActive = isModelDownloadActive,
            isAccessibilityEnabled = isAccessibilityEnabled,
            historyEntries = historyEntries,
            onSettingsChange = onSettingsChange,
            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            onRequestMicrophonePermission = onRequestMicrophonePermission,
            onStartRecordingShell = onStartRecordingShell,
            onStopRecordingShell = onStopRecordingShell,
            onSelectModel = onSelectModel,
            onSelectLanguageProfile = onSelectLanguageProfile,
            onDownloadModel = onDownloadModel,
            onDeleteModel = onDeleteModel,
            onSelectCorrectionModel = onSelectCorrectionModel,
            onDeleteCorrectionModel = onDeleteCorrectionModel,
            onCopyHistoryEntry = onCopyHistoryEntry,
            onDeleteHistoryEntry = onDeleteHistoryEntry,
            onClearHistory = onClearHistory,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuietTypeHomeScreen(
    appSettings: AppSettings,
    dictationState: DictationSessionState,
    modelCatalogState: ModelCatalogState,
    modelDownloadStatus: String?,
    modelDownloadProgress: ModelDownloadProgress?,
    isModelDownloadActive: Boolean,
    isAccessibilityEnabled: Boolean,
    historyEntries: List<DictationHistoryEntry>,
    onSettingsChange: (AppSettings) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onRequestMicrophonePermission: () -> Unit,
    onStartRecordingShell: () -> Unit,
    onStopRecordingShell: () -> Unit,
    onSelectModel: (String) -> Unit,
    onSelectLanguageProfile: (String) -> Unit,
    onDownloadModel: (String) -> Unit,
    onDeleteModel: (String) -> Unit,
    onSelectCorrectionModel: (String) -> Unit,
    onDeleteCorrectionModel: (String) -> Unit,
    onCopyHistoryEntry: (DictationHistoryEntry) -> Unit,
    onDeleteHistoryEntry: (String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onboardingFlow = remember { OnboardingFlow.default() }
    var currentStep by rememberSaveable { mutableIntStateOf(0) }
    var selectedSection by rememberSaveable {
        mutableIntStateOf(if (appSettings.onboardingComplete) 1 else 0)
    }
    val onboardingPermissionStatus = OnboardingPermissionStatus(
        isAccessibilityEnabled = isAccessibilityEnabled,
        hasMicrophonePermission = dictationState.hasMicrophonePermission,
        isSelectedModelReady = modelCatalogState.isReadyForDictation,
    )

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
                    modelDownloadStatus = modelDownloadStatus,
                    modelDownloadProgress = modelDownloadProgress,
                    isModelDownloadActive = isModelDownloadActive,
                    onSelectModel = onSelectModel,
                    onSelectLanguageProfile = onSelectLanguageProfile,
                    onDownloadModel = onDownloadModel,
                    onDeleteModel = onDeleteModel,
                    onSelectCorrectionModel = onSelectCorrectionModel,
                    onDeleteCorrectionModel = onDeleteCorrectionModel,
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
                                    onSettingsChange(appSettings.completeOnboarding())
                                    selectedSection = 1
                                } else {
                                    currentStep = onboardingFlow.nextIndex(currentStep)
                                }
                            },
                            onStepAction = { action ->
                                when (action) {
                                    OnboardingAction.OpenAccessibilitySettings -> onOpenAccessibilitySettings()
                                    OnboardingAction.RequestMicrophonePermission -> onRequestMicrophonePermission()
                                    OnboardingAction.OpenModels -> selectedSection = 2
                                    OnboardingAction.None -> Unit
                                }
                            },
                        )

                        1 -> QuietTypeSettingsScreen(
                            appSettings = appSettings,
                            isAccessibilityEnabled = isAccessibilityEnabled,
                            dictationState = dictationState,
                            onSettingsChange = onSettingsChange,
                            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                            onRequestMicrophonePermission = onRequestMicrophonePermission,
                            onStartRecordingShell = onStartRecordingShell,
                            onStopRecordingShell = onStopRecordingShell,
                        )

                        3 -> QuietTypeHistoryScreen(
                            historyEntries = historyEntries,
                            historyEnabled = appSettings.transcriptHistoryEnabled,
                            onCopyHistoryEntry = onCopyHistoryEntry,
                            onDeleteHistoryEntry = onDeleteHistoryEntry,
                            onClearHistory = onClearHistory,
                            onEnableHistory = { onSettingsChange(appSettings.copy(transcriptHistoryEnabled = true)) },
                        )

                        else -> QuietTypeAboutScreen()
                    }
                }
            }
        }
    }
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
        QuietTypeHomeScreen(
            appSettings = AppSettings.default(),
            dictationState = DictationSessionState.idle(hasMicrophonePermission = false),
            modelCatalogState = ModelCatalogState.default(),
            modelDownloadStatus = null,
            modelDownloadProgress = null,
            isModelDownloadActive = false,
            isAccessibilityEnabled = false,
            historyEntries = emptyList(),
            onSettingsChange = {},
            onOpenAccessibilitySettings = {},
            onRequestMicrophonePermission = {},
            onStartRecordingShell = {},
            onStopRecordingShell = {},
            onSelectModel = {},
            onSelectLanguageProfile = {},
            onDownloadModel = {},
            onDeleteModel = {},
            onSelectCorrectionModel = {},
            onDeleteCorrectionModel = {},
            onCopyHistoryEntry = {},
            onDeleteHistoryEntry = {},
            onClearHistory = {},
        )
    }
}
