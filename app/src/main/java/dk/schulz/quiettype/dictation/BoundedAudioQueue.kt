package dk.schulz.quiettype.dictation

import java.lang.Object

/**
 * Bounded, blocking, drop-oldest audio chunk queue carrying mic audio from the
 * reader thread to the decode thread.
 *
 * The producer ([EarlyMicrophoneCapture]'s reader) offers chunks and never
 * blocks; when the sample cap is exceeded the oldest chunks are dropped so the
 * queue always holds the most recent audio. The consumer polls with a timeout
 * and gets null once the queue is closed and fully drained, which is the
 * session-end signal for the decode loop.
 */
class BoundedAudioQueue(private val maxSamples: Int) {
    private val lock = Object()
    private val chunks = ArrayDeque<FloatArray>()
    private var samples = 0
    private var droppedSamples = 0L
    private var closed = false

    fun offer(chunk: FloatArray) {
        synchronized(lock) {
            if (closed) return
            chunks.addLast(chunk)
            samples += chunk.size
            while (samples > maxSamples && chunks.size > 1) {
                val dropped = chunks.removeFirst()
                samples -= dropped.size
                droppedSamples += dropped.size.toLong()
            }
        }
    }

    /**
     * Takes the oldest chunk, waiting up to [timeoutMs]. Returns null on
     * timeout, or when the queue is closed and empty (session end).
     */
    fun poll(timeoutMs: Long): FloatArray? {
        val deadline = System.currentTimeMillis() + timeoutMs
        synchronized(lock) {
            while (true) {
                if (chunks.isNotEmpty()) {
                    val chunk = chunks.removeFirst()
                    samples -= chunk.size
                    return chunk
                }
                if (closed) return null
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0) return null
                lock.wait(remaining)
            }
        }
    }

    fun close() {
        synchronized(lock) {
            closed = true
            lock.notifyAll()
        }
    }

    fun totalSamples(): Int = synchronized(lock) { samples }

    fun droppedSamplesTotal(): Long = synchronized(lock) { droppedSamples }
}
