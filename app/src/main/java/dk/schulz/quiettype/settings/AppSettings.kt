package dk.schulz.quiettype.settings

import dk.schulz.quiettype.accessibility.HiddenFieldTarget
import dk.schulz.quiettype.accessibility.HiddenFieldTargetScope
import dk.schulz.quiettype.accessibility.OverlayPlacementPolicy
import dk.schulz.quiettype.correction.CorrectionModelCatalog
import dk.schulz.quiettype.models.ModelCatalog

enum class DictationInteraction {
    HoldToTalk,
    TapToToggle,
}

enum class OverlayColorPreset(
    val displayName: String,
    val idleColor: Int,
    val listeningColor: Int,
    // Processing and fixing get fixed amber/indigo across presets: they must
    // stay distinguishable from idle and from each other even for
    // color-blind users (lightness differs, and the label text differs too).
    val processingColor: Int = 0xFFF9A825.toInt(),
    val fixingColor: Int = 0xFF4527A0.toInt(),
) {
    Teal("Teal", 0xFF00695C.toInt(), 0xFFC62828.toInt()),
    Purple("Purple", 0xFF6A1B9A.toInt(), 0xFFC62828.toInt()),
    Blue("Blue", 0xFF1565C0.toInt(), 0xFFC62828.toInt()),
    Orange("Orange", 0xFFEF6C00.toInt(), 0xFFC62828.toInt()),
    Pink("Pink", 0xFFC2185B.toInt(), 0xFFC62828.toInt()),
}

enum class WhisperPreferredLanguage(
    val displayName: String,
    val whisperCode: String,
) {
    Automatic("Automatic", ""),
    Danish("Danish", "da"),
    English("English", "en"),
    Spanish("Spanish", "es"),
    German("German", "de"),
}

data class AppSettings(
    val onboardingComplete: Boolean,
    val dictationInteraction: DictationInteraction,
    val localDictationOnly: Boolean,
    val transcriptHistoryEnabled: Boolean,
    val liveSentenceInsertionEnabled: Boolean,
    val silenceAutoStopEnabled: Boolean,
    val correctionModelEnabled: Boolean,
    val selectedCorrectionModelId: String,
    val downloadedCorrectionModelIds: Set<String>,
    val hideInSensitiveFields: Boolean,
    val selectedModelId: String,
    val selectedLanguageProfileId: String,
    val preferredWhisperLanguage: WhisperPreferredLanguage,
    val downloadedModelIds: Set<String>,
    val preparedModelIds: Set<String>,
    val overlayOffsetXDp: Int,
    val overlayOffsetYDp: Int,
    val overlayColorPreset: OverlayColorPreset,
    val overlayCollapsed: Boolean = false,
    val hiddenTargets: List<HiddenFieldTarget>,
    val appProfileOverrides: Map<String, String> = emptyMap(),
) {
    fun completeOnboarding(): AppSettings = copy(onboardingComplete = true)

    fun withDictationInteraction(interaction: DictationInteraction): AppSettings =
        copy(dictationInteraction = interaction)

    /** Assign a language profile default for one app (package name → profile id). */
    fun withAppProfileOverride(packageName: String, profileId: String): AppSettings =
        copy(appProfileOverrides = appProfileOverrides + (packageName to profileId))

    fun withoutAppProfileOverride(packageName: String): AppSettings =
        copy(appProfileOverrides = appProfileOverrides - packageName)

    companion object {
        fun default(): AppSettings = AppSettings(
            onboardingComplete = false,
            dictationInteraction = DictationInteraction.HoldToTalk,
            localDictationOnly = true,
            transcriptHistoryEnabled = false,
            liveSentenceInsertionEnabled = true,
            silenceAutoStopEnabled = true,
            correctionModelEnabled = false,
            selectedCorrectionModelId = CorrectionModelCatalog.default().defaultModel.id,
            downloadedCorrectionModelIds = emptySet(),
            hideInSensitiveFields = true,
            selectedModelId = ModelCatalog.default().defaultProfile.defaultModelId ?: ModelCatalog.default().recommended.id,
            selectedLanguageProfileId = ModelCatalog.default().defaultProfile.id,
            preferredWhisperLanguage = WhisperPreferredLanguage.Automatic,
            downloadedModelIds = emptySet(),
            preparedModelIds = emptySet(),
            overlayOffsetXDp = OverlayPlacementPolicy.DefaultPosition.xDp,
            overlayOffsetYDp = OverlayPlacementPolicy.DefaultPosition.yDp,
            overlayColorPreset = OverlayColorPreset.Teal,
            overlayCollapsed = false,
            hiddenTargets = emptyList(),
        )
    }
}

