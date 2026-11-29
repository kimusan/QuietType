package dk.schulz.quiettype.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelDownloadProgressTest {
    @Test
    fun computesPercentageAndHumanReadableMiBLabel() {
        val progress = ModelDownloadProgress(
            modelId = "model",
            bytesRead = 128L * 1024L * 1024L,
            totalBytes = 512L * 1024L * 1024L,
        )

        assertEquals(25, progress.percent)
        assertEquals(0.25f, progress.fraction!!, 0.001f)
        assertEquals("Downloading Parakeet: 25% (128 / 512 MiB)", progress.label("Parakeet"))
    }

    @Test
    fun supportsUnknownTotalDownloadSize() {
        val progress = ModelDownloadProgress(
            modelId = "model",
            bytesRead = 42L * 1024L * 1024L,
            totalBytes = -1L,
        )

        assertNull(progress.percent)
        assertNull(progress.fraction)
        assertEquals("Downloading Parakeet: 42 MiB", progress.label("Parakeet"))
    }

    @Test
    fun preparingPhaseShowsIndeterminateState() {
        val progress = ModelDownloadProgress(
            modelId = "model",
            bytesRead = 512L * 1024L * 1024L,
            totalBytes = 512L * 1024L * 1024L,
            preparing = true,
        )

        assertNull(progress.fraction)
        assertNull(progress.percent)
        assertEquals("Preparing Parakeet for offline use…", progress.label("Parakeet"))
    }
}
