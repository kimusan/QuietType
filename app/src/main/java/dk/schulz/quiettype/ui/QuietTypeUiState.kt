package dk.schulz.quiettype.ui

import dk.schulz.quiettype.dictation.DictationSessionState
import dk.schulz.quiettype.history.DictationHistoryEntry
import dk.schulz.quiettype.models.ModelCatalogState
import dk.schulz.quiettype.models.ModelDownloadConfirmation
import dk.schulz.quiettype.models.ModelDownloadProgress
import dk.schulz.quiettype.settings.AppSettings

/**
 * Everything the home screen renders, bundled so [QuietTypeApp] and
 * [QuietTypeHomeScreen] take two meaningful parameters instead of 24
 * positional ones.
 */
data class QuietTypeUiState(
    val appSettings: AppSettings = AppSettings.default(),
    val dictationState: DictationSessionState = DictationSessionState.idle(hasMicrophonePermission = false),
    val modelCatalogState: ModelCatalogState = ModelCatalogState.default(),
    val modelDownloadStatus: String? = null,
    val modelDownloadProgress: ModelDownloadProgress? = null,
    val modelStorageBytes: Long = 0L,
    val isModelDownloadActive: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val historyEntries: List<DictationHistoryEntry> = emptyList(),
    val pendingDownload: ModelDownloadConfirmation? = null,
)

/** User intents from the home screen back to the host activity. */
class QuietTypeUiEvents(
    val onSettingsChange: (AppSettings) -> Unit = {},
    val onOpenAccessibilitySettings: () -> Unit = {},
    val onOpenImeSettings: () -> Unit = {},
    val onRequestMicrophonePermission: () -> Unit = {},
    val onRequestNotificationPermission: () -> Unit = {},
    val onStartRecordingShell: () -> Unit = {},
    val onStopRecordingShell: () -> Unit = {},
    val onSelectModel: (String) -> Unit = {},
    val onSelectLanguageProfile: (String) -> Unit = {},
    val onDownloadModel: (String) -> Unit = {},
    val onCancelModelDownload: () -> Unit = {},
    val onDeleteModel: (String) -> Unit = {},
    val onSelectCorrectionModel: (String) -> Unit = {},
    val onDeleteCorrectionModel: (String) -> Unit = {},
    val onConfirmPendingDownload: () -> Unit = {},
    val onCancelPendingDownload: () -> Unit = {},
    val onCopyHistoryEntry: (DictationHistoryEntry) -> Unit = {},
    val onDeleteHistoryEntry: (String) -> Unit = {},
    val onClearHistory: () -> Unit = {},
)
