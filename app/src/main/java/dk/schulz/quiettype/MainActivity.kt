package dk.schulz.quiettype

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import dk.schulz.quiettype.R
import dk.schulz.quiettype.accessibility.QuietTypeAccessibilityService
import dk.schulz.quiettype.correction.CorrectionModel
import dk.schulz.quiettype.correction.CorrectionModelCatalog
import dk.schulz.quiettype.correction.toArtifactDescriptor
import dk.schulz.quiettype.dictation.DictationBlockReason
import dk.schulz.quiettype.dictation.DictationOrigin
import dk.schulz.quiettype.dictation.DictationSessionBus
import dk.schulz.quiettype.dictation.DictationSessionEvent
import dk.schulz.quiettype.dictation.DictationSessionState
import dk.schulz.quiettype.dictation.QuietTypeRecordingService
import dk.schulz.quiettype.dictation.RecognizerResidency
import dk.schulz.quiettype.dictation.applyEvent
import dk.schulz.quiettype.history.DictationHistoryEntry
import dk.schulz.quiettype.models.ModelCatalog
import dk.schulz.quiettype.models.ModelCatalogReducer
import dk.schulz.quiettype.models.ModelCatalogState
import dk.schulz.quiettype.models.ModelDownloadConfirmation
import dk.schulz.quiettype.models.ModelDownloadCoordinator
import dk.schulz.quiettype.models.ModelDownloadDecision
import dk.schulz.quiettype.models.ModelDownloadOutcome
import dk.schulz.quiettype.models.ModelStorageMeter
import dk.schulz.quiettype.models.ModelDownloadPolicy
import dk.schulz.quiettype.models.ModelDownloadProgress
import dk.schulz.quiettype.models.ModelInstallState
import dk.schulz.quiettype.models.toArtifactDescriptor
import dk.schulz.quiettype.settings.AppSettings
import dk.schulz.quiettype.ui.QuietTypeApp
import dk.schulz.quiettype.ui.QuietTypeUiEvents
import dk.schulz.quiettype.ui.QuietTypeUiState
import dk.schulz.quiettype.util.hasMicrophonePermission

class MainActivity : ComponentActivity() {
    private val graph: AppGraph get() = (application as QuietTypeApplication).graph
    private var appSettings by mutableStateOf(AppSettings.default())
    private var dictationState by mutableStateOf(
        DictationSessionState.idle(hasMicrophonePermission = false),
    )
    private var isAccessibilityEnabled by mutableStateOf(false)
    private var modelDownloadStatus by mutableStateOf<String?>(null)
    private var modelDownloadProgress by mutableStateOf<ModelDownloadProgress?>(null)
    private var activeModelDownloadId by mutableStateOf<String?>(null)
    private var modelStorageBytes by mutableStateOf(0L)
    private var historyEntries by mutableStateOf<List<DictationHistoryEntry>>(emptyList())
    private var pendingDownload by mutableStateOf<ModelDownloadConfirmation?>(null)
    // The download to start when the user confirms [pendingDownload]; never
    // part of UI state.
    private var pendingDownloadStarter: (() -> Unit)? = null
    private lateinit var downloadCoordinator: ModelDownloadCoordinator

    // The recording service owns the session state; the UI only applies the events
    // it publishes, so the on-screen state can never disagree with reality.
    private val sessionEventListener: (DictationSessionEvent) -> Unit = { event ->
        dictationState = dictationState.applyEvent(event)
    }

