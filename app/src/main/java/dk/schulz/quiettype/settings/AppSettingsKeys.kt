package dk.schulz.quiettype.settings

/**
 * Single source of truth for the persisted-settings key names. Shared by
 * [AppSettingsStore] (reads) and [AppSettingsCodec] (encode/decode) so the
 * two can never drift apart.
 */
internal object AppSettingsKeys {
    const val PreferencesName = "quiettype_settings"
    const val OnboardingComplete = "onboardingComplete"
    const val DictationInteraction = "dictationInteraction"
    const val LocalDictationOnly = "localDictationOnly"
    const val TranscriptHistoryEnabled = "transcriptHistoryEnabled"
    const val LiveSentenceInsertionEnabled = "liveSentenceInsertionEnabled"
    const val SilenceAutoStopEnabled = "silenceAutoStopEnabled"
    const val CorrectionModelEnabled = "correctionModelEnabled"
    const val SelectedCorrectionModelId = "selectedCorrectionModelId"
    const val DownloadedCorrectionModelIds = "downloadedCorrectionModelIds"
    const val HideInSensitiveFields = "hideInSensitiveFields"
    const val SelectedModelId = "selectedModelId"
    const val SelectedLanguageProfileId = "selectedLanguageProfileId"
    const val PreferredWhisperLanguage = "preferredWhisperLanguage"
    const val DownloadedModelIds = "downloadedModelIds"
    const val PreparedModelIds = "preparedModelIds"
    const val OverlayOffsetXDp = "overlayOffsetXDp"
    const val OverlayOffsetYDp = "overlayOffsetYDp"
    const val OverlayColorPreset = "overlayColorPreset"
    const val OverlayCollapsed = "overlayCollapsed"
    const val HiddenTargets = "hiddenTargets"
    const val AppProfileOverrides = "appProfileOverrides"
}
