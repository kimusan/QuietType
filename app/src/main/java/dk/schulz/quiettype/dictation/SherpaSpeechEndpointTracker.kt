package dk.schulz.quiettype.dictation

import android.content.res.AssetManager
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig

/**
 * Speech endpoint tracking backed by the bundled silero-vad int8 model via
 * the sherpa-onnx runtime. The native VAD closes a segment once speech is
 * followed by [DefaultMinSilenceDurationSeconds] of silence; a closed
 * segment is reported as [SpeechEndpointEvent.SpeechEnded].
 */
class SherpaSpeechEndpointTracker(
    assetManager: AssetManager?,
    minSilenceDurationSeconds: Float = DefaultMinSilenceDurationSeconds,
    private val vad: Vad = Vad(
        assetManager,
        VadModelConfig(
            sileroVadModelConfig = SileroVadModelConfig(
                model = ModelAssetName,
                threshold = DefaultThreshold,
                minSilenceDuration = minSilenceDurationSeconds,
                minSpeechDuration = DefaultMinSpeechDurationSeconds,
                // Keep well above the recording cap so a completed segment
                // always means real silence, never a force-close mid-speech.
                maxSpeechDuration = DefaultMaxSpeechDurationSeconds,
            ),
        ),
    ),
) : SpeechEndpointTracker {
    private val windows = PcmWindowAssembler(WindowSize)
    override var hasDetectedSpeech = false
        private set

    override fun process(chunk: FloatArray): SpeechEndpointEvent {
        var event = SpeechEndpointEvent.Listening
        windows.offer(chunk) { window ->
            vad.acceptWaveform(window)
            if (vad.isSpeechDetected()) hasDetectedSpeech = true
            if (!vad.empty()) {
                vad.pop()
                event = SpeechEndpointEvent.SpeechEnded
            }
        }
        return event
    }

    override fun reset() {
        windows.reset()
        hasDetectedSpeech = false
        vad.reset()
    }

    override fun close() {
        vad.release()
    }

    companion object {
        const val ModelAssetName = "silero_vad.int8.onnx"
        const val WindowSize = 512
        const val DefaultThreshold = 0.5f
        const val DefaultMinSilenceDurationSeconds = 2.0f
        const val DefaultMinSpeechDurationSeconds = 0.25f
        const val DefaultMaxSpeechDurationSeconds = 90.0f

        /** Ambient recording without any speech stops after this many seconds. */
        const val MaxInitialSilenceSeconds = 10
    }
}
