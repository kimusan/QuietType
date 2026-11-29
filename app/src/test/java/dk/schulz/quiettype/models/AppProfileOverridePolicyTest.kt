package dk.schulz.quiettype.models

import dk.schulz.quiettype.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppProfileOverridePolicyTest {
    private val catalog: ModelCatalog = ModelCatalog.default()

    private fun settingsWithOverrides(vararg overrides: Pair<String, String>): AppSettings =
        AppSettings.default().copy(appProfileOverrides = overrides.toMap())

    @Test
    fun overrideResolvesToTheAssignedProfilesDefaultModel() {
        val profile = catalog.languageProfiles.first { it.defaultModelId != null }
        val model = catalog.modelById(profile.defaultModelId!!)!!

        val resolved = AppProfileOverridePolicy.modelFor(
            settingsWithOverrides("com.example.chat" to profile.id),
            catalog,
            "com.example.chat",
        )

        assertEquals(model, resolved)
    }

    @Test
    fun packageWithoutOverrideHasNoResolvedModel() {
        val settings = settingsWithOverrides("com.example.chat" to catalog.languageProfiles[1].id)

        assertNull(AppProfileOverridePolicy.modelFor(settings, catalog, "com.other.app"))
        assertNull(AppProfileOverridePolicy.modelFor(settings, catalog, null))
        assertNull(AppProfileOverridePolicy.modelFor(AppSettings.default(), catalog, "com.example.chat"))
    }

    @Test
    fun unknownProfileIdFallsBackToNull() {
        val settings = settingsWithOverrides("com.example.chat" to "does-not-exist")

        assertNull(AppProfileOverridePolicy.profileFor(settings, catalog, "com.example.chat"))
        assertNull(AppProfileOverridePolicy.modelFor(settings, catalog, "com.example.chat"))
    }

    @Test
    fun profileWithoutDefaultModelResolvesNoModel() {
        val noModelProfile = LanguageProfile(
            id = "no-default",
            displayName = "No default",
            description = "",
            preferredLanguageTags = emptyList(),
            defaultModelId = null,
        )
        val patched = ModelCatalog(
            models = catalog.models,
            languageProfiles = catalog.languageProfiles + noModelProfile,
        )
        val settings = settingsWithOverrides("com.example.chat" to "no-default")

        assertEquals(noModelProfile, AppProfileOverridePolicy.profileFor(settings, patched, "com.example.chat"))
        assertNull(AppProfileOverridePolicy.modelFor(settings, patched, "com.example.chat"))
    }

    @Test
    fun profileWhoseDefaultModelIsNotInTheCatalogResolvesNoModel() {
        val ghostProfile = LanguageProfile(
            id = "ghost",
            displayName = "Ghost",
            description = "",
            preferredLanguageTags = emptyList(),
            defaultModelId = "not-a-model-id",
        )
        val patched = ModelCatalog(
            models = catalog.models,
            languageProfiles = catalog.languageProfiles + ghostProfile,
        )
        val settings = settingsWithOverrides("com.example.chat" to "ghost")

        assertNull(AppProfileOverridePolicy.modelFor(settings, patched, "com.example.chat"))
    }
}
