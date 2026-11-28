package dk.schulz.quiettype.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import android.content.ClipData
import android.content.ClipboardManager
import dk.schulz.quiettype.BuildConfig
import dk.schulz.quiettype.R
import dk.schulz.quiettype.accessibility.QuietTypeAccessibilityPresentation
import dk.schulz.quiettype.correction.CorrectionModelCatalog
import dk.schulz.quiettype.dictation.DictationBlockReason
import dk.schulz.quiettype.dictation.DictationSessionState
import dk.schulz.quiettype.dictation.SessionMetricsHistory
import dk.schulz.quiettype.history.DictationHistoryEntry
import dk.schulz.quiettype.models.LanguageProfile
import dk.schulz.quiettype.models.ModelCatalogState
import dk.schulz.quiettype.models.ModelDownloadProgress
import dk.schulz.quiettype.models.ModelRuntimeKind
import dk.schulz.quiettype.models.VoiceModel
import dk.schulz.quiettype.onboarding.OnboardingAction
import dk.schulz.quiettype.onboarding.OnboardingActionLabel
import dk.schulz.quiettype.onboarding.OnboardingFlow
import dk.schulz.quiettype.onboarding.OnboardingPermissionStatus
import dk.schulz.quiettype.onboarding.OnboardingStep
import dk.schulz.quiettype.settings.AppSettings
import dk.schulz.quiettype.settings.DictationInteraction
import dk.schulz.quiettype.settings.OverlayColorPreset
import dk.schulz.quiettype.settings.WhisperPreferredLanguage
import dk.schulz.quiettype.ui.theme.QuietTypeTheme
import java.text.DateFormat
import java.util.Date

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

                        1 -> QuietTypeSettingsPreview(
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

@Composable
private fun QuietTypeOnboardingScreen(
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

@Composable
private fun QuietTypeSettingsPreview(
    appSettings: AppSettings,
    isAccessibilityEnabled: Boolean,
    dictationState: DictationSessionState,
    onSettingsChange: (AppSettings) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onRequestMicrophonePermission: () -> Unit,
    onStartRecordingShell: () -> Unit,
    onStopRecordingShell: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_preview),
            style = MaterialTheme.typography.headlineMedium,
        )
        SettingSwitchCard(
            title = stringResource(R.string.settings_tap_to_toggle_title),
            body = stringResource(R.string.settings_tap_to_toggle_body),
            checked = appSettings.dictationInteraction == DictationInteraction.TapToToggle,
            onCheckedChange = { enabled ->
                onSettingsChange(
                    appSettings.withDictationInteraction(
                        if (enabled) DictationInteraction.TapToToggle else DictationInteraction.HoldToTalk,
                    ),
                )
            },
        )
        SettingSwitchCard(
            title = stringResource(R.string.settings_live_insertion_title),
            body = stringResource(R.string.settings_live_insertion_body),
            checked = appSettings.liveSentenceInsertionEnabled,
            onCheckedChange = { enabled ->
                onSettingsChange(appSettings.copy(liveSentenceInsertionEnabled = enabled))
            },
        )
        val selectedVoiceModel = ModelCatalogState.default().catalog.modelById(appSettings.selectedModelId)
        if (selectedVoiceModel?.runtime?.kind == ModelRuntimeKind.SherpaOnnxOfflineWhisper) {
            SettingsSectionCard(title = stringResource(R.string.settings_whisper_language_title)) {
                Text(
                    text = stringResource(R.string.settings_whisper_language_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WhisperPreferredLanguage.entries.forEach { language ->
                        FilterChip(
                            selected = appSettings.preferredWhisperLanguage == language,
                            onClick = {
                                onSettingsChange(appSettings.copy(preferredWhisperLanguage = language))
                            },
                            label = { Text(language.displayName) },
                        )
                    }
                }
            }
        }
        SettingsSectionCard(title = stringResource(R.string.settings_fix_model_title)) {
            SettingSwitchRow(
                title = stringResource(R.string.settings_fix_model_use_title),
                body = stringResource(R.string.settings_fix_model_use_body),
                checked = appSettings.correctionModelEnabled,
                onCheckedChange = { enabled ->
                    onSettingsChange(appSettings.copy(correctionModelEnabled = enabled))
                },
            )
            val selectedCorrectionModel = CorrectionModelCatalog.default().modelById(appSettings.selectedCorrectionModelId)
            Text(
                text = selectedCorrectionModel?.let { stringResource(R.string.settings_selected_model, it.name) }
                    ?: stringResource(R.string.settings_selected_fast_cleanup),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.settings_fix_model_manage_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SettingSwitchCard(
            title = stringResource(R.string.settings_history_title),
            body = stringResource(R.string.settings_history_body),
            checked = appSettings.transcriptHistoryEnabled,
            onCheckedChange = { enabled ->
                onSettingsChange(appSettings.copy(transcriptHistoryEnabled = enabled))
            },
        )
        SettingSwitchCard(
            title = stringResource(R.string.settings_local_dictation_title),
            body = stringResource(R.string.settings_local_dictation_body),
            checked = appSettings.localDictationOnly,
            onCheckedChange = { enabled ->
                onSettingsChange(appSettings.copy(localDictationOnly = enabled))
            },
        )

        SettingsSectionCard(title = stringResource(R.string.settings_overlay_color_title)) {
            Text(
                text = stringResource(R.string.settings_overlay_color_body),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OverlayColorPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = appSettings.overlayColorPreset == preset,
                        onClick = { onSettingsChange(appSettings.copy(overlayColorPreset = preset)) },
                        label = { Text(preset.displayName) },
                    )
                }
            }
        }

        SettingsSectionCard(title = stringResource(R.string.settings_hidden_targets_title)) {
            Text(
                text = stringResource(R.string.settings_hidden_targets_body),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (appSettings.hiddenTargets.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_hidden_targets_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                appSettings.hiddenTargets.forEach { target ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = target.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.settings_hidden_target_scope, target.scope.label),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onSettingsChange(
                                    appSettings.copy(hiddenTargets = appSettings.hiddenTargets - target),
                                )
                            },
                        ) {
                            Text(stringResource(R.string.remove))
                        }
                    }
                }
            }
        }


        SettingsSectionCard(title = stringResource(R.string.settings_overlay_test_title)) {
            Text(
                text = stringResource(QuietTypeAccessibilityPresentation.statusText(isAccessibilityEnabled)),
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(onClick = onOpenAccessibilitySettings, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(
                        if (isAccessibilityEnabled) R.string.settings_open_accessibility_settings
                        else R.string.settings_enable_accessibility_service,
                    ),
                )
            }
            if (!dictationState.hasMicrophonePermission) {
                OutlinedButton(onClick = onRequestMicrophonePermission, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.onboarding_action_allow_microphone))
                }
            }
            QuietTypeOverlayTestField(
                dictationState = dictationState,
                onStartRecordingShell = onStartRecordingShell,
                onStopRecordingShell = onStopRecordingShell,
            )
        }

        if (BuildConfig.DEBUG) {
            DebugSessionMetricsCard()
        }

    }
}

