package dk.schulz.quiettype.settings

import android.content.Context
import android.content.SharedPreferences

class AppSettingsStore(
    context: Context,
) {
    private val preferences: SharedPreferences = context.getSharedPreferences(
        AppSettingsKeys.PreferencesName,
        Context.MODE_PRIVATE,
    )

    fun load(): AppSettings = cachedSettings ?: AppSettingsCodec.decode(
        preferences.all.mapValues { (_, value) -> value.toString() }
            .filterValues { it.isNotEmpty() },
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
    }
}
