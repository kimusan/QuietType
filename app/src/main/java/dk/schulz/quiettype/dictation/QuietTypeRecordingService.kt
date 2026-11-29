package dk.schulz.quiettype.dictation

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.media.AudioRecord
import android.os.Debug
import android.os.IBinder
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineStream
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineStream
import dk.schulz.quiettype.AppGraph
import dk.schulz.quiettype.BuildConfig
import dk.schulz.quiettype.QuietTypeApplication
import dk.schulz.quiettype.R
import dk.schulz.quiettype.models.AppProfileOverridePolicy
import dk.schulz.quiettype.models.ModelCatalog
import dk.schulz.quiettype.models.ModelRuntimeKind
import dk.schulz.quiettype.models.VoiceModel
import dk.schulz.quiettype.settings.AppSettings
import dk.schulz.quiettype.settings.AppSettingsStore
import dk.schulz.quiettype.settings.DictationInteraction
import dk.schulz.quiettype.util.buildQuietTypeNotification
import dk.schulz.quiettype.util.ensureNotificationChannel
import dk.schulz.quiettype.util.hasMicrophonePermission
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

    // Set by the discard intent; the worker checks it after the capture loop
    // and drops the buffer without decoding.
    @Volatile
    private var discardRequested = false
    private lateinit var settingsStore: AppSettingsStore
    private val graph: AppGraph get() = (application as QuietTypeApplication).graph

    override fun onCreate() {
        super.onCreate()
        settingsStore = graph.settingsStore
        if (BuildConfig.DEBUG) {
            SessionMetrics.sink = { line ->
                Log.d("QuietTypeMetrics", line)
                SessionMetricsHistory.add(line)
            }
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
        if (intent?.action == ActionDiscard) {
            // Discard behaves like stop for the reader/worker, but the worker
            // drops the buffer instead of decoding it. A discard arriving
            // while the final decode already runs simply behaves like stop.
            discardRequested = true
            keepRecording.set(false)
            runCatching { recorder?.stop() }
            when (RecordingSessionLifecycle.stopIntentAction(hasRunningWorker = recordingThread?.isAlive == true)) {
                RecordingSessionLifecycle.StopIntentAction.SignalWorkerAndKeepServiceAlive -> notifyStatus(getString(R.string.dictation_status_discarding))
                RecordingSessionLifecycle.StopIntentAction.StopServiceNow -> stopSelf()
            }
            return START_NOT_STICKY
        }

        if (intent?.action == ActionStop) {
            keepRecording.set(false)
            runCatching { recorder?.stop() }
            when (RecordingSessionLifecycle.stopIntentAction(hasRunningWorker = recordingThread?.isAlive == true)) {
                RecordingSessionLifecycle.StopIntentAction.SignalWorkerAndKeepServiceAlive -> notifyStatus(getString(R.string.dictation_status_processing))
                RecordingSessionLifecycle.StopIntentAction.StopServiceNow -> stopSelf()
            }
            return START_NOT_STICKY
        }

        if (!hasMicrophonePermission()) {
            publishSessionFailed(getString(R.string.mic_permission_needed))
            stopSelf()
            return START_NOT_STICKY
        }

        ensureNotificationChannel()
        startForeground(
            NotificationId,
            buildQuietTypeNotification(
                channelId = ChannelId,
                titleRes = R.string.dictation_notification_title,
                text = getString(R.string.dictation_notification_listening),
                stopActionTextRes = R.string.dictation_notification_stop,
                stopActionIntent = stopActionPendingIntent(),
                discardActionTextRes = R.string.dictation_notification_discard,
                discardActionIntent = discardActionPendingIntent(),
            ),
        )
        startRecognitionSession(originFromIntent(intent), intent?.getStringExtra(ExtraFocusedPackage))
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopRecognitionSession()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission")
    private fun startRecognitionSession(origin: DictationOrigin, focusedPackage: String?) {
        if (recordingThread?.isAlive == true || !hasMicrophonePermission()) return
        val settings = settingsStore.load()
        val catalog = ModelCatalog.default()
        // A per-app profile default applies only when its model is actually
        // runnable — an override pointing at a not-yet-downloaded model falls
        // back to the global selection instead of failing the dictation.
        val model = focusedPackage
            ?.let { AppProfileOverridePolicy.modelFor(settings, catalog, it) }
            ?.takeIf { SherpaRuntimeConfig.canRunDictation(it, File(graph.modelRootDirectory, "${it.id}/runtime")) }
            ?: catalog.modelById(settings.selectedModelId)
        if (model == null) {
            publishSessionFailed(getString(R.string.dictation_failed_no_model))
            stopSelf()
            return
        }
        val runtimeDirectory = File(graph.modelRootDirectory, "${model.id}/runtime")
        if (!SherpaRuntimeConfig.canRunDictation(model, runtimeDirectory)) {
            notifyStatus(getString(R.string.dictation_failed_model_not_ready, model.name))
            publishSessionFailed(getString(R.string.dictation_failed_model_not_ready, model.name))
            stopSelf()
            return
        }

        keepRecording.set(true)
        discardRequested = false
        // Open the microphone before the model loads so the first words are not
        // lost; the early capture hands its recorder and buffered audio to the
        // recognition loop once the recognizer is ready.
        val earlyCapture = EarlyMicrophoneCapture()
        val micOpenStartMs = System.nanoTime() / 1_000_000.0
        if (!earlyCapture.start()) {
            keepRecording.set(false)
            publishSessionFailed(getString(R.string.dictation_failed_mic_open))
            stopSelf()
            return
        }
        val micOpenMs = System.nanoTime() / 1_000_000.0 - micOpenStartMs
        recorder = earlyCapture.requireAudioRecord()
        publishSessionStarted(model.name, origin)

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
                    notifyStatus(getString(R.string.dictation_failed_model_unsupported, model.name))
                    publishSessionFailed(getString(R.string.dictation_failed_model_unsupported, model.name))
                    earlyCapture.release()
                    recorder = null
                }
            }
        }, "QuietTypeSherpaRecognition").apply { start() }
    }

    private fun publishSessionFailed(reason: String) {
        DictationSessionBus.publish(DictationSessionEvent.SessionFailed(reason))
    }

    /**
     * Silence auto-stop applies to toggle-mode dictation only; hold-to-talk is
     * self-limited by the user's press. A VAD load failure degrades to manual
     * stopping rather than failing the session.
     */
    private fun newSpeechEndpointTracker(settings: AppSettings): SpeechEndpointTracker? =
        if (settings.dictationInteraction == DictationInteraction.TapToToggle && settings.silenceAutoStopEnabled) {
            runCatching { SherpaSpeechEndpointTracker(assets) }.getOrNull()
        } else {
            null
        }

    private fun publishSessionStarted(modelName: String, origin: DictationOrigin) {
        DictationSessionBus.publish(DictationSessionEvent.SessionStarted(modelName, origin))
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
        val speechTracker = newSpeechEndpointTracker(settings)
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
            val liveTracker = if (settings.liveSentenceInsertionEnabled) {
                IncrementalLiveTranscriptTracker(
                    maxWindowSamples = SherpaRuntimeConfig.SampleRateHz * IncrementalLiveTranscriptTracker.DefaultMaxWindowSeconds,
                )
            } else {
                null
            }
            val liveDecodePolicy = if (settings.liveSentenceInsertionEnabled) {
                OfflineLiveDecodePolicy(
                    firstDecodeSamples = SherpaRuntimeConfig.SampleRateHz * 2,
                    subsequentDecodeIntervalSamples = SherpaRuntimeConfig.SampleRateHz * 2,
                )
            } else {
                null
            }
            val audioChunks = recordHeldAudio(
                modelName = model.name,
                earlyCapture = earlyCapture,
                recognizer = recognizer,
                liveTracker = liveTracker,
                liveDecodePolicy = liveDecodePolicy,
                speechTracker = speechTracker,
                metrics = metrics,
            )
            if (discardRequested) {
                // The user dragged the mic to discard (or tapped the
                // notification's Discard): the buffer is dropped without a
                // final decode and nothing is inserted.
                DictationSessionBus.publish(DictationSessionEvent.SessionDiscarded)
                return
            }
            if (audioChunks.isEmpty()) {
                publishSessionFailed(getString(R.string.dictation_failed_no_speech))
                return
            }
            broadcastProcessingState(true)
            val finalDecodeStart = metrics.nowMs()
            // Everything before the live tracker's region was already committed
            // (and inserted) live; only the tail region needs a final decode.
            // When the last live decode force-committed right at the stop, the
            // region starts at the final sample and no tail audio remains.
            // Decoding an empty window is invalid input for the sherpa runtime
            // (verified on-host against 1.13.3: the native graph rejects a
            // zero-length shape) and can wedge the worker before the terminal
            // events are published, pinning the overlay at "Thinking". An
            // empty tail has no transcript to add: the session ends through
            // SessionEnded instead.
            val tailStartSamples = liveTracker?.regionStart() ?: 0
            val tailChunks = audioChunksFrom(audioChunks, tailStartSamples)
            val finalTranscript = if (tailChunks.isEmpty()) "" else decodeOfflineTranscript(recognizer, tailChunks)
            metrics.finalDecodeMs = metrics.nowMs() - finalDecodeStart
            val finalDelta = liveTracker?.onFinalTailDecoded(finalTranscript)
            when {
                finalDelta != null -> broadcastFinalTranscript(finalDelta)
                liveTracker != null -> DictationSessionBus.publish(DictationSessionEvent.SessionEnded)
                // Live insertion off: the whole-session transcript never went
                // through the segmenter, so the voice commands map here.
                else -> broadcastFinalTranscript(VoicePunctuation.apply(finalTranscript))
            }
        } catch (error: Throwable) {
            sessionFailed = true
            val reason = getString(R.string.dictation_failed_stopped_template, error.message ?: error::class.java.simpleName)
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
            speechTracker?.close()
            recorder = null
            samplePss(metrics)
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
        val speechTracker = newSpeechEndpointTracker(settings)
        var capturedSamples = 0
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

            // Consume audio from the early-capture reader thread; chunks that
            // arrived while the model was loading are simply first in the queue.
            val activeStream = requireNotNull(stream)
            val activeRecognizer = requireNotNull(recognizer)

            fun feed(chunk: FloatArray) {
                metrics.capturedAudioMs += chunk.size * 1000.0 / SherpaRuntimeConfig.SampleRateHz
                capturedSamples += chunk.size
                activeStream.acceptWaveform(chunk, SherpaRuntimeConfig.SampleRateHz)
                while (activeRecognizer.isReady(activeStream)) {
                    activeRecognizer.decode(activeStream)
                }
                val text = activeRecognizer.getResult(activeStream).text.trim()
                if (text.isNotBlank()) {
                    lastText = text
                    metrics.recordFirstText()
                    liveSegmenter?.nextStableSegment(text)?.let(::broadcastLiveTranscript)
                }
                if (speechTracker != null) {
                    val decision = SilenceAutoStopPolicy.decide(
                        event = speechTracker.process(chunk),
                        hasDetectedSpeech = speechTracker.hasDetectedSpeech,
                        capturedSamples = capturedSamples,
                        maxInitialSilenceSamples = SherpaRuntimeConfig.SampleRateHz * SherpaSpeechEndpointTracker.MaxInitialSilenceSeconds,
                    )
                    if (decision != SilenceAutoStopDecision.KeepRecording) {
                        keepRecording.set(false)
                    }
                }
            }

            notifyStatus(getString(R.string.dictation_status_dictating_template, model.name))
            while (keepRecording.get()) {
                earlyCapture.pollChunk(PollChunkTimeoutMs)?.let(::feed)
            }
            // The user stopped; end the reader, then drain whatever it queued.
            earlyCapture.stopReader()
            while (true) {
                val chunk = earlyCapture.pollChunk(0) ?: break
                feed(chunk)
            }
            if (discardRequested) {
                DictationSessionBus.publish(DictationSessionEvent.SessionDiscarded)
                return
            }
            metrics.droppedAudioMs =
                earlyCapture.droppedSamples() * 1000.0 / SherpaRuntimeConfig.SampleRateHz
            // Avoid a final native decode during service teardown. On the current sherpa
            // Android runtime this path can abort the process after the foreground
            // service is stopped, which also restarts the accessibility overlay. Use
            // the last stable partial result until the runtime path is hardened enough
            // for near-real-time partial insertion.
            val finalText = liveSegmenter?.remainingSegment(lastText)
                // No live insertion: the raw last partial never went through
                // the segmenter, so map voice commands here.
                ?: VoicePunctuation.apply(lastText)
            broadcastFinalTranscript(finalText)
        } catch (error: Throwable) {
            sessionFailed = true
            val reason = getString(R.string.dictation_failed_stopped_template, error.message ?: error::class.java.simpleName)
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
            speechTracker?.close()
            recorder = null
            stream?.release()
            samplePss(metrics)
            metrics.flush()
            broadcastProcessingState(false)
            keepRecording.set(false)
            stopSelf()
        }
    }

    /**
     * Samples process PSS into the session summary in debug builds only, so
     * the on-device benchmark procedure gets a per-model RAM number without
     * adb. Release builds pay nothing and print pss=n/a.
     */
    private fun samplePss(metrics: DictationSessionMetrics) {
        if (!BuildConfig.DEBUG) return
        val info = Debug.MemoryInfo()
        Debug.getMemoryInfo(info)
        metrics.pssMb = info.totalPss / 1024.0
    }

    private fun recordHeldAudio(
        modelName: String,
        earlyCapture: EarlyMicrophoneCapture,
        recognizer: OfflineRecognizer? = null,
        liveTracker: IncrementalLiveTranscriptTracker? = null,
        liveDecodePolicy: OfflineLiveDecodePolicy? = null,
        speechTracker: SpeechEndpointTracker? = null,
        metrics: DictationSessionMetrics,
    ): List<FloatArray> {
        val chunks = mutableListOf<FloatArray>()
        var capturedSamples = 0
        val maxSamples = RecordingBufferPolicy.maxSamples()

        // Appends a chunk under the offline duration cap; false means the cap
        // was reached and recording must stop.
        fun accept(chunk: FloatArray): Boolean {
            val samplesToKeep = RecordingBufferPolicy.samplesToKeep(
                currentSamples = capturedSamples,
                nextSamples = chunk.size,
                maxSamples = maxSamples,
            )
            if (!RecordingBufferPolicy.shouldAcceptMoreSamples(capturedSamples, samplesToKeep, maxSamples)) return false
            chunks += if (samplesToKeep == chunk.size) chunk else chunk.copyOf(samplesToKeep)
            capturedSamples += samplesToKeep
            metrics.capturedAudioMs = capturedSamples * 1000.0 / SherpaRuntimeConfig.SampleRateHz
            return true
        }

        // Consume audio from the early-capture reader thread; chunks that
        // arrived while the model was loading are simply first in the queue.
        notifyStatus(getString(R.string.dictation_status_dictating_template, modelName))
        var capped = false
        while (keepRecording.get()) {
            val chunk = earlyCapture.pollChunk(PollChunkTimeoutMs) ?: continue
            if (!accept(chunk)) {
                capped = true
                notifyStatus(
                    getString(
                        R.string.dictation_status_limit_template,
                        RecordingBufferPolicy.DefaultMaxOfflineDurationSeconds,
                    ),
                )
                keepRecording.set(false)
                break
            }
            if (speechTracker != null) {
                val decision = SilenceAutoStopPolicy.decide(
                    event = speechTracker.process(chunk),
                    hasDetectedSpeech = speechTracker.hasDetectedSpeech,
                    capturedSamples = capturedSamples,
                    maxInitialSilenceSamples = SherpaRuntimeConfig.SampleRateHz * SherpaSpeechEndpointTracker.MaxInitialSilenceSeconds,
                )
                if (decision != SilenceAutoStopDecision.KeepRecording) {
                    keepRecording.set(false)
                    break
                }
            }
            if (
                recognizer != null &&
                liveTracker != null &&
                liveDecodePolicy != null &&
                liveDecodePolicy.onSamplesCaptured(capturedSamples)
            ) {
                // Decode only the current region's audio (since the last live
                // commit) instead of the whole session.
                val fromSamples = liveTracker.regionStart()
                val windowChunks = audioChunksFrom(chunks, fromSamples)
                if (windowChunks.isNotEmpty()) {
                    val decodeStart = metrics.nowMs()
                    val partial = decodeOfflineTranscript(recognizer, windowChunks)
                    metrics.recordLiveDecode(
                        decodeMs = metrics.nowMs() - decodeStart,
                        audioMs = (capturedSamples - fromSamples) * 1000.0 / SherpaRuntimeConfig.SampleRateHz,
                    )
                    liveTracker.onWindowDecoded(partial, windowEndSamples = capturedSamples)?.let {
                        metrics.recordFirstText()
                        broadcastLiveTranscript(it)
                    }
                }
            }
        }
        // The user stopped (or the cap was hit); end the reader, then drain
        // whatever it queued so the utterance tail is not lost.
        earlyCapture.stopReader()
        if (!capped) {
            while (true) {
                val chunk = earlyCapture.pollChunk(0) ?: break
                if (!accept(chunk)) break
            }
        }
        metrics.droppedAudioMs =
            earlyCapture.droppedSamples() * 1000.0 / SherpaRuntimeConfig.SampleRateHz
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
            publishSessionFailed(getString(R.string.dictation_failed_no_speech))
            return
        }
        DictationSessionBus.publish(DictationSessionEvent.FinalTranscript(clean))
        // Every success path ends with a terminal event: observers that set
        // state optimistically (the overlay's "Thinking") must be able to
        // rely on one arriving even when the transcript itself is blank-free.
        DictationSessionBus.publish(DictationSessionEvent.SessionEnded)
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
            getSystemService(NotificationManager::class.java).notify(
                NotificationId,
                buildQuietTypeNotification(
                    channelId = ChannelId,
                    titleRes = R.string.dictation_notification_title,
                    text = message,
                    stopActionTextRes = R.string.dictation_notification_stop,
                    stopActionIntent = stopActionPendingIntent(),
                ),
            )
        }
    }

    private fun ensureNotificationChannel() {
        ensureNotificationChannel(
            channelId = ChannelId,
            nameRes = R.string.dictation_notification_channel_name,
            descriptionRes = R.string.dictation_notification_channel_description,
        )
    }

    private fun originFromIntent(intent: Intent?): DictationOrigin =
        intent?.getStringExtra(ExtraOrigin)
            ?.let { name -> DictationOrigin.entries.firstOrNull { it.name == name } }
            ?: DictationOrigin.Overlay

    private fun stopActionPendingIntent(): PendingIntent = PendingIntent.getService(
        this,
        0,
        stopIntent(this),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun discardActionPendingIntent(): PendingIntent = PendingIntent.getService(
        this,
        1,
        discardIntent(this),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        private const val ChannelId = "quiettype_dictation"
        private const val NotificationId = 1001
        private const val ActionStop = "dk.schulz.quiettype.action.STOP_RECORDING"
        private const val ActionDiscard = "dk.schulz.quiettype.action.DISCARD_RECORDING"
        private const val ExtraOrigin = "dk.schulz.quiettype.extra.DICTATION_ORIGIN"
        private const val ExtraFocusedPackage = "dk.schulz.quiettype.extra.FOCUSED_PACKAGE"

        // How long the decode loop waits for the next mic chunk before
        // re-checking the recording flag.
        private const val PollChunkTimeoutMs = 200L

        // Guards the process-wide trim-memory callback registration; the service
        // can be created and destroyed many times per process lifetime.
        @Volatile
        private var memoryCallbacksRegistered = false

        fun startIntent(
            context: Context,
            origin: DictationOrigin,
            focusedPackage: String? = null,
        ): Intent =
            Intent(context, QuietTypeRecordingService::class.java).apply {
                putExtra(ExtraOrigin, origin.name)
                focusedPackage?.let { putExtra(ExtraFocusedPackage, it) }
            }
        fun stopIntent(context: Context): Intent = Intent(context, QuietTypeRecordingService::class.java).apply {
            action = ActionStop
        }
        fun discardIntent(context: Context): Intent = Intent(context, QuietTypeRecordingService::class.java).apply {
            action = ActionDiscard
        }
    }
}
