package dk.schulz.quiettype.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppSettingsStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun resetCache() {
        AppSettingsStore.invalidateCache()
    }

    @After
    fun clearCacheAgain() {
        AppSettingsStore.invalidateCache()
    }

    @Test
    fun emptyPreferencesDecodeToDefaults() {
        val settings = AppSettingsStore(context).load()

        assertFalse(settings.onboardingComplete)
        assertTrue(settings.localDictationOnly)
        assertTrue(settings.liveSentenceInsertionEnabled)
    }

    @Test
    fun savedSettingsRoundTripThroughPreferences() {
        val original = AppSettings.default().copy(
            onboardingComplete = true,
            transcriptHistoryEnabled = true,
            overlayOffsetXDp = 12,
            overlayOffsetYDp = -4,
        )
        AppSettingsStore(context).save(original)

        // A fresh read must reconstruct exactly what was saved.
        val reloaded = AppSettingsStore(context).load()

        assertEquals(original, reloaded)
    }

    @Test
    fun saveRefreshesTheProcessWideCacheForOtherStoreInstances() {
        val original = AppSettings.default().copy(onboardingComplete = true)
        AppSettingsStore(context).save(original)

        // A second store instance (e.g., the a11y service) must see the new
        // value through the shared cache without re-reading preferences.
        val fromSecondInstance = AppSettingsStore(context).load()

        assertTrue(fromSecondInstance.onboardingComplete)
    }
}
