package dk.schulz.quiettype.models

import dk.schulz.quiettype.settings.AppSettings

/**
 * Resolves the effective language profile for a dictation started in a
 * specific app. Per-app defaults are a pure lookup on the persisted
 * `appProfileOverrides` map (package name → profile id): they never touch the
 * global `selectedLanguageProfileId`/`selectedModelId`, and any entry that
 * does not resolve to a real profile with a real model falls back to the
 * global selection — an override must never break dictation.
 */
object AppProfileOverridePolicy {
    /** The profile assigned to [packageName], if the entry resolves. */
    fun profileFor(
        settings: AppSettings,
        catalog: ModelCatalog,
        packageName: String?,
    ): LanguageProfile? =
        packageName
            ?.let { settings.appProfileOverrides[it] }
            ?.let(catalog::profileById)

    /**
     * The model an override would dictate for [packageName]: the assigned
     * profile's default model, or null when there is no usable override
     * (no entry, unknown profile id, or a profile without a default model).
     */
    fun modelFor(
        settings: AppSettings,
        catalog: ModelCatalog,
        packageName: String?,
    ): VoiceModel? =
        profileFor(settings, catalog, packageName)
            ?.defaultModelId
            ?.let(catalog::modelById)
}
