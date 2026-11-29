package dk.schulz.quiettype.models

import java.io.File

/**
 * Measures the real bytes QuietType's downloaded models occupy on disk.
 * The catalog's per-model size numbers are compressed-archive
 * approximations; after extraction the runtime files can differ by roughly
 * 2x, so the UI must never present them as current usage.
 */
object ModelStorageMeter {
    fun usedBytes(vararg roots: File): Long = roots.sumOf { root ->
        if (root.exists()) {
            root.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
        } else {
            0L
        }
    }
}
