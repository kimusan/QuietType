package dk.schulz.quiettype.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dk.schulz.quiettype.BuildConfig
import dk.schulz.quiettype.R
import dk.schulz.quiettype.accessibility.QuietTypeAccessibilityPresentation
import dk.schulz.quiettype.correction.CorrectionModelCatalog
import dk.schulz.quiettype.dictation.DictationBlockReason
import dk.schulz.quiettype.dictation.DictationSessionState
import dk.schulz.quiettype.dictation.SessionMetricsHistory
import dk.schulz.quiettype.models.ModelCatalog
import dk.schulz.quiettype.models.ModelCatalogState
import dk.schulz.quiettype.models.ModelRuntimeKind
import dk.schulz.quiettype.settings.AppSettings
import dk.schulz.quiettype.settings.DictationInteraction
import dk.schulz.quiettype.settings.OverlayColorPreset
import dk.schulz.quiettype.settings.WhisperPreferredLanguage
import dk.schulz.quiettype.ui.components.SettingSwitchCard
import dk.schulz.quiettype.ui.components.SettingSwitchRow
import dk.schulz.quiettype.ui.components.SettingsSectionCard

@Composable
internal fun QuietTypeSettingsScreen(
    appSettings: AppSettings,
    isAccessibilityEnabled: Boolean,
    dictationState: DictationSessionState,
    onSettingsChange: (AppSettings) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenImeSettings: () -> Unit,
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
        if (appSettings.dictationInteraction == DictationInteraction.TapToToggle) {
            SettingSwitchCard(
                title = stringResource(R.string.settings_silence_auto_stop_title),
                body = stringResource(R.string.settings_silence_auto_stop_body),
                checked = appSettings.silenceAutoStopEnabled,
                onCheckedChange = { enabled ->
                    onSettingsChange(appSettings.copy(silenceAutoStopEnabled = enabled))
                },
            )
        }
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

        SettingSwitchCard(
            title = stringResource(R.string.settings_overlay_collapsed_title),
            body = stringResource(R.string.settings_overlay_collapsed_body),
            checked = appSettings.overlayCollapsed,
            onCheckedChange = { collapsed ->
                onSettingsChange(appSettings.copy(overlayCollapsed = collapsed))
            },
        )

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

        AppProfileOverridesSection(
            appSettings = appSettings,
            onSettingsChange = onSettingsChange,
        )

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
            OutlinedButton(onClick = onOpenImeSettings, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.settings_enable_ime))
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
private fun microphoneStatusText(state: DictationSessionState): String = stringResource(
    when {
        state.isRecording -> R.string.mic_status_recording
        !state.hasMicrophonePermission && state.blockReason == DictationBlockReason.MicrophonePermissionMissing ->
            R.string.mic_status_permission_required
        !state.hasMicrophonePermission -> R.string.mic_status_not_granted
        else -> R.string.mic_status_idle
    },
)
