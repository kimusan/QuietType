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

enum class OverlayColorPreset(val displayName: String, val idleColor: Int, val listeningColor: Int) {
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
    val hiddenTargets: List<HiddenFieldTarget>,
) {
    fun completeOnboarding(): AppSettings = copy(onboardingComplete = true)

    fun withDictationInteraction(interaction: DictationInteraction): AppSettings =
        copy(dictationInteraction = interaction)

    companion object {
        fun default(): AppSettings = AppSettings(
            onboardingComplete = false,
            dictationInteraction = DictationInteraction.HoldToTalk,
            localDictationOnly = true,
            transcriptHistoryEnabled = false,
            liveSentenceInsertionEnabled = true,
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
            hiddenTargets = emptyList(),
        )
    }
}

object AppSettingsCodec {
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

    fun encode(settings: AppSettings): Map<String, String> = mapOf(
        OnboardingComplete to settings.onboardingComplete.toString(),
        DictationInteractionKey to settings.dictationInteraction.name,
        LocalDictationOnly to settings.localDictationOnly.toString(),
        TranscriptHistoryEnabled to settings.transcriptHistoryEnabled.toString(),
        LiveSentenceInsertionEnabled to settings.liveSentenceInsertionEnabled.toString(),
        CorrectionModelEnabled to settings.correctionModelEnabled.toString(),
        SelectedCorrectionModelId to settings.selectedCorrectionModelId,
        DownloadedCorrectionModelIds to settings.downloadedCorrectionModelIds.sorted().joinToString(","),
        HideInSensitiveFields to settings.hideInSensitiveFields.toString(),
        SelectedModelId to settings.selectedModelId,
        SelectedLanguageProfileId to settings.selectedLanguageProfileId,
        PreferredWhisperLanguage to settings.preferredWhisperLanguage.name,
        DownloadedModelIds to settings.downloadedModelIds.sorted().joinToString(","),
        PreparedModelIds to settings.preparedModelIds.sorted().joinToString(","),
        OverlayOffsetXDp to settings.overlayOffsetXDp.toString(),
        OverlayOffsetYDp to settings.overlayOffsetYDp.toString(),
        OverlayColorPresetKey to settings.overlayColorPreset.name,
        HiddenTargets to encodeHiddenTargets(settings.hiddenTargets),
    )

    fun decode(values: Map<String, String>): AppSettings {
        val defaults = AppSettings.default()
        return AppSettings(
            onboardingComplete = values[OnboardingComplete]?.toBooleanStrictOrNull()
                ?: defaults.onboardingComplete,
            dictationInteraction = values[DictationInteractionKey]?.let(::decodeInteraction)
                ?: defaults.dictationInteraction,
            localDictationOnly = values[LocalDictationOnly]?.toBooleanStrictOrNull()
                ?: defaults.localDictationOnly,
            transcriptHistoryEnabled = values[TranscriptHistoryEnabled]?.toBooleanStrictOrNull()
                ?: defaults.transcriptHistoryEnabled,
            liveSentenceInsertionEnabled = values[LiveSentenceInsertionEnabled]?.toBooleanStrictOrNull()
                ?: defaults.liveSentenceInsertionEnabled,
            correctionModelEnabled = values[CorrectionModelEnabled]?.toBooleanStrictOrNull()
                ?: defaults.correctionModelEnabled,
            selectedCorrectionModelId = values[SelectedCorrectionModelId]
                ?.takeIf { CorrectionModelCatalog.default().modelById(it) != null }
                ?: defaults.selectedCorrectionModelId,
            downloadedCorrectionModelIds = values[DownloadedCorrectionModelIds]?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.toSet()
                ?: defaults.downloadedCorrectionModelIds,
            hideInSensitiveFields = values[HideInSensitiveFields]?.toBooleanStrictOrNull()
                ?: defaults.hideInSensitiveFields,
            selectedModelId = values[SelectedModelId]?.takeIf { it.isNotBlank() }
                ?: defaults.selectedModelId,
            selectedLanguageProfileId = values[SelectedLanguageProfileId]?.takeIf { it.isNotBlank() }
                ?: defaults.selectedLanguageProfileId,
            preferredWhisperLanguage = values[PreferredWhisperLanguage]?.let(::decodeWhisperPreferredLanguage)
                ?: defaults.preferredWhisperLanguage,
            downloadedModelIds = values[DownloadedModelIds]?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.toSet()
                ?: defaults.downloadedModelIds,
            preparedModelIds = values[PreparedModelIds]?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.toSet()
                ?: defaults.preparedModelIds,
            overlayOffsetXDp = values[OverlayOffsetXDp]?.toIntOrNull()?.coerceAtLeast(0)
                ?: defaults.overlayOffsetXDp,
            overlayOffsetYDp = values[OverlayOffsetYDp]?.toIntOrNull()?.coerceAtLeast(0)
                ?: defaults.overlayOffsetYDp,
            overlayColorPreset = values[OverlayColorPresetKey]?.let(::decodeOverlayColorPreset)
                ?: defaults.overlayColorPreset,
            hiddenTargets = values[HiddenTargets]?.let(::decodeHiddenTargets)
                ?: defaults.hiddenTargets,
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

}