@Composable
private fun DebugSessionMetricsCard() {
    var lines by remember { mutableStateOf(SessionMetricsHistory.snapshot()) }
    var copied by remember { mutableStateOf(false) }
    val context = LocalContext.current
    SettingsSectionCard(title = stringResource(R.string.settings_session_metrics_title)) {
        Text(
            text = stringResource(R.string.settings_session_metrics_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (lines.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_session_metrics_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            lines.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                lines = SessionMetricsHistory.snapshot()
                copied = false
            }) {
                Text(stringResource(R.string.refresh))
            }
            OutlinedButton(
                onClick = {
                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
                        ClipData.newPlainText("QuietType session metrics", lines.joinToString("\n")),
                    )
                    copied = true
                },
                enabled = lines.isNotEmpty(),
            ) {
                Text(stringResource(if (copied) R.string.copied else R.string.copy))
            }
            OutlinedButton(onClick = {
                SessionMetricsHistory.clear()
                lines = emptyList()
                copied = false
            }) {
                Text(stringResource(R.string.clear))
            }
        }
    }
}

@Composable
private fun QuietTypeModelsScreen(
    appSettings: AppSettings,
    modelCatalogState: ModelCatalogState,
    modelDownloadStatus: String?,
    modelDownloadProgress: ModelDownloadProgress?,
    isModelDownloadActive: Boolean,
    onSelectModel: (String) -> Unit,
    onSelectLanguageProfile: (String) -> Unit,
    onDownloadModel: (String) -> Unit,
    onDeleteModel: (String) -> Unit,
    onSelectCorrectionModel: (String) -> Unit,
    onDeleteCorrectionModel: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var modelPendingDelete by remember { mutableStateOf<VoiceModel?>(null) }
    modelPendingDelete?.let { model ->
        AlertDialog(
            onDismissRequest = { modelPendingDelete = null },
            title = { Text(stringResource(R.string.models_delete_dialog_title)) },
            text = { Text(stringResource(R.string.models_delete_dialog_body, model.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        modelPendingDelete = null
                        onDeleteModel(model.id)
                    },
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { modelPendingDelete = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.models_local_title),
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            text = stringResource(R.string.models_local_body),
            style = MaterialTheme.typography.bodyLarge,
        )
        SettingsSectionCard(title = stringResource(R.string.models_language_profile_title)) {
            modelCatalogState.catalog.languageProfiles.forEach { profile ->
                val recommendedModel = profile.defaultModelId?.let { modelCatalogState.catalog.modelById(it) }
                val selected = profile.id == modelCatalogState.selectedLanguageProfile.id
                LanguageProfileRow(
                    profile = profile,
                    selected = selected,
                    recommendedModelName = recommendedModel?.name ?: stringResource(R.string.models_manual_selection),
                    installLabel = recommendedModel?.let { model ->
                        val downloaded = modelCatalogState.downloadedModelIds.contains(model.id)
                        val prepared = modelCatalogState.preparedModelIds.contains(model.id)
                        model.statusLabel(downloaded = downloaded, prepared = prepared, downloadable = model.isOfflineCapable)
                    } ?: stringResource(R.string.models_shows_full_list),
                    enabled = !isModelDownloadActive,
                    onSelect = { onSelectLanguageProfile(profile.id) },
                )
            }
        }
        modelDownloadStatus?.let { status ->
            StatusCard(
                title = stringResource(R.string.models_download_status_title),
                body = status,
            )
        }
        modelDownloadProgress?.let { progress ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val fraction = progress.fraction
                if (fraction != null) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Text(
                    text = progress.percent?.let { stringResource(R.string.models_download_progress_percent, it) }
                        ?: stringResource(R.string.models_download_progress_receiving),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        if (modelCatalogState.isCustomModelSelection) {
            Text(
                text = stringResource(R.string.models_custom_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                modelCatalogState.catalog.models.forEach { model ->
                    val selected = model.id == modelCatalogState.selectedModel.id
                    val downloaded = modelCatalogState.downloadedModelIds.contains(model.id)
                    val prepared = modelCatalogState.preparedModelIds.contains(model.id)
                    val downloadable = model.isOfflineCapable && model.runtime.requiredFiles.isNotEmpty()
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = model.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = model.description,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                text = stringResource(R.string.models_summary_line, model.engine, model.language, model.sizeMegabytes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (selected) StatusChip(stringResource(R.string.models_chip_selected))
                                StatusChip(model.statusLabel(downloaded = downloaded, prepared = prepared, downloadable = downloadable))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { onSelectModel(model.id) },
                                    enabled = !selected && !isModelDownloadActive,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(stringResource(if (selected) R.string.models_chip_selected else R.string.models_select))
                                }
                                if (downloaded) {
                                    OutlinedButton(
                                        onClick = { modelPendingDelete = model },
                                        enabled = !isModelDownloadActive,
                                        modifier = Modifier.weight(1f),
                                    ) { Text(stringResource(R.string.delete)) }
                                } else {
                                    Button(
                                        onClick = { onDownloadModel(model.id) },
                                        enabled = !isModelDownloadActive && downloadable,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            stringResource(
                                                when {
                                                    isModelDownloadActive -> R.string.models_busy
                                                    downloadable -> R.string.models_download
                                                    else -> R.string.models_unavailable
                                                },
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Text(
            text = stringResource(R.string.models_correction_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = stringResource(R.string.models_correction_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CorrectionModelCatalog.default().models.forEach { model ->
                val selected = appSettings.selectedCorrectionModelId == model.id
                val downloaded = appSettings.downloadedCorrectionModelIds.contains(model.id)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = model.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = model.description,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = stringResource(R.string.models_correction_summary_line, model.engine, model.sizeMegabytes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (selected) StatusChip(stringResource(R.string.models_chip_selected))
                            StatusChip(
                                stringResource(
                                    when {
                                        model.isDeterministic -> R.string.models_correction_built_in
                                        downloaded -> R.string.models_correction_downloaded
                                        model.isDownloadable -> R.string.models_correction_not_downloaded
                                        else -> R.string.models_correction_not_available
                                    },
                                ),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Button(
                                onClick = { onSelectCorrectionModel(model.id) },
                                enabled = !isModelDownloadActive && (!selected || !downloaded || model.isDeterministic),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    stringResource(
                                        when {
                                            model.isDeterministic && selected -> R.string.models_chip_selected
                                            model.isDeterministic -> R.string.models_correction_use
                                            selected && downloaded -> R.string.models_chip_selected
                                            model.isDownloadable -> R.string.models_correction_use_download
                                            else -> R.string.models_unavailable
                                        },
                                    ),
                                )
                            }
                            if (!model.isDeterministic && downloaded) {
                                OutlinedButton(
                                    onClick = { onDeleteCorrectionModel(model.id) },
                                    enabled = !isModelDownloadActive,
                                    modifier = Modifier.weight(1f),
                                ) { Text(stringResource(R.string.delete)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageProfileRow(
    profile: LanguageProfile,
    selected: Boolean,
    recommendedModelName: String,
    installLabel: String,
    enabled: Boolean,
    onSelect: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled && !selected) { onSelect() },
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = profile.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = profile.description,
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = stringResource(R.string.models_recommended_template, recommendedModelName),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = installLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected) {
                StatusChip(stringResource(R.string.models_chip_active))
            } else {
                OutlinedButton(
                    onClick = onSelect,
                    enabled = enabled,
                ) { Text(stringResource(R.string.models_use)) }
            }
        }
    }
}

@Composable
private fun StatusChip(label: String) {
    AssistChip(
        onClick = {},
        label = { Text(label) },
    )
}

@Composable
private fun VoiceModel.statusLabel(downloaded: Boolean, prepared: Boolean, downloadable: Boolean): String = stringResource(
    when {
        prepared -> R.string.model_status_prepared
        downloaded -> R.string.model_status_downloaded_pending
        !downloadable -> R.string.model_status_reference_only
        else -> R.string.model_status_not_downloaded
    },
)

@Composable
private fun StatusCard(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}


@Composable
private fun SettingsSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            content()
        }
    }
}

@Composable
private fun QuietTypeOverlayTestField(
    dictationState: DictationSessionState,
    onStartRecordingShell: () -> Unit,
    onStopRecordingShell: () -> Unit,
) {
    var testText by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(
        value = testText,
        onValueChange = { testText = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.test_field_label)) },
        placeholder = { Text(stringResource(R.string.test_field_placeholder)) },
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Button(
            onClick = onStartRecordingShell,
            enabled = dictationState.hasMicrophonePermission && !dictationState.isRecording,
            modifier = Modifier.weight(1f),
        ) {
            Text(stringResource(R.string.test_start))
        }
        OutlinedButton(
            onClick = onStopRecordingShell,
            enabled = dictationState.isRecording,
            modifier = Modifier.weight(1f),
        ) {
            Text(stringResource(R.string.test_stop))
        }
    }
    Text(
        text = microphoneStatusText(dictationState),
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun SettingSwitchRow(
    title: String,
    body: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onCheckedChange(!checked) },
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun SettingSwitchCard(
    title: String,
    body: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onCheckedChange(!checked) },
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
            )
        }
    }
}

@Composable
private fun microphoneStatusText(state: DictationSessionState): String = stringResource(
    when {
        state.isRecording -> R.string.mic_status_recording
        !state.hasMicrophonePermission && state.blockReason == DictationBlockReason.MicrophonePermissionMissing ->
            R.string.mic_status_permission_required
        !state.hasMicrophonePermission -> R.string.mic_status_not_granted
        else -> R.string.mic_status_idle
    },
)

@Composable
private fun QuietTypeHistoryScreen(
    historyEntries: List<DictationHistoryEntry>,
    historyEnabled: Boolean,
    onCopyHistoryEntry: (DictationHistoryEntry) -> Unit,
    onDeleteHistoryEntry: (String) -> Unit,
    onClearHistory: () -> Unit,
    onEnableHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.history_title),
            style = MaterialTheme.typography.headlineMedium,
        )
        SettingsSectionCard(title = stringResource(R.string.history_privacy_title)) {
            Text(
                text = stringResource(
                    if (historyEnabled) R.string.history_privacy_on else R.string.history_privacy_off,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (!historyEnabled) {
                Button(onClick = onEnableHistory, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.history_enable))
                }
            }
        }
        if (historyEntries.isEmpty()) {
            StatusCard(
                title = stringResource(R.string.history_empty_title),
                body = stringResource(
                    if (historyEnabled) R.string.history_empty_on else R.string.history_empty_off,
                ),
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                OutlinedButton(onClick = onClearHistory) { Text(stringResource(R.string.history_clear_all)) }
            }
            historyEntries.forEach { entry ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = formatHistoryTimestamp(entry.createdAtEpochMillis),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = entry.text,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onCopyHistoryEntry(entry) },
                                modifier = Modifier.weight(1f),
                            ) { Text(stringResource(R.string.copy)) }
                            OutlinedButton(
                                onClick = { onDeleteHistoryEntry(entry.id) },
                                modifier = Modifier.weight(1f),
                            ) { Text(stringResource(R.string.delete)) }
                        }
                    }
                }
            }
        }
    }
}

private fun formatHistoryTimestamp(epochMillis: Long): String = DateFormat.getDateTimeInstance(
    DateFormat.MEDIUM,
    DateFormat.SHORT,
).format(Date(epochMillis))

@Composable
private fun QuietTypeAboutScreen(modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SettingsSectionCard(title = stringResource(R.string.about_what_title)) {
            Text(
                text = stringResource(R.string.about_what_body),
                style = MaterialTheme.typography.bodyMedium,
            )
            AboutBullet(stringResource(R.string.about_bullet_show))
            AboutBullet(stringResource(R.string.about_bullet_local_asr))
            AboutBullet(stringResource(R.string.about_bullet_downloads))
        }

        SettingsSectionCard(title = stringResource(R.string.about_privacy_title)) {
            AboutBullet(stringResource(R.string.about_privacy_bullet_telemetry))
            AboutBullet(stringResource(R.string.about_privacy_bullet_foreground))
            AboutBullet(stringResource(R.string.about_privacy_bullet_storage))
        }

        SettingsSectionCard(title = stringResource(R.string.about_resources_title)) {
            AboutLink(
                icon = "⌂",
                label = stringResource(R.string.about_link_source),
                url = "https://github.com/kimusan/QuietType",
                onOpen = uriHandler::openUri,
            )
            AboutLink(
                icon = "🛡",
                label = stringResource(R.string.about_link_privacy),
                url = "https://github.com/kimusan/QuietType/blob/main/PRIVACY.md",
                onOpen = uriHandler::openUri,
            )
            AboutLink(
                icon = "⚖",
                label = stringResource(R.string.about_link_license),
                url = "https://github.com/kimusan/QuietType/blob/main/LICENSE",
                onOpen = uriHandler::openUri,
            )
            AboutLink(
                icon = "📄",
                label = stringResource(R.string.about_link_notices),
                url = "https://github.com/kimusan/QuietType/blob/main/THIRD_PARTY_NOTICES.md",
                onOpen = uriHandler::openUri,
            )
        }

        SettingsSectionCard(title = stringResource(R.string.about_version_title)) {
            Text(
                text = BuildConfig.VERSION_NAME,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.about_version_focus),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun AboutBullet(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(text = "•", style = MaterialTheme.typography.bodyMedium)
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun AboutLink(icon: String, label: String, url: String, onOpen: (String) -> Unit) {
    TextButton(onClick = { onOpen(url) }, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = icon, style = MaterialTheme.typography.titleMedium)
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelLarge)
                Text(url, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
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
