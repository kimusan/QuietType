package dk.schulz.quiettype.models

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModelStorageMeterTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun usedBytesSumsNestedFilesAcrossRoots() {
        val voiceRoot = temporaryFolder.newFolder("models")
        val correctionRoot = temporaryFolder.newFolder("correction-models")
        File(voiceRoot, "parakeet/runtime/model.onnx").apply {
            parentFile.mkdirs()
            writeBytes(ByteArray(2_000))
        }
        File(voiceRoot, "parakeet/runtime/tokens.txt").apply {
            parentFile.mkdirs()
            writeBytes(ByteArray(100))
        }
        File(correctionRoot, "fixer/model.gguf").apply {
            parentFile.mkdirs()
            writeBytes(ByteArray(500))
        }

        assertEquals(2_600L, ModelStorageMeter.usedBytes(voiceRoot, correctionRoot))
    }

    @Test
    fun missingRootsAndEmptyRootsContributeNothing() {
        val emptyRoot = temporaryFolder.newFolder("empty")
        val missingRoot = File(temporaryFolder.root, "does-not-exist")

        assertEquals(0L, ModelStorageMeter.usedBytes(emptyRoot, missingRoot))
    }
}