object AppSettingsCodec {
    fun encode(settings: AppSettings): Map<String, String> = mapOf(
        AppSettingsKeys.OnboardingComplete to settings.onboardingComplete.toString(),
        AppSettingsKeys.DictationInteraction to settings.dictationInteraction.name,
        AppSettingsKeys.LocalDictationOnly to settings.localDictationOnly.toString(),
        AppSettingsKeys.TranscriptHistoryEnabled to settings.transcriptHistoryEnabled.toString(),
        AppSettingsKeys.LiveSentenceInsertionEnabled to settings.liveSentenceInsertionEnabled.toString(),
        AppSettingsKeys.SilenceAutoStopEnabled to settings.silenceAutoStopEnabled.toString(),
        AppSettingsKeys.CorrectionModelEnabled to settings.correctionModelEnabled.toString(),
        AppSettingsKeys.SelectedCorrectionModelId to settings.selectedCorrectionModelId,
        AppSettingsKeys.DownloadedCorrectionModelIds to settings.downloadedCorrectionModelIds.sorted().joinToString(","),
        AppSettingsKeys.HideInSensitiveFields to settings.hideInSensitiveFields.toString(),
        AppSettingsKeys.SelectedModelId to settings.selectedModelId,
        AppSettingsKeys.SelectedLanguageProfileId to settings.selectedLanguageProfileId,
        AppSettingsKeys.PreferredWhisperLanguage to settings.preferredWhisperLanguage.name,
        AppSettingsKeys.DownloadedModelIds to settings.downloadedModelIds.sorted().joinToString(","),
        AppSettingsKeys.PreparedModelIds to settings.preparedModelIds.sorted().joinToString(","),
        AppSettingsKeys.OverlayOffsetXDp to settings.overlayOffsetXDp.toString(),
        AppSettingsKeys.OverlayOffsetYDp to settings.overlayOffsetYDp.toString(),
        AppSettingsKeys.OverlayColorPreset to settings.overlayColorPreset.name,
        AppSettingsKeys.OverlayCollapsed to settings.overlayCollapsed.toString(),
        AppSettingsKeys.HiddenTargets to encodeHiddenTargets(settings.hiddenTargets),
        AppSettingsKeys.AppProfileOverrides to encodeAppProfileOverrides(settings.appProfileOverrides),
    )

