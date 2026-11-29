package dk.schulz.quiettype.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelDownloadConfirmationTest {
    @Test
    fun voiceModelConfirmationCarriesSizeLicenseAndHost() {
        val model = ModelCatalog.default().recommended

        val confirmation = ModelDownloadConfirmation.fromVoiceModel(model, isNetworkMetered = false)

        assertEquals(model.id, confirmation.modelId)
        assertEquals(model.name, confirmation.name)
        assertEquals(model.sizeMegabytes, confirmation.sizeMegabytes)
        assertEquals(model.license, confirmation.license)
        assertEquals(model.artifact.licenseUrl, confirmation.licenseUrl)
        // Only the host is shown, never the full URL or path.
        assertTrue(confirmation.downloadHost.isNotBlank())
        assertTrue(!confirmation.downloadHost.contains("/"))
        assertEquals(false, confirmation.isNetworkMetered)
    }

    @Test
    fun meteredFlagPassesThrough() {
        val model = ModelCatalog.default().recommended

        val confirmation = ModelDownloadConfirmation.fromVoiceModel(model, isNetworkMetered = true)

        assertEquals(true, confirmation.isNetworkMetered)
    }

    @Test
    fun hostExtractionHandlesPlainUrlsGracefully() {
        val confirmation = ModelDownloadConfirmation.from(
            modelId = "id",
            name = "Name",
            sizeMegabytes = 1,
            license = "MIT",
            artifactUrl = "not a url",
            licenseUrl = "https://example.com/license",
            isNetworkMetered = false,
        )

        // An unparseable URL falls back to the raw string rather than crashing.
        assertEquals("not a url", confirmation.downloadHost)
    }
}
