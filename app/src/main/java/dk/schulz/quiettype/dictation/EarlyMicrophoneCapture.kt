package dk.schulz.quiettype.dictation

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Opens the microphone and reads PCM on a dedicated urgent-priority thread for
 * the whole dictation session, so no speech is lost while the ASR model loads
 * and slow decodes can never stall mic reads.
 *
 * The service starts the capture before constructing the recognizer; the
 * reader pushes chunks into a bounded drop-oldest queue that the recognition
 * loop consumes. Audio captured during model load is simply first in the
 * queue. If the capture cannot start, [release] closes the microphone again.
 */
class EarlyMicrophoneCapture(
    private val sampleRateHz: Int = SherpaRuntimeConfig.SampleRateHz,
    maxBufferedSamples: Int = sampleRateHz * MaxBufferedSeconds,
) {
    private val queue = BoundedAudioQueue(maxBufferedSamples)
    private val keepReading = AtomicBoolean(false)
    private var audioRecord: AudioRecord? = null
    private var readerThread: Thread? = null

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (keepReading.get()) return true
        val minBufferSize = AudioRecord.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(sampleRateHz / 5)
        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBufferSize,
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return false
        }
        audioRecord = record
        keepReading.set(true)
        readerThread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val shortBuffer = ShortArray(minBufferSize / 2)
            var emptyReads = 0
            record.startRecording()
            while (keepReading.get() && emptyReads < MaxConsecutiveEmptyReads) {
                val read = record.read(shortBuffer, 0, shortBuffer.size)
                if (read <= 0) {
                    // A stopped or failed recorder returns non-positive reads
                    // immediately; exit instead of spinning.
                    emptyReads++
                    continue
                }
                emptyReads = 0
                queue.offer(FloatArray(read) { index -> shortBuffer[index] / Short.MAX_VALUE.toFloat() })
            }
        }, "QuietTypeEarlyCapture").apply { start() }
        return true
    }

    /**
     * Takes the next audio chunk, waiting up to [timeoutMs]. Returns null on
     * timeout, or once the reader has stopped and the queue is drained.
     */
    fun pollChunk(timeoutMs: Long): FloatArray? = queue.poll(timeoutMs)

    /** Samples dropped by the queue's drop-oldest policy, for metrics. */
    fun droppedSamples(): Long = queue.droppedSamplesTotal()

    /**
     * Stops the reader thread and closes the queue; pending polls drain the
     * remaining chunks and then return null. The AudioRecord stays open (and
     * still recording) until [release] — but nothing reads it anymore.
     */
    fun stopReader() {
        keepReading.set(false)
        readerThread?.join(1_000)
        readerThread = null
        queue.close()
    }

    fun requireAudioRecord(): AudioRecord = requireNotNull(audioRecord) {
        "Early microphone capture was not started"
    }

    /** Closes the microphone. Safe to call multiple times and after a handover. */
    fun release() {
        keepReading.set(false)
        readerThread?.join(1_000)
        readerThread = null
        queue.close()
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
    }

    companion object {
        const val MaxBufferedSeconds = 10
        const val MaxConsecutiveEmptyReads = 20
    }
}
