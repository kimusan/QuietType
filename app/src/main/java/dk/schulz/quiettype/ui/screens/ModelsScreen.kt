package dk.schulz.quiettype.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dk.schulz.quiettype.R
import dk.schulz.quiettype.correction.CorrectionModelCatalog
import dk.schulz.quiettype.models.LanguageProfile
import dk.schulz.quiettype.models.ModelCatalogState
import dk.schulz.quiettype.models.ModelDownloadProgress
import dk.schulz.quiettype.models.VoiceModel
import dk.schulz.quiettype.settings.AppSettings
import dk.schulz.quiettype.ui.components.SettingsSectionCard
import dk.schulz.quiettype.ui.components.StatusCard
import dk.schulz.quiettype.ui.components.StatusChip

@Composable
internal fun QuietTypeModelsScreen(
    appSettings: AppSettings,
    modelCatalogState: ModelCatalogState,
    modelDownloadStatus: String?,
    modelDownloadProgress: ModelDownloadProgress?,
    modelStorageBytes: Long,
    isModelDownloadActive: Boolean,
    onSelectModel: (String) -> Unit,
    onSelectLanguageProfile: (String) -> Unit,
    onDownloadModel: (String) -> Unit,
    onCancelModelDownload: () -> Unit,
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
                val recommendedDownloaded = recommendedModel != null &&
                    modelCatalogState.downloadedModelIds.contains(recommendedModel.id)
                val recommendedPrepared = recommendedModel != null &&
                    modelCatalogState.preparedModelIds.contains(recommendedModel.id)
                val selected = profile.id == modelCatalogState.selectedLanguageProfile.id
                LanguageProfileRow(
                    profile = profile,
                    selected = selected,
                    recommendedModelName = recommendedModel?.name ?: stringResource(R.string.models_manual_selection),
                    installLabel = recommendedModel?.let { model ->
                        model.statusLabel(downloaded = recommendedDownloaded, prepared = recommendedPrepared, downloadable = model.isOfflineCapable)
                    } ?: stringResource(R.string.models_shows_full_list),
                    // The active profile's recommended model has no download
                    // affordance anywhere else: profile switches auto-start the
                    // download, but the fresh-install default is already
                    // selected, so no switch ever happens. Give the row its
                    // own explicit, user-initiated Download button.
                    showDownloadButton = selected &&
                        recommendedModel != null &&
                        !recommendedDownloaded &&
                        !recommendedPrepared &&
                        recommendedModel.isOfflineCapable &&
                        recommendedModel.runtime.requiredFiles.isNotEmpty(),
                    enabled = !isModelDownloadActive,
                    onSelect = { onSelectLanguageProfile(profile.id) },
                    onDownload = { recommendedModel?.let { onDownloadModel(it.id) } },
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
                    text = if (progress.preparing) {
                        stringResource(R.string.models_download_progress_preparing)
                    } else {
                        progress.percent?.let { stringResource(R.string.models_download_progress_percent, it) }
                            ?: stringResource(R.string.models_download_progress_receiving)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (isModelDownloadActive) {
                    TextButton(onClick = onCancelModelDownload) {
                        Text(stringResource(R.string.models_download_cancel))
                    }
                }
            }
        }
        if (modelStorageBytes > 0L) {
            // Real measured on-disk usage, not the catalog's compressed
            // archive approximations (extraction roughly doubles a model).
            StatusCard(
                title = stringResource(R.string.models_storage_title),
                body = stringResource(
                    R.string.models_storage_used_mb,
                    modelStorageBytes / (1024f * 1024f),
                ),
            )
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
                            Text(
                                text = stringResource(
                                    R.string.models_license_line,
                                    model.license,
                                    model.artifact.licenseUrl,
                                ),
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
                        model.artifact?.let { artifact ->
                            Text(
                                text = stringResource(R.string.models_license_line, model.license, artifact.licenseUrl),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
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
    showDownloadButton: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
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
                if (showDownloadButton) {
                    Button(
                        onClick = onDownload,
                        enabled = enabled,
                    ) { Text(stringResource(R.string.models_download)) }
                }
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
private fun VoiceModel.statusLabel(downloaded: Boolean, prepared: Boolean, downloadable: Boolean): String = stringResource(
    when {
        prepared -> R.string.model_status_prepared
        downloaded -> R.string.model_status_downloaded_pending
        !downloadable -> R.string.model_status_reference_only
        else -> R.string.model_status_not_downloaded
    },
)
