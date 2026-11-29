package dk.schulz.quiettype.dictation

/**
 * Assembles arbitrary-length PCM chunks into fixed-size windows for models
 * that only accept one window size (silero-vad: 512 samples at 16 kHz).
 * The remainder of a chunk is kept until the next window completes.
 */
class PcmWindowAssembler(private val windowSize: Int) {
    private val window = FloatArray(windowSize)
    private var fill = 0

    /** Calls [onWindow] once per completed window, in order. */
    fun offer(chunk: FloatArray, onWindow: (FloatArray) -> Unit) {
        var offset = 0
        while (offset < chunk.size) {
            val take = minOf(windowSize - fill, chunk.size - offset)
            System.arraycopy(chunk, offset, window, fill, take)
            fill += take
            offset += take
            if (fill < windowSize) break
            onWindow(window.copyOf())
            fill = 0
        }
    }

    /** Discards any partial window. */
    fun reset() {
        fill = 0
    }
}
