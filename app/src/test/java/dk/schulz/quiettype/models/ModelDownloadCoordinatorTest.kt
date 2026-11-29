package dk.schulz.quiettype.models

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModelDownloadCoordinatorTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    // Runs everything inline on the calling thread: no test waiting, and it
    // supports the coordinator's manual dispatch() hop (Unconfined does not).
    private val inlineDispatcher = object : CoroutineDispatcher() {
        override fun isDispatchNeeded(context: kotlin.coroutines.CoroutineContext) = false
        override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) {
            block.run()
        }
    }

    @Test
    fun downloadInstallsArtifactAndReportsProgressAndOutcome() {
        val bytes = "coordinator model bytes".encodeToByteArray()
        val descriptor = testDescriptor(bytes)
        val installer = ModelArtifactInstaller(
            byteSource = FakeArtifactByteSource(bytes),
            modelRootDirectory = temporaryFolder.root,
        )
        val coordinator = ModelDownloadCoordinator(
            scope = CoroutineScope(SupervisorJob() + inlineDispatcher),
            downloadDispatcher = inlineDispatcher,
            mainDispatcher = inlineDispatcher,
        )
        val progress = mutableListOf<ModelDownloadProgress>()
        var outcome: ModelDownloadOutcome? = null

        val started = coordinator.download(
            descriptor = descriptor,
            installer = installer,
            onProgress = { progress.add(it) },
            onOutcome = { outcome = it },
        )

        assertTrue(started)
        assertTrue(progress.isNotEmpty())
        assertEquals(descriptor.id, progress.first().modelId)
        assertEquals(ModelInstallState.DownloadedArchive, (outcome as ModelDownloadOutcome.Installed).installState)
        assertNull(coordinator.activeDownloadId)
        assertTrue(temporaryFolder.root.resolve(descriptor.id).resolve(descriptor.artifact.fileName).isFile)
    }

    @Test
    fun secondDownloadIsRejectedWhileFirstIsStillActive() {
        val releaseFirst = CountDownLatch(1)
        val firstFinished = CountDownLatch(1)
        // Empty stream that blocks until the test releases it; the empty
        // payload hashes to the expected constant, so the first download
        // ends in ChecksumMismatch once unblocked.
        val blockingSource = object : ArtifactByteSource {
            override fun open(artifact: ModelArtifact): ArtifactDownloadStream = ArtifactDownloadStream(
                inputStream = object : InputStream() {
                    override fun read(): Int {
                        releaseFirst.await()
                        return -1
                    }
                },
                totalBytes = 1L,
            )
        }
        val emptySha256 = java.security.MessageDigest.getInstance("SHA-256")
            .digest(ByteArray(0))
            .joinToString(separator = "") { byte -> "%02x".format(byte) }
        val first = testDescriptor(ByteArray(0), sha256 = emptySha256, id = "blocking-model")
        val second = testDescriptor("second".encodeToByteArray(), id = "second-model")
        val coordinator = ModelDownloadCoordinator(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            downloadDispatcher = Dispatchers.Default,
            mainDispatcher = inlineDispatcher,
        )
        val installer = ModelArtifactInstaller(
            byteSource = blockingSource,
            modelRootDirectory = temporaryFolder.newFolder(),
        )
        assertTrue(coordinator.download(first, installer, onProgress = {}, onOutcome = { firstFinished.countDown() }))

        val secondInstaller = ModelArtifactInstaller(
            byteSource = FakeArtifactByteSource("second".encodeToByteArray()),
            modelRootDirectory = temporaryFolder.newFolder(),
        )
        val secondStarted = coordinator.download(second, secondInstaller, onProgress = {}, onOutcome = {})
        assertFalse(secondStarted)
        assertEquals("blocking-model", coordinator.activeDownloadId)

        releaseFirst.countDown()
        assertTrue(firstFinished.await(10, java.util.concurrent.TimeUnit.SECONDS))
        assertNull(coordinator.activeDownloadId)
    }

    @Test
    fun cancelAbandonsActiveDownloadAndFreesTheSingleFlightSlot() {
        val releaseFirst = CountDownLatch(1)
        val blockingSource = object : ArtifactByteSource {
            override fun open(artifact: ModelArtifact): ArtifactDownloadStream = ArtifactDownloadStream(
                inputStream = object : InputStream() {
                    override fun read(): Int {
                        releaseFirst.await()
                        return -1
                    }
                },
                totalBytes = 1L,
            )
        }
        val coordinator = ModelDownloadCoordinator(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            downloadDispatcher = Dispatchers.Default,
            mainDispatcher = inlineDispatcher,
        )
        val first = testDescriptor("first".encodeToByteArray(), sha256 = "deadbeef", id = "blocking-model")
        val installer = ModelArtifactInstaller(
            byteSource = blockingSource,
            modelRootDirectory = temporaryFolder.newFolder(),
        )
        var outcomeDelivered = false
        assertTrue(coordinator.download(first, installer, onProgress = {}, onOutcome = { outcomeDelivered = true }))

        assertTrue(coordinator.cancelActiveDownload())
        assertNull(coordinator.activeDownloadId)

        // The slot is free again: a new download is accepted immediately.
        val second = testDescriptor("second".encodeToByteArray(), sha256 = "deadbeef", id = "second-model")
        val secondInstaller = ModelArtifactInstaller(
            byteSource = blockingSource,
            modelRootDirectory = temporaryFolder.newFolder(),
        )
        assertTrue(coordinator.download(second, secondInstaller, onProgress = {}, onOutcome = {}))

        // Once unblocked, the cancelled transfer must never deliver an
        // outcome — cancellation is the whole point of the cancel button.
        releaseFirst.countDown()
        Thread.sleep(300)
        assertFalse(outcomeDelivered)

        // Cancelling with nothing active is a harmless no-op.
        releaseFirst.countDown()
        Thread.sleep(100)
        coordinator.cancelActiveDownload()
    }

    @Test
    fun installerFailureIsReportedAsErrorOutcome() {
        val descriptor = testDescriptor("corrupt".encodeToByteArray(), sha256 = "deadbeef")
        val coordinator = ModelDownloadCoordinator(
            scope = CoroutineScope(SupervisorJob() + inlineDispatcher),
            downloadDispatcher = inlineDispatcher,
            mainDispatcher = inlineDispatcher,
        )
        val installer = ModelArtifactInstaller(
            byteSource = object : ArtifactByteSource {
                override fun open(artifact: ModelArtifact): ArtifactDownloadStream =
                    throw IllegalStateException("network unavailable")
            },
            modelRootDirectory = temporaryFolder.root,
        )
        var outcome: ModelDownloadOutcome? = null

        val started = coordinator.download(descriptor, installer, onProgress = {}, onOutcome = { outcome = it })

        assertTrue(started)
        assertTrue(outcome is ModelDownloadOutcome.Error)
        assertNull(coordinator.activeDownloadId)
    }

    private fun testDescriptor(
        bytes: ByteArray,
        sha256: String = bytes.sha256Hex(),
        id: String = "test-model",
    ): ArtifactDescriptor = ArtifactDescriptor(
        id = id,
        name = "Test model",
        sizeMegabytes = 1,
        artifact = ModelArtifact(
            url = "https://example.invalid/model.bin",
            sha256 = sha256,
            fileName = "model.bin",
            licenseUrl = "https://example.invalid",
        ),
        requiredRuntimeFiles = emptyList(),
    )

    private fun ByteArray.sha256Hex(): String = java.security.MessageDigest
        .getInstance("SHA-256")
        .digest(this)
        .joinToString(separator = "") { byte -> "%02x".format(byte) }

    private class FakeArtifactByteSource(
        private val bytes: ByteArray,
    ) : ArtifactByteSource {
        override fun open(artifact: ModelArtifact): ArtifactDownloadStream = ArtifactDownloadStream(
            inputStream = ByteArrayInputStream(bytes),
            totalBytes = bytes.size.toLong(),
        )
    }
}
