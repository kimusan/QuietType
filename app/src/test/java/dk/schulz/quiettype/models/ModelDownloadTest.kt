package dk.schulz.quiettype.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelDownloadTest {
    @Test
    fun downloadableCatalogEntriesExposeHttpsArtifactAndChecksum() {
        val model = ModelCatalog.default().recommended

        assertEquals("https", model.artifact.url.substringBefore(":"))
        assertEquals(64, model.artifact.sha256.length)
        assertTrue(model.artifact.licenseUrl.startsWith("https://"))
        assertTrue(
            model.artifact.fileName.endsWith(".zip") ||
                model.artifact.fileName.endsWith(".tar.bz2"),
        )
    }
}