    fun decode(values: Map<String, String>): AppSettings {
        val defaults = AppSettings.default()
        return AppSettings(
            onboardingComplete = values[AppSettingsKeys.OnboardingComplete]?.toBooleanStrictOrNull()
                ?: defaults.onboardingComplete,
            dictationInteraction = values[AppSettingsKeys.DictationInteraction]?.let(::decodeInteraction)
                ?: defaults.dictationInteraction,
            localDictationOnly = values[AppSettingsKeys.LocalDictationOnly]?.toBooleanStrictOrNull()
                ?: defaults.localDictationOnly,
            transcriptHistoryEnabled = values[AppSettingsKeys.TranscriptHistoryEnabled]?.toBooleanStrictOrNull()
                ?: defaults.transcriptHistoryEnabled,
            liveSentenceInsertionEnabled = values[AppSettingsKeys.LiveSentenceInsertionEnabled]?.toBooleanStrictOrNull()
                ?: defaults.liveSentenceInsertionEnabled,
            silenceAutoStopEnabled = values[AppSettingsKeys.SilenceAutoStopEnabled]?.toBooleanStrictOrNull()
                ?: defaults.silenceAutoStopEnabled,
            correctionModelEnabled = values[AppSettingsKeys.CorrectionModelEnabled]?.toBooleanStrictOrNull()
                ?: defaults.correctionModelEnabled,
            selectedCorrectionModelId = values[AppSettingsKeys.SelectedCorrectionModelId]
                ?.takeIf { CorrectionModelCatalog.default().modelById(it) != null }
                ?: defaults.selectedCorrectionModelId,
            downloadedCorrectionModelIds = values[AppSettingsKeys.DownloadedCorrectionModelIds]?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.toSet()
                ?: defaults.downloadedCorrectionModelIds,
            hideInSensitiveFields = values[AppSettingsKeys.HideInSensitiveFields]?.toBooleanStrictOrNull()
                ?: defaults.hideInSensitiveFields,
            selectedModelId = values[AppSettingsKeys.SelectedModelId]?.takeIf { it.isNotBlank() }
                ?: defaults.selectedModelId,
            selectedLanguageProfileId = values[AppSettingsKeys.SelectedLanguageProfileId]?.takeIf { it.isNotBlank() }
                ?: defaults.selectedLanguageProfileId,
            preferredWhisperLanguage = values[AppSettingsKeys.PreferredWhisperLanguage]?.let(::decodeWhisperPreferredLanguage)
                ?: defaults.preferredWhisperLanguage,
            downloadedModelIds = values[AppSettingsKeys.DownloadedModelIds]?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.toSet()
                ?: defaults.downloadedModelIds,
            preparedModelIds = values[AppSettingsKeys.PreparedModelIds]?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.toSet()
                ?: defaults.preparedModelIds,
            overlayOffsetXDp = values[AppSettingsKeys.OverlayOffsetXDp]?.toIntOrNull()?.coerceAtLeast(0)
                ?: defaults.overlayOffsetXDp,
            overlayOffsetYDp = values[AppSettingsKeys.OverlayOffsetYDp]?.toIntOrNull()?.coerceAtLeast(0)
                ?: defaults.overlayOffsetYDp,
            overlayColorPreset = values[AppSettingsKeys.OverlayColorPreset]?.let(::decodeOverlayColorPreset)
                ?: defaults.overlayColorPreset,
            overlayCollapsed = values[AppSettingsKeys.OverlayCollapsed]?.toBooleanStrictOrNull()
                ?: defaults.overlayCollapsed,
            hiddenTargets = values[AppSettingsKeys.HiddenTargets]?.let(::decodeHiddenTargets)
                ?: defaults.hiddenTargets,
            appProfileOverrides = values[AppSettingsKeys.AppProfileOverrides]?.let(::decodeAppProfileOverrides)
                ?: defaults.appProfileOverrides,
        )
    }

    private fun decodeInteraction(value: String): DictationInteraction? =
        DictationInteraction.entries.firstOrNull { it.name == value }

    private fun decodeOverlayColorPreset(value: String): OverlayColorPreset? =
        OverlayColorPreset.entries.firstOrNull { it.name == value }

    private fun decodeWhisperPreferredLanguage(value: String): WhisperPreferredLanguage? =
        WhisperPreferredLanguage.entries.firstOrNull { it.name == value }

    private fun encodeHiddenTargets(targets: List<HiddenFieldTarget>): String = targets.joinToString("\n") { target ->
        listOf(
            target.scope.name,
            target.packageName,
            target.className.orEmpty(),
            target.viewIdResourceName.orEmpty(),
            target.label.orEmpty(),
        ).joinToString("|") { it.replace("|", " ").replace("\n", " ") }
    }

    private fun decodeHiddenTargets(value: String): List<HiddenFieldTarget> = value.lines()
        .mapNotNull { line ->
            val parts = line.split('|')
            if (parts.size < 2) return@mapNotNull null
            val scope = HiddenFieldTargetScope.entries.firstOrNull { it.name == parts[0] } ?: return@mapNotNull null
            val packageName = parts[1].takeIf { it.isNotBlank() } ?: return@mapNotNull null
            HiddenFieldTarget(
                scope = scope,
                packageName = packageName,
                className = parts.getOrNull(2)?.takeIf { it.isNotBlank() },
                viewIdResourceName = parts.getOrNull(3)?.takeIf { it.isNotBlank() },
                label = parts.getOrNull(4)?.takeIf { it.isNotBlank() },
            )
        }

    // Same line format as the hidden targets: "package|profileId" per line,
    // sorted by package so encoding is deterministic. Unknown profile ids are
    // kept — resolution (not decoding) decides whether an override applies.
    private fun encodeAppProfileOverrides(overrides: Map<String, String>): String =
        overrides.entries.sortedBy { it.key }.joinToString("\n") { (packageName, profileId) ->
            "$packageName|$profileId"
        }

    private fun decodeAppProfileOverrides(value: String): Map<String, String> = value.lines()
        .mapNotNull { line ->
            val parts = line.split('|')
            val packageName = parts.getOrNull(0)?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val profileId = parts.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            packageName to profileId
        }
        .toMap()

}
