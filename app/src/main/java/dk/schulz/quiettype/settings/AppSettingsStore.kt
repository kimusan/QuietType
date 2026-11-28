package dk.schulz.quiettype.settings

import android.content.Context
import android.content.SharedPreferences

class AppSettingsStore(
    context: Context,
) {
    private val preferences: SharedPreferences = context.getSharedPreferences(
        PreferencesName,
        Context.MODE_PRIVATE,
    )

    fun load(): AppSettings = cachedSettings ?: AppSettingsCodec.decode(
        mapOf(
            OnboardingComplete to preferences.getString(OnboardingComplete, null).orEmpty(),
            DictationInteractionKey to preferences.getString(DictationInteractionKey, null).orEmpty(),
            LocalDictationOnly to preferences.getString(LocalDictationOnly, null).orEmpty(),
            TranscriptHistoryEnabled to preferences.getString(TranscriptHistoryEnabled, null).orEmpty(),
            LiveSentenceInsertionEnabled to preferences.getString(LiveSentenceInsertionEnabled, null).orEmpty(),
            CorrectionModelEnabled to preferences.getString(CorrectionModelEnabled, null).orEmpty(),
            SelectedCorrectionModelId to preferences.getString(SelectedCorrectionModelId, null).orEmpty(),
            DownloadedCorrectionModelIds to preferences.getString(DownloadedCorrectionModelIds, null).orEmpty(),
            HideInSensitiveFields to preferences.getString(HideInSensitiveFields, null).orEmpty(),
            SelectedModelId to preferences.getString(SelectedModelId, null).orEmpty(),
            SelectedLanguageProfileId to preferences.getString(SelectedLanguageProfileId, null).orEmpty(),
            PreferredWhisperLanguage to preferences.getString(PreferredWhisperLanguage, null).orEmpty(),
            DownloadedModelIds to preferences.getString(DownloadedModelIds, null).orEmpty(),
            PreparedModelIds to preferences.getString(PreparedModelIds, null).orEmpty(),
            OverlayOffsetXDp to preferences.getString(OverlayOffsetXDp, null).orEmpty(),
            OverlayOffsetYDp to preferences.getString(OverlayOffsetYDp, null).orEmpty(),
            OverlayColorPresetKey to preferences.getString(OverlayColorPresetKey, null).orEmpty(),
            HiddenTargets to preferences.getString(HiddenTargets, null).orEmpty(),
        ).filterValues { it.isNotEmpty() },
    ).also { cachedSettings = it }

    fun save(settings: AppSettings) {
        preferences.edit().apply {
            AppSettingsCodec.encode(settings).forEach { (key, value) ->
                putString(key, value)
            }
        }.apply()
        cachedSettings = settings
    }

    companion object {
        // All AppSettingsStore instances share the same preferences file, so
        // the decoded-settings cache is process-wide: decode happens once and
        // save() refreshes it, instead of a 19-key decode on every
        // accessibility event or dictation start.
        @Volatile
        private var cachedSettings: AppSettings? = null

        /** Drops the cached settings (e.g., for tests or after external edits). */
        fun invalidateCache() {
            cachedSettings = null
        }

        private const val PreferencesName = "quiettype_settings"
        private const val OnboardingComplete = "onboardingComplete"
        private const val DictationInteractionKey = "dictationInteraction"
        private const val LocalDictationOnly = "localDictationOnly"
        private const val TranscriptHistoryEnabled = "transcriptHistoryEnabled"
        private const val LiveSentenceInsertionEnabled = "liveSentenceInsertionEnabled"
        private const val CorrectionModelEnabled = "correctionModelEnabled"
        private const val SelectedCorrectionModelId = "selectedCorrectionModelId"
        private const val DownloadedCorrectionModelIds = "downloadedCorrectionModelIds"
        private const val HideInSensitiveFields = "hideInSensitiveFields"
        private const val SelectedModelId = "selectedModelId"
        private const val SelectedLanguageProfileId = "selectedLanguageProfileId"
        private const val PreferredWhisperLanguage = "preferredWhisperLanguage"
        private const val DownloadedModelIds = "downloadedModelIds"
        private const val PreparedModelIds = "preparedModelIds"
        private const val OverlayOffsetXDp = "overlayOffsetXDp"
        private const val OverlayOffsetYDp = "overlayOffsetYDp"
        private const val OverlayColorPresetKey = "overlayColorPreset"
        private const val HiddenTargets = "hiddenTargets"
    }
}
