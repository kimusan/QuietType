package dk.schulz.quiettype.dictation

/**
 * The sub-list of [chunks] covering audio from [startSamples] onward.
 *
 * Returns an empty list when [startSamples] is at or past the end of the
 * audio: when a live decode force-commits right at the stop, the region
 * starts at the final sample and no tail audio remains. Callers must not
 * feed an empty region to the recognizer — decoding a window with no audio
 * is invalid input for the sherpa runtime (verified on-host against
 * 1.13.3: the native graph rejects a zero-length shape) and can wedge the
 * worker before the session's terminal events are published.
 */
internal fun audioChunksFrom(chunks: List<FloatArray>, startSamples: Int): List<FloatArray> {
    if (startSamples <= 0) return chunks
    val out = mutableListOf<FloatArray>()
    var chunkStart = 0
    for (chunk in chunks) {
        val chunkEnd = chunkStart + chunk.size
        if (chunkEnd <= startSamples) {
            chunkStart = chunkEnd
            continue
        }
        val offset = (startSamples - chunkStart).coerceAtLeast(0)
        out += if (offset == 0) chunk else chunk.copyOfRange(offset, chunk.size)
        chunkStart = chunkEnd
    }
    return out
}
