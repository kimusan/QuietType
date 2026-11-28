package dk.schulz.quiettype.dictation

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Opens the microphone and buffers PCM immediately when a dictation starts, so
 * no speech is lost while the ASR model is still loading into memory.
 *
 * The service starts the capture before constructing the recognizer, then stops
 * the early reader and hands the still-recording AudioRecord plus the buffered
 * audio over to the recognition loop once the model is ready. If the model load
 * fails, [release] closes the microphone again.
 */
class EarlyMicrophoneCapture(
    private val sampleRateHz: Int = SherpaRuntimeConfig.SampleRateHz,
    maxBufferedSamples: Int = sampleRateHz * MaxBufferedSeconds,
) {
    private val buffer = BoundedChunkBuffer(maxBufferedSamples)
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
                buffer.append(FloatArray(read) { index -> shortBuffer[index] / Short.MAX_VALUE.toFloat() })
            }
        }, "QuietTypeEarlyCapture").apply { start() }
        return true
    }

    /**
     * Stops the early reader thread but keeps the AudioRecord open; the
     * recognition loop takes over reading from it. Audio read after this point
     * waits in the recorder's own short internal buffer.
     */
    fun stopReader() {
        keepReading.set(false)
        readerThread?.join(1_000)
        readerThread = null
    }

    /** Drains the audio captured while the model was loading. */
    fun takeBufferedAudio(): List<FloatArray> = buffer.drain()

    fun requireAudioRecord(): AudioRecord = requireNotNull(audioRecord) {
        "Early microphone capture was not started"
    }

    /** Closes the microphone. Safe to call multiple times and after a handover. */
    fun release() {
        keepReading.set(false)
        readerThread?.join(1_000)
        readerThread = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
    }

    companion object {
        const val MaxBufferedSeconds = 10
        const val MaxConsecutiveEmptyReads = 20
    }
}

/**
 * Latest-N audio chunk store for the early capture window: when the sample cap
 * is exceeded the oldest chunks are dropped, so the buffer always holds the
 * most recent audio captured during model load.
 */
class BoundedChunkBuffer(private val maxSamples: Int) {
    private val chunks = ArrayDeque<FloatArray>()
    private var samples = 0

    @Synchronized
    fun append(chunk: FloatArray) {
        chunks.addLast(chunk)
        samples += chunk.size
        while (samples > maxSamples && chunks.size > 1) {
            samples -= chunks.removeFirst().size
        }
    }

    @Synchronized
    fun drain(): List<FloatArray> {
        val drained = chunks.toList()
        chunks.clear()
        samples = 0
        return drained
    }

    @Synchronized
    fun totalSamples(): Int = samples
}