    private val microphonePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        dictationState = dictationState.copy(
            hasMicrophonePermission = granted,
            blockReason = if (granted) DictationBlockReason.None else dictationState.blockReason,
        )
    }

    // The dictation and accessibility notifications are functional (they show
    // when the mic is live), but on Android 13+ they are suppressed without
    // POST_NOTIFICATIONS. Denying is a valid choice; dictation itself works.
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching { notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val settingsStore = graph.settingsStore
        val historyStore = graph.historyStore
        appSettings = settingsStore.load()
        historyEntries = historyStore.load()
        cleanupPreparedModelArchives()
        refreshRuntimeStatus()
        refreshModelStorage()
        // Onboarding only runs once; installs that upgraded past Android 13
        // never see its notification-permission step, so ask here instead.
        if (appSettings.onboardingComplete) {
            requestNotificationPermissionIfNeeded()
        }
        DictationSessionBus.addListener(sessionEventListener)
        downloadCoordinator = ModelDownloadCoordinator(lifecycleScope)

        fun saveSettings(settings: AppSettings) {
            appSettings = settings
            settingsStore.save(settings)
        }

        setContent {
            QuietTypeApp(
                state = QuietTypeUiState(
                    appSettings = appSettings,
                    dictationState = dictationState,
                    modelCatalogState = modelCatalogState(),
                    modelDownloadStatus = modelDownloadStatus,
                    modelDownloadProgress = modelDownloadProgress,
                    modelStorageBytes = modelStorageBytes,
                    isModelDownloadActive = activeModelDownloadId != null,
                    isAccessibilityEnabled = isAccessibilityEnabled,
                    historyEntries = historyEntries,
                    pendingDownload = pendingDownload,
                ),
                events = QuietTypeUiEvents(
                    onSettingsChange = ::saveSettings,
                    onOpenAccessibilitySettings = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    onOpenImeSettings = {
                        startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                    },
                    onRequestMicrophonePermission = {
                        microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded,
                    onCancelModelDownload = ::cancelModelDownload,
                    onStartRecordingShell = ::startRecordingShell,
                    onStopRecordingShell = ::stopRecordingShell,
                    onSelectModel = { modelId ->
                        saveSettings(appSettings.copy(selectedModelId = modelId))
                    },
                    onSelectLanguageProfile = { profileId ->
                        modelCatalogState().catalog.profileById(profileId)?.let { profile ->
                            if (profile.isCustom || profile.defaultModelId == null) {
                                saveSettings(appSettings.copy(selectedLanguageProfileId = profile.id))
                                return@let
                            }
                            val updatedSettings = appSettings.copy(
                                selectedLanguageProfileId = profile.id,
                                selectedModelId = profile.defaultModelId,
                            )
                            saveSettings(updatedSettings)
                            if (
                                !updatedSettings.downloadedModelIds.contains(profile.defaultModelId) &&
                                !updatedSettings.preparedModelIds.contains(profile.defaultModelId)
                            ) {
                                requestModelDownload(
                                    modelId = profile.defaultModelId,
                                    onSettingsReady = ::saveSettings,
                                )
                            }
                        }
                    },
                    onDownloadModel = { modelId ->
                        requestModelDownload(
                            modelId = modelId,
                            onSettingsReady = ::saveSettings,
                        )
                    },
                    onSelectCorrectionModel = { modelId ->
                        val model = CorrectionModelCatalog.default().modelById(modelId) ?: return@QuietTypeUiEvents
                        val updated = appSettings.copy(
                            selectedCorrectionModelId = modelId,
                            correctionModelEnabled = true,
                        )
                        saveSettings(updated)
                        if (!model.isDeterministic && !updated.downloadedCorrectionModelIds.contains(modelId)) {
                            requestCorrectionModelDownload(
                                model = model,
                                onSettingsReady = ::saveSettings,
                            )
                        }
                    },
                    onDeleteCorrectionModel = { modelId ->
                        val model = CorrectionModelCatalog.default().modelById(modelId) ?: return@QuietTypeUiEvents
                        deleteCorrectionModel(model)
                        saveSettings(
                            appSettings.copy(
                                downloadedCorrectionModelIds = appSettings.downloadedCorrectionModelIds - modelId,
                                correctionModelEnabled = if (appSettings.selectedCorrectionModelId == modelId) false else appSettings.correctionModelEnabled,
                            ),
                        )
                        modelDownloadStatus = getString(R.string.model_deleted_correction_template, model.name)
                        modelDownloadProgress = null
                        refreshModelStorage()
                    },
                    onCopyHistoryEntry = { entry ->
                        copyHistoryEntry(entry)
                    },
                    onDeleteHistoryEntry = { entryId ->
                        historyStore.delete(entryId)
                        historyEntries = historyStore.load()
                    },
                    onClearHistory = {
                        historyStore.clear()
                        historyEntries = emptyList()
                    },
                    onDeleteModel = { modelId ->
                        // The resident recognizer (if any) may belong to the deleted
                        // model; its files are gone, so evict it from memory.
                        RecognizerResidency.shared.evictAll()
                        modelCatalogState().catalog.modelById(modelId)?.let { model ->
                            graph.modelInstaller.delete(model.toArtifactDescriptor())
                        }
                        modelDownloadStatus = getString(R.string.model_deleted_files_template, modelId)
                        modelDownloadProgress = null
                        refreshModelStorage()
                        val updated = ModelCatalogReducer.deleteModel(modelCatalogState(), modelId)
                        saveSettings(
                            appSettings.copy(
                                downloadedModelIds = updated.downloadedModelIds,
                                preparedModelIds = updated.preparedModelIds,
                            ),
                        )
                    },
                    onConfirmPendingDownload = {
                        pendingDownload?.let { confirmed ->
                            pendingDownload = null
                            val starter = pendingDownloadStarter
                            pendingDownloadStarter = null
                            starter?.invoke()
                        }
                    },
                    onCancelPendingDownload = {
                        pendingDownload = null
                        pendingDownloadStarter = null
                    },
                ),
            )
        }
    }

    override fun onResume() {
        super.onResume()
        refreshRuntimeStatus()
        historyEntries = graph.historyStore.load()
    }

    override fun onDestroy() {
        DictationSessionBus.removeListener(sessionEventListener)
        super.onDestroy()
    }

    private fun startRecordingShell() {
        if (!hasMicrophonePermission()) {
            dictationState = dictationState.copy(blockReason = DictationBlockReason.MicrophonePermissionMissing)
            microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        runCatching {
            ContextCompat.startForegroundService(
                this,
                QuietTypeRecordingService.startIntent(this, DictationOrigin.Shell),
            )
        }.onFailure { error ->
            dictationState = dictationState.copy(
                failureReason = getString(R.string.start_dictation_failed_template, error.message ?: error::class.java.simpleName),
            )
        }
    }

    private fun stopRecordingShell() {
        // Deliver the stop intent to onStartCommand so the service can finish its
        // final decode before stopping itself; stopService() would destroy it
        // mid-decode instead.
        runCatching { startService(QuietTypeRecordingService.stopIntent(this)) }
    }

    private fun copyHistoryEntry(entry: DictationHistoryEntry) {
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("QuietType dictation", entry.text))
        Toast.makeText(this, getString(R.string.history_entry_copied), Toast.LENGTH_SHORT).show()
    }

    private fun refreshRuntimeStatus() {
        val hasMic = hasMicrophonePermission()
        dictationState = dictationState.copy(hasMicrophonePermission = hasMic)
        isAccessibilityEnabled = isQuietTypeAccessibilityEnabled()
    }

    private fun isQuietTypeAccessibilityEnabled(): Boolean {
        val expected = ComponentName(this, QuietTypeAccessibilityService::class.java).flattenToString()
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ).orEmpty()
        return enabledServices.split(':').any { service ->
            service.equals(expected, ignoreCase = true)
        }
    }

    /**
     * Models prepared before archives were deleted right after extraction
     * still hold their multi-hundred-MB tarball next to the extracted runtime
     * files. Drop each prepared voice model's archive; the runtime files the
     * recognizer reads are untouched, and a model that is only downloaded
     * (no runtime files yet) keeps its archive.
     */
    private fun cleanupPreparedModelArchives() {
        val catalog = ModelCatalog.default()
        appSettings.preparedModelIds.forEach { modelId ->
            val model = catalog.modelById(modelId) ?: return@forEach
            if (model.runtime.requiredFiles.isEmpty()) return@forEach
            graph.modelInstaller.deletePreparedArchive(model.toArtifactDescriptor())
        }
    }

    private fun modelCatalogState(): ModelCatalogState = ModelCatalogState(
        selectedModelId = appSettings.selectedModelId,
        selectedLanguageProfileId = appSettings.selectedLanguageProfileId,
        downloadedModelIds = appSettings.downloadedModelIds,
        preparedModelIds = appSettings.preparedModelIds,
    )

    /**
     * Every download — explicit button or auto-started by a selection — is
     * confirmed first with its size, license, and source host, so no fetch
     * of tens or hundreds of MB starts implicitly.
     */
    private fun requestModelDownload(
        modelId: String,
        onSettingsReady: (AppSettings) -> Unit,
    ) {
        val model = modelCatalogState().catalog.modelById(modelId) ?: return
        pendingDownloadStarter = {
            startModelDownload(
                modelId = modelId,
                onSettingsReady = onSettingsReady,
            )
        }
        pendingDownload = ModelDownloadConfirmation.fromVoiceModel(
            model = model,
            isNetworkMetered = isActiveNetworkMetered(),
        )
    }

    private fun requestCorrectionModelDownload(
        model: CorrectionModel,
        onSettingsReady: (AppSettings) -> Unit,
    ) {
        val artifact = model.artifact ?: return
        pendingDownloadStarter = {
            startCorrectionModelDownload(
                model = model,
                onSettingsReady = onSettingsReady,
            )
        }
        pendingDownload = ModelDownloadConfirmation.from(
            modelId = model.id,
            name = model.name,
            sizeMegabytes = model.sizeMegabytes,
            license = model.license,
            artifactUrl = artifact.url,
            licenseUrl = artifact.licenseUrl,
            isNetworkMetered = isActiveNetworkMetered(),
        )
    }

    private fun isActiveNetworkMetered(): Boolean = runCatching {
        getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
    }.getOrDefault(false)

    // Real on-disk usage for the Models screen; recomputed after every
    // install/delete because extraction roughly doubles a model's footprint
    // and the catalog's compressed sizes are approximations.
    private fun refreshModelStorage() {
        modelStorageBytes = ModelStorageMeter.usedBytes(
            graph.modelRootDirectory,
            graph.correctionModelRootDirectory,
        )
    }

    private fun cancelModelDownload() {
        // The coordinator abandons the transfer at the next progress probe
        // and never delivers the outcome, so this must reset the UI state.
        if (!downloadCoordinator.cancelActiveDownload()) {
            return
        }
        activeModelDownloadId = null
        modelDownloadProgress = null
        modelDownloadStatus = getString(R.string.models_download_cancelled)
        refreshModelStorage()
    }

    private fun startCorrectionModelDownload(
        model: CorrectionModel,
        onSettingsReady: (AppSettings) -> Unit,
    ) {
        val descriptor = model.toArtifactDescriptor() ?: return
        val started = downloadCoordinator.download(
            descriptor = descriptor,
            installer = graph.correctionModelInstaller,
            onProgress = { progress ->
                modelDownloadProgress = progress
                modelDownloadStatus = progress.label(model.name)
            },
            onOutcome = { outcome ->
                activeModelDownloadId = null
                modelDownloadProgress = null
                refreshModelStorage()
                when (outcome) {
                    is ModelDownloadOutcome.Installed -> {
                        onSettingsReady(
                            appSettings.copy(
                                selectedCorrectionModelId = model.id,
                                downloadedCorrectionModelIds = appSettings.downloadedCorrectionModelIds + model.id,
                                correctionModelEnabled = true,
                            ),
                        )
                        modelDownloadStatus = getString(R.string.correction_model_verified_template, model.name)
                    }

                    ModelDownloadOutcome.ChecksumMismatch -> {
                        modelDownloadStatus = getString(R.string.checksum_mismatch_not_kept_template, model.name)
                    }

                    is ModelDownloadOutcome.InstallFailed -> {
                        modelDownloadStatus = getString(R.string.could_not_store_template, model.name, outcome.reason)
                    }

                    is ModelDownloadOutcome.Error -> {
                        modelDownloadStatus = getString(R.string.download_failed_template, model.name, outcome.message)
                    }
                }
            },
        )
        if (started) {
            activeModelDownloadId = model.id
            modelDownloadStatus = getString(R.string.download_starting_template, model.name)
            modelDownloadProgress = ModelDownloadProgress(
                modelId = model.id,
                bytesRead = 0L,
                totalBytes = model.sizeMegabytes.toLong() * 1024L * 1024L,
            )
        } else {
            modelDownloadStatus = getString(R.string.download_already_running)
            modelDownloadProgress = null
        }
    }

    private fun deleteCorrectionModel(model: CorrectionModel) {
        val downloadable = model.toArtifactDescriptor() ?: return
        graph.correctionModelInstaller.delete(downloadable)
    }

    private fun startModelDownload(
        modelId: String,
        onSettingsReady: (AppSettings) -> Unit,
    ) {
        val model = modelCatalogState().catalog.modelById(modelId) ?: return
        when (
            val decision = ModelDownloadPolicy.canDownload(
                model = model,
                localDictationOnly = appSettings.localDictationOnly,
                userInitiated = true,
                activeDownloadId = activeModelDownloadId,
            )
        ) {
            ModelDownloadDecision.Allowed -> Unit
            is ModelDownloadDecision.Blocked -> {
                modelDownloadStatus = decision.reason
                modelDownloadProgress = null
                return
            }
        }
        val started = downloadCoordinator.download(
            descriptor = model.toArtifactDescriptor(),
            installer = graph.modelInstaller,
            onProgress = { progress ->
                modelDownloadProgress = progress
                modelDownloadStatus = progress.label(model.name)
            },
            onOutcome = { outcome ->
                activeModelDownloadId = null
                modelDownloadProgress = null
                refreshModelStorage()
                when (outcome) {
                    is ModelDownloadOutcome.Installed -> {
                        // A reinstalled model replaces the runtime files a
                        // resident recognizer may still be using; evict it.
                        RecognizerResidency.shared.evictAll()
                        val currentState = modelCatalogState()
                        val downloaded = ModelCatalogReducer.markDownloaded(currentState, modelId)
                        val updated = if (outcome.installState == ModelInstallState.PreparedForDictation) {
                            ModelCatalogReducer.markPrepared(downloaded, modelId)
                        } else {
                            downloaded
                        }
                        modelDownloadStatus = if (outcome.installState == ModelInstallState.PreparedForDictation) {
                            getString(R.string.model_verified_prepared_template, model.name)
                        } else {
                            getString(R.string.model_verified_stored_template, model.name)
                        }
                        onSettingsReady(
                            appSettings.copy(
                                downloadedModelIds = updated.downloadedModelIds,
                                preparedModelIds = updated.preparedModelIds,
                            ),
                        )
                    }

                    ModelDownloadOutcome.ChecksumMismatch -> {
                        modelDownloadStatus = getString(R.string.checksum_mismatch_not_marked_template, model.name)
                    }

                    is ModelDownloadOutcome.InstallFailed -> {
                        modelDownloadStatus = getString(R.string.could_not_prepare_template, model.name, outcome.reason)
                    }

                    is ModelDownloadOutcome.Error -> {
                        modelDownloadStatus = getString(R.string.download_failed_template, model.name, outcome.message)
                    }
                }
            },
        )
        if (started) {
            activeModelDownloadId = model.id
            modelDownloadStatus = getString(R.string.download_starting_template, model.name)
            modelDownloadProgress = ModelDownloadProgress(
                modelId = model.id,
                bytesRead = 0L,
                totalBytes = model.sizeMegabytes.toLong() * 1024L * 1024L,
            )
        } else {
            modelDownloadStatus = getString(R.string.download_already_running)
            modelDownloadProgress = null
        }
    }
}
