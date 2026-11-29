package dk.schulz.quiettype.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream

class ModelArtifactInstallerTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun installerWritesVerifiedArtifactIntoModelPrivateDirectory() {
        val modelBytes = "QuietType model bytes".encodeToByteArray()
        val model = ModelCatalog.default().recommended.copy(
            artifact = ModelCatalog.default().recommended.artifact.copy(
                sha256 = modelBytes.sha256Hex(),
                fileName = "fake-model.bin",
            ),
        )
        val installer = ModelArtifactInstaller(
            byteSource = FakeArtifactByteSource(modelBytes),
            modelRootDirectory = temporaryFolder.root,
        )

        val result = installer.install(model.toArtifactDescriptor())

        assertTrue(result is ModelArtifactInstallResult.Installed)
        result as ModelArtifactInstallResult.Installed
        assertTrue(result.artifactFile.exists())
        assertEquals(model.artifact.fileName, result.artifactFile.name)
        assertTrue(result.artifactFile.path.contains(model.id))
        assertEquals(ModelInstallState.DownloadedArchive, result.installState)
    }

    @Test
    fun installerRejectsChecksumMismatchAndLeavesNoArtifact() {
        val model = ModelCatalog.default().recommended.copy(
            artifact = ModelCatalog.default().recommended.artifact.copy(
                sha256 = "0000000000000000000000000000000000000000000000000000000000000000",
            ),
        )
        val installer = ModelArtifactInstaller(
            byteSource = FakeArtifactByteSource("QuietType model bytes".encodeToByteArray()),
            modelRootDirectory = temporaryFolder.root,
        )

        val result = installer.install(model.toArtifactDescriptor())

        assertTrue(result is ModelArtifactInstallResult.ChecksumMismatch)
        assertFalse(temporaryFolder.root.walkTopDown().any { it.isFile })
    }

    @Test
    fun installerMarksArchivePreparedWhenRuntimeFilesArePresent() {
        val archiveBytes = modelArchiveBytes(
            "sherpa-onnx/model.int8.onnx" to "fake onnx".encodeToByteArray(),
            "sherpa-onnx/tokens.txt" to "<blk>\na\nb\n".encodeToByteArray(),
        )
        val ctcModel = ModelCatalog.default().modelById("sherpa-onnx-nemo-fast-conformer-ctc-multilingual-int8")!!
        val model = ctcModel.copy(
            artifact = ctcModel.artifact.copy(
                sha256 = archiveBytes.sha256Hex(),
            ),
        )
        val installer = ModelArtifactInstaller(
            byteSource = FakeArtifactByteSource(archiveBytes),
            modelRootDirectory = temporaryFolder.root,
        )

        val result = installer.install(model.toArtifactDescriptor())

        assertTrue(result is ModelArtifactInstallResult.Installed)
        result as ModelArtifactInstallResult.Installed
        assertEquals(ModelInstallState.PreparedForDictation, result.installState)
        // The verified archive is dropped once the runtime files are
        // extracted: it halves the per-model footprint and nothing reads it
        // anymore.
        assertFalse(result.artifactFile.exists())
    }

    @Test
    fun installerKeepsArchiveDownloadedOnlyWhenRuntimeFilesAreMissing() {
        val archiveBytes = modelArchiveBytes(
            "sherpa-onnx/model.int8.onnx" to "fake onnx".encodeToByteArray(),
        )
        val ctcModel = ModelCatalog.default().modelById("sherpa-onnx-nemo-fast-conformer-ctc-multilingual-int8")!!
        val model = ctcModel.copy(
            artifact = ctcModel.artifact.copy(
                sha256 = archiveBytes.sha256Hex(),
            ),
        )
        val installer = ModelArtifactInstaller(
            byteSource = FakeArtifactByteSource(archiveBytes),
            modelRootDirectory = temporaryFolder.root,
        )

        val result = installer.install(model.toArtifactDescriptor())

        assertTrue(result is ModelArtifactInstallResult.Installed)
        result as ModelArtifactInstallResult.Installed
        assertEquals(ModelInstallState.DownloadedArchive, result.installState)
        // Without complete runtime files the archive IS the deliverable.
        assertTrue(result.artifactFile.exists())
    }

    @Test
    fun deletePreparedArchiveRemovesOnlyTheArchiveFile() {
        // A startup pass frees the archive of models prepared before
        // archives were dropped post-extraction; it must not touch the
        // extracted runtime files.
        val archiveBytes = modelArchiveBytes(
            "sherpa-onnx/encoder.int8.onnx" to "fake encoder".encodeToByteArray(),
            "sherpa-onnx/decoder.int8.onnx" to "fake decoder".encodeToByteArray(),
            "sherpa-onnx/joiner.int8.onnx" to "fake joiner".encodeToByteArray(),
            "sherpa-onnx/tokens.txt" to "<blk>\na\nb\n".encodeToByteArray(),
        )
        val model = ModelCatalog.default().recommended.copy(
            artifact = ModelCatalog.default().recommended.artifact.copy(
                sha256 = archiveBytes.sha256Hex(),
            ),
        )
        val installer = ModelArtifactInstaller(
            byteSource = FakeArtifactByteSource(archiveBytes),
            modelRootDirectory = temporaryFolder.root,
        )
        // Simulate a pre-cleanup install: keep a copy of the archive beside
        // the extracted runtime files.
        val descriptor = model.toArtifactDescriptor()
        val installed = installer.install(descriptor)
        assertTrue(installed is ModelArtifactInstallResult.Installed)
        val archiveFile = temporaryFolder.root.resolve(model.id).resolve(model.artifact.fileName)
        archiveFile.writeBytes(archiveBytes)

        installer.deletePreparedArchive(descriptor)

        assertFalse(archiveFile.exists())
        assertTrue(temporaryFolder.root.resolve(model.id).resolve("runtime/tokens.txt").isFile)
    }

    @Test
    fun installerExtractsVerifiedArchiveIntoRuntimeDirectoryWhenRequiredFilesArePresent() {
        val archiveBytes = modelArchiveBytes(
            "sherpa-onnx/encoder.int8.onnx" to "fake encoder".encodeToByteArray(),
            "sherpa-onnx/decoder.int8.onnx" to "fake decoder".encodeToByteArray(),
            "sherpa-onnx/joiner.int8.onnx" to "fake joiner".encodeToByteArray(),
            "sherpa-onnx/tokens.txt" to "<blk>\na\nb\n".encodeToByteArray(),
        )
        val model = ModelCatalog.default().recommended.copy(
            artifact = ModelCatalog.default().recommended.artifact.copy(
                sha256 = archiveBytes.sha256Hex(),
            ),
        )
        val installer = ModelArtifactInstaller(
            byteSource = FakeArtifactByteSource(archiveBytes),
            modelRootDirectory = temporaryFolder.root,
        )

        val result = installer.install(model.toArtifactDescriptor())

        assertTrue(result is ModelArtifactInstallResult.Installed)
        result as ModelArtifactInstallResult.Installed
        assertEquals(ModelInstallState.PreparedForDictation, result.installState)
        assertTrue(result.runtimeDirectory.resolve("encoder.int8.onnx").exists())
        assertTrue(result.runtimeDirectory.resolve("decoder.int8.onnx").exists())
        assertTrue(result.runtimeDirectory.resolve("joiner.int8.onnx").exists())
        assertTrue(result.runtimeDirectory.resolve("tokens.txt").exists())
    }

    @Test
    fun installerRejectsArchiveEntriesThatEscapeRuntimeDirectory() {
        val archiveBytes = modelArchiveBytes(
            "../escape.txt" to "bad".encodeToByteArray(),
            "sherpa-onnx/encoder.int8.onnx" to "fake encoder".encodeToByteArray(),
        )
        val model = ModelCatalog.default().recommended.copy(
            artifact = ModelCatalog.default().recommended.artifact.copy(
                sha256 = archiveBytes.sha256Hex(),
            ),
        )
        val installer = ModelArtifactInstaller(
            byteSource = FakeArtifactByteSource(archiveBytes),
            modelRootDirectory = temporaryFolder.root,
        )

        val result = installer.install(model.toArtifactDescriptor())

        assertTrue(result is ModelArtifactInstallResult.InstallFailed)
        assertFalse(temporaryFolder.root.resolve("escape.txt").exists())
    }

    @Test
    fun installerRejectsArchivesThatExceedExtractedByteLimit() {
        val archiveBytes = modelArchiveBytes(
            "sherpa-onnx/encoder.int8.onnx" to ByteArray(8) { 1 },
            "sherpa-onnx/decoder.int8.onnx" to ByteArray(8) { 2 },
            "sherpa-onnx/joiner.int8.onnx" to ByteArray(8) { 3 },
            "sherpa-onnx/tokens.txt" to ByteArray(8) { 4 },
        )
        val model = ModelCatalog.default().recommended.copy(
            artifact = ModelCatalog.default().recommended.artifact.copy(
                sha256 = archiveBytes.sha256Hex(),
            ),
        )
        val installer = ModelArtifactInstaller(
            byteSource = FakeArtifactByteSource(archiveBytes),
            modelRootDirectory = temporaryFolder.root,
            extractionLimits = ModelArchiveExtractionLimits(maxEntries = 10, maxExtractedBytes = 16),
        )

        val result = installer.install(model.toArtifactDescriptor())

        assertTrue(result is ModelArtifactInstallResult.InstallFailed)
        result as ModelArtifactInstallResult.InstallFailed
        assertTrue(result.reason.contains("too large", ignoreCase = true))
    }

    @Test
    fun installerRejectsArchivesThatExceedEntryLimit() {
        val archiveBytes = modelArchiveBytes(
            "sherpa-onnx/encoder.int8.onnx" to "fake encoder".encodeToByteArray(),
            "sherpa-onnx/decoder.int8.onnx" to "fake decoder".encodeToByteArray(),
            "sherpa-onnx/joiner.int8.onnx" to "fake joiner".encodeToByteArray(),
            "sherpa-onnx/tokens.txt" to "<blk>".encodeToByteArray(),
        )
        val model = ModelCatalog.default().recommended.copy(
            artifact = ModelCatalog.default().recommended.artifact.copy(
                sha256 = archiveBytes.sha256Hex(),
            ),
        )
        val installer = ModelArtifactInstaller(
            byteSource = FakeArtifactByteSource(archiveBytes),
            modelRootDirectory = temporaryFolder.root,
            extractionLimits = ModelArchiveExtractionLimits(maxEntries = 2, maxExtractedBytes = 1024),
        )

        val result = installer.install(model.toArtifactDescriptor())

        assertTrue(result is ModelArtifactInstallResult.InstallFailed)
        result as ModelArtifactInstallResult.InstallFailed
        assertTrue(result.reason.contains("too many", ignoreCase = true))
    }

    @Test
    fun installerReportsByteProgressWhileDownloading() {
        val modelBytes = "1234567890".encodeToByteArray()
        val model = ModelCatalog.default().recommended.copy(
            artifact = ModelCatalog.default().recommended.artifact.copy(
                sha256 = modelBytes.sha256Hex(),
                fileName = "fake-model.bin",
            ),
        )
        val installer = ModelArtifactInstaller(
            byteSource = FakeArtifactByteSource(modelBytes, chunkSize = 5),
            modelRootDirectory = temporaryFolder.newFolder("models"),
        )
        val progressEvents = mutableListOf<ModelDownloadProgress>()

        val result = installer.install(model.toArtifactDescriptor(), onProgress = progressEvents::add)

        assertTrue(result is ModelArtifactInstallResult.Installed)
        assertEquals(listOf(50, 100, null), progressEvents.map { it.percent })
        assertEquals(listOf(5L, 10L, 10L), progressEvents.map { it.bytesRead })
        assertEquals(listOf(false, false, true), progressEvents.map { it.preparing })
    }

    @Test
    fun installerFailsBeforeDownloadWhenFreeSpaceIsTooLow() {
        val modelBytes = "QuietType model bytes".encodeToByteArray()
        val model = ModelCatalog.default().recommended.copy(
            sizeMegabytes = 1,
            artifact = ModelCatalog.default().recommended.artifact.copy(
                sha256 = modelBytes.sha256Hex(),
                fileName = "fake-model.bin",
            ),
        )
        val installer = ModelArtifactInstaller(
            byteSource = FakeArtifactByteSource(modelBytes),
            modelRootDirectory = temporaryFolder.root,
            availableBytes = { 16L },
        )

        val result = installer.install(model.toArtifactDescriptor())

        assertTrue(result is ModelArtifactInstallResult.InstallFailed)
        result as ModelArtifactInstallResult.InstallFailed
        assertTrue(result.reason.contains("space", ignoreCase = true))
        assertFalse(temporaryFolder.root.walkTopDown().any { it.isFile })
    }

    @Test
    fun deleteRemovesInstalledModelDirectory() {
        val modelBytes = "QuietType model bytes".encodeToByteArray()
        val model = ModelCatalog.default().recommended.copy(
            artifact = ModelCatalog.default().recommended.artifact.copy(
                sha256 = modelBytes.sha256Hex(),
                fileName = "fake-model.bin",
            ),
        )
        val installer = ModelArtifactInstaller(
            byteSource = FakeArtifactByteSource(modelBytes),
            modelRootDirectory = temporaryFolder.root,
        )
        val installed = installer.install(model.toArtifactDescriptor())

        assertTrue(installed is ModelArtifactInstallResult.Installed)

        assertTrue(installer.delete(model.toArtifactDescriptor()))
        assertFalse(temporaryFolder.root.resolve(model.id).exists())
    }

    private fun modelArchiveBytes(vararg entries: Pair<String, ByteArray>): ByteArray {
        val output = ByteArrayOutputStream()
        BZip2CompressorOutputStream(output).use { compressed ->
            TarArchiveOutputStream(compressed).use { tar ->
                entries.forEach { (name, bytes) ->
                    val entry = TarArchiveEntry(name).apply { size = bytes.size.toLong() }
                    tar.putArchiveEntry(entry)
                    tar.write(bytes)
                    tar.closeArchiveEntry()
                }
            }
        }
        return output.toByteArray()
    }

    private fun ByteArray.sha256Hex(): String = java.security.MessageDigest
        .getInstance("SHA-256")
        .digest(this)
        .joinToString(separator = "") { byte -> "%02x".format(byte) }

    private class FakeArtifactByteSource(
        private val bytes: ByteArray,
        private val chunkSize: Int = bytes.size.coerceAtLeast(1),
    ) : ArtifactByteSource {
        override fun open(artifact: ModelArtifact): ArtifactDownloadStream = ArtifactDownloadStream(
            inputStream = object : ByteArrayInputStream(bytes) {
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int = super.read(
                    buffer,
                    offset,
                    length.coerceAtMost(chunkSize),
                )
            },
            totalBytes = bytes.size.toLong(),
        )
    }
}
