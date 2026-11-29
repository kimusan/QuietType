package dk.schulz.quiettype.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import dk.schulz.quiettype.accessibility.HiddenFieldTarget
import org.junit.Test

class AppSettingsTest {
    @Test
    fun defaultSettingsKeepDictationPrivateAndNonIntrusive() {
        val settings = AppSettings.default()

        assertFalse(settings.onboardingComplete)
        assertEquals(DictationInteraction.HoldToTalk, settings.dictationInteraction)
        assertTrue(settings.localDictationOnly)
        assertFalse(settings.transcriptHistoryEnabled)
        assertTrue(settings.liveSentenceInsertionEnabled)
        assertTrue(settings.silenceAutoStopEnabled)
        assertFalse(settings.correctionModelEnabled)
        assertEquals("deterministic-cleanup", settings.selectedCorrectionModelId)
        assertTrue(settings.downloadedCorrectionModelIds.isEmpty())
        assertTrue(settings.hideInSensitiveFields)
        assertEquals("da-multilingual", settings.selectedLanguageProfileId)
        assertEquals(WhisperPreferredLanguage.Automatic, settings.preferredWhisperLanguage)
        assertEquals(16, settings.overlayOffsetXDp)
        assertTrue(settings.overlayOffsetYDp >= 320)
    }

    @Test
    fun settingsCanBeUpdatedImmutablyAfterOnboarding() {
        val updated = AppSettings.default()
            .completeOnboarding()
            .withDictationInteraction(DictationInteraction.TapToToggle)

        assertTrue(updated.onboardingComplete)
        assertEquals(DictationInteraction.TapToToggle, updated.dictationInteraction)
        assertTrue(updated.localDictationOnly)
    }

    @Test
    fun settingsCodecRoundTripsKnownValuesAndRejectsUnsafeTranscriptHistoryDefault() {
        val original = AppSettings(
            onboardingComplete = true,
            dictationInteraction = DictationInteraction.TapToToggle,
            localDictationOnly = true,
            transcriptHistoryEnabled = false,
            liveSentenceInsertionEnabled = true,
            silenceAutoStopEnabled = false,
            correctionModelEnabled = true,
            selectedCorrectionModelId = "smollm2-360m-instruct-q4-k-m",
            downloadedCorrectionModelIds = setOf("smollm2-360m-instruct-q4-k-m"),
            hideInSensitiveFields = true,
            selectedModelId = AppSettings.default().selectedModelId,
            selectedLanguageProfileId = "en-fast",
            preferredWhisperLanguage = WhisperPreferredLanguage.German,
            downloadedModelIds = setOf("sherpa-onnx-streaming-zipformer-en-int8"),
            preparedModelIds = setOf("sherpa-onnx-streaming-zipformer-en-int8"),
            overlayOffsetXDp = 42,
            overlayOffsetYDp = 360,
            overlayColorPreset = OverlayColorPreset.Teal,
            hiddenTargets = emptyList(),
        )

        val restored = AppSettingsCodec.decode(AppSettingsCodec.encode(original))

        assertEquals(original, restored)
        assertFalse(AppSettingsCodec.decode(emptyMap()).transcriptHistoryEnabled)
        assertTrue(AppSettingsCodec.decode(emptyMap()).liveSentenceInsertionEnabled)
    }

    @Test
    fun defaultOverlayColorPresetIsPersisted() {
        val settings = AppSettings.default().copy(overlayColorPreset = OverlayColorPreset.Purple)

        val restored = AppSettingsCodec.decode(AppSettingsCodec.encode(settings))

        assertEquals(OverlayColorPreset.Purple, restored.overlayColorPreset)
    }

    @Test
    fun overlayStatesAreDistinguishableInEveryPreset() {
        // Processing and fixing must not share a color with each other or
        // with idle/listening, or the overlay cannot signal its state.
        OverlayColorPreset.entries.forEach { preset ->
            val stateColors = listOf(
                preset.idleColor,
                preset.listeningColor,
                preset.processingColor,
                preset.fixingColor,
            )
            assertEquals("preset ${preset.displayName} has duplicate state colors", 4, stateColors.toSet().size)
        }
    }


    @Test
    fun settingsCodecFallsBackToAutomaticWhisperLanguageWhenUnknown() {
        val restored = AppSettingsCodec.decode(
            AppSettingsCodec.encode(AppSettings.default()) + ("preferredWhisperLanguage" to "Klingon"),
        )

        assertEquals(WhisperPreferredLanguage.Automatic, restored.preferredWhisperLanguage)
    }

    @Test
    fun hiddenTargetsRoundTrip() {
        val settings = AppSettings.default().copy(
            hiddenTargets = listOf(
                HiddenFieldTarget.forField(
                    packageName = "com.example.notes",
                    className = "com.example.notes.EditorActivity",
                    viewIdResourceName = "com.example.notes:id/body",
                    label = "Body",
                ),
            ),
        )

        val restored = AppSettingsCodec.decode(AppSettingsCodec.encode(settings))

        assertEquals(settings.hiddenTargets, restored.hiddenTargets)
    }

    @Test
    fun overlayCollapsedRoundTripsAndDefaultsToFalse() {
        val settings = AppSettings.default().copy(overlayCollapsed = true)

        val restored = AppSettingsCodec.decode(AppSettingsCodec.encode(settings))

        assertTrue(restored.overlayCollapsed)
        assertFalse(AppSettingsCodec.decode(emptyMap()).overlayCollapsed)
    }

    @Test
    fun appProfileOverridesRoundTrip() {
        val settings = AppSettings.default().copy(
            appProfileOverrides = mapOf(
                "com.example.chat" to "da-multilingual",
                "com.other.app" to "en-fast",
            ),
        )

        val restored = AppSettingsCodec.decode(AppSettingsCodec.encode(settings))

        assertEquals(settings.appProfileOverrides, restored.appProfileOverrides)
        assertTrue(AppSettingsCodec.decode(emptyMap()).appProfileOverrides.isEmpty())
    }

    @Test
    fun appProfileOverrideHelpersReplaceAndRemove() {
        val base = AppSettings.default()

        val assigned = base
            .withAppProfileOverride("com.example.chat", "da-multilingual")
            .withAppProfileOverride("com.other.app", "en-fast")
        assertEquals(mapOf("com.example.chat" to "da-multilingual", "com.other.app" to "en-fast"), assigned.appProfileOverrides)

        val reassigned = assigned.withAppProfileOverride("com.example.chat", "en-fast")
        assertEquals("en-fast", reassigned.appProfileOverrides["com.example.chat"])
        assertEquals(2, reassigned.appProfileOverrides.size)

        val removed = reassigned.withoutAppProfileOverride("com.example.chat")
        assertEquals(mapOf("com.other.app" to "en-fast"), removed.appProfileOverrides)
    }
}
