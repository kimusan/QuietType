package dk.schulz.quiettype.dictation

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioFormat
import android.media.AudioRecord
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineStream
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineStream
import dk.schulz.quiettype.BuildConfig
import dk.schulz.quiettype.R
import dk.schulz.quiettype.models.ModelCatalog
import dk.schulz.quiettype.models.ModelRuntimeKind
import dk.schulz.quiettype.models.VoiceModel
import dk.schulz.quiettype.settings.AppSettings
import dk.schulz.quiettype.settings.AppSettingsStore
import android.util.Log
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class QuietTypeRecordingService : Service() {
    private val keepRecording = AtomicBoolean(false)

    // Written on the recognition worker thread and read from the main thread when
    // a stop intent arrives; volatile guarantees the stop path sees current values.
    @Volatile
    private var recorder: AudioRecord? = null

    @Volatile
    private var recordingThread: Thread? = null
    private lateinit var settingsStore: AppSettingsStore

    override fun onCreate() {
        super.onCreate()
        settingsStore = AppSettingsStore(this)
        if (BuildConfig.DEBUG) {
            SessionMetrics.sink = { line -> Log.d("QuietTypeMetrics", line) }
        }
        registerMemoryPressureEviction()
    }

    /**
     * Frees the resident recognizer when the system is under memory pressure.
     * Registered on the application context so it survives service teardown.
     */
    private fun registerMemoryPressureEviction() {
        if (memoryCallbacksRegistered) return
        memoryCallbacksRegistered = true
        applicationContext.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
                    RecognizerResidency.shared.evictAll()
                }
            }

            override fun onLowMemory() {
                RecognizerResidency.shared.evictAll()
            }

            override fun onConfigurationChanged(newConfig: Configuration) {}
        })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ActionStop) {
            keepRecording.set(false)
            runCatching { recorder?.stop() }
            when (RecordingSessionLifecycle.stopIntentAction(hasRunningWorker = recordingThread?.isAlive == true)) {
                RecordingSessionLifecycle.StopIntentAction.SignalWorkerAndKeepServiceAlive -> notifyStatus("Processing QuietType dictation locally.")
                RecordingSessionLifecycle.StopIntentAction.StopServiceNow -> stopSelf()
            }
            return START_NOT_STICKY
        }

        if (!hasMicrophonePermission()) {
            publishSessionFailed("Allow microphone in QuietType before dictating.")
            stopSelf()
            return START_NOT_STICKY
        }

        ensureNotificationChannel()
        startForeground(NotificationId, buildNotification("Listening locally with QuietType."))
        startRecognitionSession()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopRecognitionSession()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission")
    private fun startRecognitionSession() {
        if (recordingThread?.isAlive == true || !hasMicrophonePermission()) return
        val model = ModelCatalog.default().modelById(settingsStore.load().selectedModelId)
        if (model == null) {
            publishSessionFailed("No dictation model is selected. Pick one on the Models screen.")
            stopSelf()
            return
        }
        val runtimeDirectory = File(filesDir, "models/${model.id}/runtime")
        if (!SherpaRuntimeConfig.canRunDictation(model, runtimeDirectory)) {
            notifyStatus("Download and prepare ${model.name} before dictating.")
            publishSessionFailed("Download and prepare ${model.name} before dictating.")
            stopSelf()
            return
        }

        keepRecording.set(true)
        val settings = settingsStore.load()

        // Open the microphone before the model loads so the first words are not
        // lost; the early capture hands its recorder and buffered audio to the
        // recognition loop once the recognizer is ready.
        val earlyCapture = EarlyMicrophoneCapture()
        val micOpenStartMs = System.nanoTime() / 1_000_000.0
        if (!earlyCapture.start()) {
            keepRecording.set(false)
            publishSessionFailed("Could not open microphone for QuietType.")
            stopSelf()
            return
        }
        val micOpenMs = System.nanoTime() / 1_000_000.0 - micOpenStartMs
        recorder = earlyCapture.requireAudioRecord()
        publishSessionStarted(model.name)

        recordingThread = Thread({
            when (model.runtime.kind) {
                ModelRuntimeKind.SherpaOnnxOfflineTransducer,
                ModelRuntimeKind.SherpaOnnxOfflineCtc,
                ModelRuntimeKind.SherpaOnnxOfflineWhisper -> runOfflineTransducerLoop(
                    model = model,
                    settings = settings,
                    runtimeDirectory = runtimeDirectory,
                    earlyCapture = earlyCapture,
                    micOpenMs = micOpenMs,
                )
                ModelRuntimeKind.SherpaOnnxStreamingTransducer -> runOnlineStreamingLoop(
                    model = model,
                    settings = settings,
                    runtimeDirectory = runtimeDirectory,
                    earlyCapture = earlyCapture,
                    micOpenMs = micOpenMs,
                )
                else -> {
                    notifyStatus("${model.name} is not supported for dictation yet.")
                    publishSessionFailed("${model.name} is not supported for dictation yet.")
                    earlyCapture.release()
                }
            }
        }, "QuietTypeSherpaRecognition").apply { start() }
    }

    private fun publishSessionFailed(reason: String) {
        DictationSessionBus.publish(DictationSessionEvent.SessionFailed(reason))
    }

    private fun publishSessionStarted(modelName: String) {
        DictationSessionBus.publish(DictationSessionEvent.SessionStarted(modelName))
    }

    @SuppressLint("MissingPermission")
    private fun runOfflineTransducerLoop(
        model: VoiceModel,
        settings: AppSettings,
        runtimeDirectory: File,
        earlyCapture: EarlyMicrophoneCapture,
        micOpenMs: Double,
    ) {
        var recognizer: OfflineRecognizer? = null
        var sessionFailed = false
        val cacheKey = "${model.id}|${settings.preferredWhisperLanguage}"
        val metrics = DictationSessionMetrics()
        metrics.modelName = model.name
        metrics.micOpenMs = micOpenMs
        try {
            recognizer = RecognizerResidency.shared.acquire(cacheKey) as? OfflineRecognizer
            if (recognizer == null) {
                val modelLoadStart = metrics.nowMs()
                recognizer = OfflineRecognizer(
                    assetManager = null,
                    config = SherpaRuntimeConfig.buildOfflineRecognizerConfig(
                        model = model,
                        runtimeDirectory = runtimeDirectory,
                        preferredWhisperLanguage = settings.preferredWhisperLanguage,
                    ),
                )
                metrics.modelLoadMs = metrics.nowMs() - modelLoadStart
            }
            val liveCoordinator = if (settings.liveSentenceInsertionEnabled) OfflineLiveTranscriptCoordinator() else null
            val liveDecodePolicy = if (settings.liveSentenceInsertionEnabled) {
                OfflineLiveDecodePolicy(
                    firstDecodeSamples = SherpaRuntimeConfig.SampleRateHz * 2,
                    subsequentDecodeIntervalSamples = SherpaRuntimeConfig.SampleRateHz * 2,
                )
            } else {
                null
            }
            earlyCapture.stopReader()
            val audioChunks = recordHeldAudio(
                modelName = model.name,
                audioRecord = earlyCapture.requireAudioRecord(),
                bufferedChunks = earlyCapture.takeBufferedAudio(),
                recognizer = recognizer,
                liveCoordinator = liveCoordinator,
                liveDecodePolicy = liveDecodePolicy,
                metrics = metrics,
            )
            if (audioChunks.isEmpty()) {
                publishSessionFailed("QuietType heard no speech to transcribe.")
                return
            }
            broadcastProcessingState(true)
            val finalDecodeStart = metrics.nowMs()
            val finalTranscript = decodeOfflineTranscript(recognizer, audioChunks)
            metrics.finalDecodeMs = metrics.nowMs() - finalDecodeStart
            val finalDelta = liveCoordinator?.onFinalTranscript(finalTranscript) ?: finalTranscript
            broadcastFinalTranscript(finalDelta)
        } catch (error: Throwable) {
            sessionFailed = true
            val reason = "QuietType dictation stopped: ${error.message ?: error::class.java.simpleName}."
            notifyStatus(reason)
            publishSessionFailed(reason)
        } finally {
            val resident = recognizer
            if (resident != null && !sessionFailed) {
                RecognizerResidency.shared.retain(cacheKey, resident) { (it as OfflineRecognizer).release() }
            } else {
                resident?.release()
            }
            earlyCapture.release()
            metrics.flush()
            broadcastProcessingState(false)
            keepRecording.set(false)
            stopSelf()
        }
    }

    @SuppressLint("MissingPermission")
    private fun runOnlineStreamingLoop(
        model: VoiceModel,
        settings: AppSettings,
        runtimeDirectory: File,
        earlyCapture: EarlyMicrophoneCapture,
        micOpenMs: Double,
    ) {
        var recognizer: OnlineRecognizer? = null
        var stream: OnlineStream? = null
        var lastText = ""
        var sessionFailed = false
        val cacheKey = model.id
        val liveSegmenter = if (settings.liveSentenceInsertionEnabled) LiveTranscriptSegmenter() else null
        val metrics = DictationSessionMetrics()
        metrics.modelName = model.name
        metrics.micOpenMs = micOpenMs
        try {
            recognizer = RecognizerResidency.shared.acquire(cacheKey) as? OnlineRecognizer
            if (recognizer == null) {
                val modelLoadStart = metrics.nowMs()
                recognizer = OnlineRecognizer(
                    assetManager = null,
                    config = SherpaRuntimeConfig.buildOnlineRecognizerConfig(
                        model = model,
                        runtimeDirectory = runtimeDirectory,
                    ),
                )
                metrics.modelLoadMs = metrics.nowMs() - modelLoadStart
            }
            stream = recognizer.createStream()
            earlyCapture.stopReader()
            val audioRecord = earlyCapture.requireAudioRecord()
            val minBufferSize = AudioRecord.getMinBufferSize(
                SherpaRuntimeConfig.SampleRateHz,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(SherpaRuntimeConfig.SampleRateHz / 5)
            val shortBuffer = ShortArray(minBufferSize / 2)

            // Replay speech captured while the model was loading into the
            // stream before continuing with live audio.
            earlyCapture.takeBufferedAudio().forEach { chunk ->
                metrics.capturedAudioMs += chunk.size * 1000.0 / SherpaRuntimeConfig.SampleRateHz
                stream.acceptWaveform(chunk, SherpaRuntimeConfig.SampleRateHz)
            }
            audioRecord.startRecording()
            notifyStatus("QuietType is dictating with ${model.name}.")
            while (keepRecording.get()) {
                val read = audioRecord.read(shortBuffer, 0, shortBuffer.size)
                if (read <= 0) continue
                val floatSamples = FloatArray(read) { index -> shortBuffer[index] / Short.MAX_VALUE.toFloat() }
                metrics.capturedAudioMs += read * 1000.0 / SherpaRuntimeConfig.SampleRateHz
                stream.acceptWaveform(floatSamples, SherpaRuntimeConfig.SampleRateHz)
                while (recognizer.isReady(stream)) {
                    recognizer.decode(stream)
                }
                val text = recognizer.getResult(stream).text.trim()
                if (text.isNotBlank()) {
                    lastText = text
                    metrics.recordFirstText()
                    liveSegmenter?.nextStableSegment(text)?.let(::broadcastLiveTranscript)
                }
            }
            // Avoid a final native decode during service teardown. On the current sherpa
            // Android runtime this path can abort the process after the foreground
            // service is stopped, which also restarts the accessibility overlay. Use
            // the last stable partial result until the runtime path is hardened enough
            // for near-real-time partial insertion.
            val finalText = liveSegmenter?.remainingSegment(lastText) ?: lastText
            broadcastFinalTranscript(finalText)
        } catch (error: Throwable) {
            sessionFailed = true
            val reason = "QuietType dictation stopped: ${error.message ?: error::class.java.simpleName}."
            notifyStatus(reason)
            publishSessionFailed(reason)
        } finally {
            val resident = recognizer
            if (resident != null && !sessionFailed) {
                RecognizerResidency.shared.retain(cacheKey, resident) { (it as OnlineRecognizer).release() }
            } else {
                resident?.release()
            }
            earlyCapture.release()
            stream?.release()
            metrics.flush()
            broadcastProcessingState(false)
            keepRecording.set(false)
            stopSelf()
        }
    }

    @SuppressLint("MissingPermission")
    private fun recordHeldAudio(
        modelName: String,
        audioRecord: AudioRecord,
        bufferedChunks: List<FloatArray>,
        recognizer: OfflineRecognizer? = null,
        liveCoordinator: OfflineLiveTranscriptCoordinator? = null,
        liveDecodePolicy: OfflineLiveDecodePolicy? = null,
        metrics: DictationSessionMetrics,
    ): List<FloatArray> {
        val minBufferSize = AudioRecord.getMinBufferSize(
            SherpaRuntimeConfig.SampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(SherpaRuntimeConfig.SampleRateHz / 5)
        val chunks = mutableListOf<FloatArray>()
        var capturedSamples = 0
        val maxSamples = RecordingBufferPolicy.maxSamples()

        // Seed with speech captured while the model was loading, respecting the
        // same offline duration cap as live audio.
        bufferedChunks.forEach { chunk ->
            val samplesToKeep = RecordingBufferPolicy.samplesToKeep(
                currentSamples = capturedSamples,
                nextSamples = chunk.size,
                maxSamples = maxSamples,
            )
            if (!RecordingBufferPolicy.shouldAcceptMoreSamples(capturedSamples, samplesToKeep, maxSamples)) return@forEach
            chunks += if (samplesToKeep == chunk.size) chunk else chunk.copyOf(samplesToKeep)
            capturedSamples += samplesToKeep
        }
        metrics.capturedAudioMs = capturedSamples * 1000.0 / SherpaRuntimeConfig.SampleRateHz

        try {
            val shortBuffer = ShortArray(minBufferSize / 2)
            audioRecord.startRecording()
            notifyStatus("QuietType is dictating with $modelName.")
            while (keepRecording.get()) {
                val read = audioRecord.read(shortBuffer, 0, shortBuffer.size)
                if (read <= 0) continue
                val samplesToKeep = RecordingBufferPolicy.samplesToKeep(
                    currentSamples = capturedSamples,
                    nextSamples = read,
                    maxSamples = maxSamples,
                )
                if (!RecordingBufferPolicy.shouldAcceptMoreSamples(capturedSamples, samplesToKeep, maxSamples)) {
                    notifyStatus("QuietType reached the ${RecordingBufferPolicy.DefaultMaxOfflineDurationSeconds}-second offline dictation limit. Processing locally.")
                    keepRecording.set(false)
                    break
                }
                chunks += FloatArray(samplesToKeep) { index -> shortBuffer[index] / Short.MAX_VALUE.toFloat() }
                capturedSamples += samplesToKeep
                metrics.capturedAudioMs = capturedSamples * 1000.0 / SherpaRuntimeConfig.SampleRateHz
                if (
                    recognizer != null &&
                    liveCoordinator != null &&
                    liveDecodePolicy != null &&
                    liveDecodePolicy.onSamplesCaptured(capturedSamples)
                ) {
                    val decodeStart = metrics.nowMs()
                    val partial = decodeOfflineTranscript(recognizer, chunks)
                    metrics.recordLiveDecode(
                        decodeMs = metrics.nowMs() - decodeStart,
                        audioMs = metrics.capturedAudioMs,
                    )
                    liveCoordinator.onPartialTranscript(partial)?.let {
                        metrics.recordFirstText()
                        broadcastLiveTranscript(it)
                    }
                }
                if (capturedSamples >= maxSamples) {
                    notifyStatus("QuietType reached the ${RecordingBufferPolicy.DefaultMaxOfflineDurationSeconds}-second offline dictation limit. Processing locally.")
                    keepRecording.set(false)
                    break
                }
            }
        } finally {
            runCatching { audioRecord.stop() }
            audioRecord.release()
            if (recorder === audioRecord) recorder = null
        }
        return chunks
    }

    private fun stopRecognitionSession() {
        keepRecording.set(false)
        runCatching { recorder?.stop() }
        recordingThread?.join(3_000)
        if (recordingThread?.isAlive != true) {
            recordingThread = null
        }
    }

    private fun decodeOfflineTranscript(recognizer: OfflineRecognizer, audioChunks: List<FloatArray>): String {
        var stream: OfflineStream? = null
        return try {
            stream = recognizer.createStream()
            audioChunks.forEach { chunk ->
                stream.acceptWaveform(chunk, SherpaRuntimeConfig.SampleRateHz)
            }
            recognizer.decode(stream)
            recognizer.getResult(stream).text.trim()
        } finally {
            stream?.release()
        }
    }

    private fun broadcastFinalTranscript(transcript: String) {
        val clean = DictationTranscriptContract.cleanFinalTranscript(transcript)
        if (clean == null) {
            // A blank final transcript still terminates the session; publish a
            // terminal event so observers never stay stuck in a processing state.
            publishSessionFailed("QuietType heard no speech to transcribe.")
            return
        }
        DictationSessionBus.publish(DictationSessionEvent.FinalTranscript(clean))
    }

    private fun broadcastLiveTranscript(transcript: String) {
        val clean = DictationTranscriptContract.cleanLiveTranscript(transcript) ?: return
        DictationSessionBus.publish(DictationSessionEvent.LiveTranscript(clean))
    }

    private fun broadcastProcessingState(isProcessing: Boolean) {
        DictationSessionBus.publish(DictationSessionEvent.ProcessingStateChanged(isProcessing))
    }

    private fun notifyStatus(message: String) {
        ensureNotificationChannel()
        runCatching {
            getSystemService(NotificationManager::class.java).notify(NotificationId, buildNotification(message))
        }
    }

    private fun hasMicrophonePermission(): Boolean = ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED

    private fun buildNotification(message: String): Notification = NotificationCompat.Builder(this, ChannelId)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle("QuietType dictation")
        .setContentText(message)
        .setOngoing(true)
        .setSilent(true)
        .build()

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        val existing = manager.getNotificationChannel(ChannelId)
        if (existing == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    ChannelId,
                    "QuietType dictation",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Shows when QuietType microphone capture is active."
                },
            )
        }
    }

    companion object {
        private const val ChannelId = "quiettype_dictation"
        private const val NotificationId = 1001
        private const val ActionStop = "dk.schulz.quiettype.action.STOP_RECORDING"

        // Guards the process-wide trim-memory callback registration; the service
        // can be created and destroyed many times per process lifetime.
        @Volatile
        private var memoryCallbacksRegistered = false

        fun startIntent(context: Context): Intent = Intent(context, QuietTypeRecordingService::class.java)
        fun stopIntent(context: Context): Intent = Intent(context, QuietTypeRecordingService::class.java).apply {
            action = ActionStop
        }
    }
}
