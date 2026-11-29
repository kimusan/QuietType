package dk.schulz.quiettype.accessibility

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.PixelFormat
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import dk.schulz.quiettype.AppGraph
import dk.schulz.quiettype.QuietTypeApplication
import dk.schulz.quiettype.R
import dk.schulz.quiettype.correction.CorrectionExecutionResult
import dk.schulz.quiettype.correction.CorrectionPipeline
import dk.schulz.quiettype.correction.LlamaModelCorrectionEngine
import dk.schulz.quiettype.dictation.DictationCommand
import dk.schulz.quiettype.dictation.DictationInteractionController
import dk.schulz.quiettype.dictation.DictationOrigin
import dk.schulz.quiettype.dictation.DiscardGesturePolicy
import dk.schulz.quiettype.dictation.DictationSessionBus
import dk.schulz.quiettype.dictation.DictationSessionEvent
import dk.schulz.quiettype.dictation.LiveInsertCoalescer
import dk.schulz.quiettype.dictation.QuietTypeRecordingService
import dk.schulz.quiettype.history.DictationHistoryStore
import dk.schulz.quiettype.settings.AppSettingsStore
import dk.schulz.quiettype.settings.DictationInteraction
import dk.schulz.quiettype.settings.OverlayColorPreset
import dk.schulz.quiettype.util.buildQuietTypeNotification
import dk.schulz.quiettype.util.ensureNotificationChannel
import dk.schulz.quiettype.util.hasMicrophonePermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class QuietTypeAccessibilityService : AccessibilityService() {
    private val graph: AppGraph get() = (application as QuietTypeApplication).graph
    private lateinit var settingsStore: AppSettingsStore
    private lateinit var historyStore: DictationHistoryStore
    private lateinit var windowManager: WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    // Service-scoped so Fix work dies with the service instead of leaking
    // past onDestroy the way a bare Thread would.
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val correctionPipeline by lazy {
        CorrectionPipeline(
            modelRootDirectory = graph.correctionModelRootDirectory,
            llamaEngine = LlamaModelCorrectionEngine(applicationContext),
        )
    }
    private var isDictationRecording = false
    private var isDictationProcessing = false
    private var isCorrectionRunning = false
    private var lastDetection: FocusedFieldDetection? = null
    private var lastFocusedSnapshot: FocusedFieldSnapshot? = null
    // The field whose sensitive-hide toast was already shown; reset when a
    // normal field shows the overlay again, so the toast re-fires on the
    // next sensitive field.
    private var surfacingTarget: FocusedFieldSnapshot? = null
    // Packages already offered the keyboard switch after an insertion
    // failure; in-memory so the offer re-appears after a service restart.
    private val imeSwitchOfferedPackages = mutableSetOf<String>()
    private val overlayController: OverlayViewController by lazy {
        OverlayViewController(
            context = this,
            windowManager = windowManager,
            layoutParamsFactory = ::overlayLayoutParams,
            presentationFactory = ::currentOverlayPresentation,
            dragTouchListenerFactory = {
                OverlayMoveTouchListener(
                    windowManager = windowManager,
                    density = resources.displayMetrics.density,
                    onMoved = ::persistOverlayPosition,
                )
            },
            dictationTouchListenerFactory = {
                OverlayDictationTouchListener(
                    onDictationCommand = ::handleDictationCommand,
                    interaction = { settingsStore.load().dictationInteraction },
                    isRecording = { isDictationRecording },
                    onDiscardHintChanged = { active -> overlayController.setDiscardHintActive(active) },
                    density = resources.displayMetrics.density,
                )
            },
            onFixClicked = ::correctFocusedFieldText,
            onHideClicked = ::confirmHideCurrentTarget,
        )
    }
    private val liveInsertCoalescer by lazy {
        LiveInsertCoalescer(
            coalesceMs = LiveInsertCoalescer.DefaultCoalesceMs,
            post = { runnable, delayMs -> mainHandler.postDelayed(runnable, delayMs) },
            cancel = { runnable -> mainHandler.removeCallbacks(runnable) },
            insert = { text ->
                // Snapshots bracket every live insert so a discarded session
                // can restore exactly the pre-session field text.
                if (liveSessionStartFieldText == null) {
                    liveSessionStartFieldText = currentFocusedFieldText()
                }
                insertTranscriptIntoFocusedField(text, recordHistory = false)
                liveLastFieldText = currentFocusedFieldText()
            },
        )
    }
    // Field text before the first live insert of the session and after the
    // most recent one; reset on SessionStarted. A discard restores the start
    // snapshot only while the field still equals the last snapshot — any
    // user edit in between means the text is no longer ours to rewrite.
    private var liveSessionStartFieldText: String? = null
    private var liveLastFieldText: String? = null

    private fun currentFocusedFieldText(): String? {
        val focusedNode = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return null
        try {
            return focusedNode.text?.toString()
        } finally {
            focusedNode.recycle()
        }
    }

    // Origin of the in-flight session; only the surface that started a
    // dictation may insert its text. An IME session (the QuietType keyboard
    // commits through its InputConnection) must not be double-inserted here,
    // and its live text must not be coalesced into the field either.
    private var sessionOrigin: DictationOrigin? = null

    private val sessionEventListener: (DictationSessionEvent) -> Unit = { event ->
        when (event) {
            is DictationSessionEvent.SessionStarted -> {
                sessionOrigin = event.origin
                isDictationRecording = event.origin != DictationOrigin.Ime
                isDictationProcessing = false
                liveSessionStartFieldText = null
                liveLastFieldText = null
                keepActiveOverlayVisible()
            }
            is DictationSessionEvent.SessionDiscarded -> {
                if (sessionOrigin != DictationOrigin.Ime) {
                    isDictationRecording = false
                    isDictationProcessing = false
                    // The pending coalesced text is part of what was discarded.
                    liveInsertCoalescer.discard()
                    restoreFieldBeforeLiveInserts()
                    vibrateFeedback(success = false)
                    showToast(getString(R.string.dictation_discarded))
                }
                keepActiveOverlayVisible()
            }
            is DictationSessionEvent.SessionFailed -> {
                if (sessionOrigin != DictationOrigin.Ime) {
                    // Insert any coalesced live text before reporting the failure
                    // so already-recognized words are not lost.
                    liveInsertCoalescer.flushNow()
                    isDictationRecording = false
                    isDictationProcessing = false
                    keepActiveOverlayVisible()
                    vibrateFeedback(success = false)
                    showToast(event.reason)
                }
            }
            is DictationSessionEvent.ProcessingStateChanged -> {
                if (sessionOrigin != DictationOrigin.Ime) {
                    isDictationProcessing = event.isProcessing
                    keepActiveOverlayVisible()
                }
            }
            is DictationSessionEvent.FinalTranscript -> {
                if (sessionOrigin != DictationOrigin.Ime) {
                    isDictationProcessing = false
                    keepActiveOverlayVisible()
                    // Order matters: coalesced live text precedes the final delta.
                    liveInsertCoalescer.flushNow()
                    insertTranscriptIntoFocusedField(event.transcript, recordHistory = true)
                }
            }
            is DictationSessionEvent.LiveTranscript ->
                if (sessionOrigin != DictationOrigin.Ime) {
                    liveInsertCoalescer.onLiveSegment(event.transcript)
                }

            is DictationSessionEvent.SessionEnded -> {
                if (sessionOrigin != DictationOrigin.Ime) {
                    // Everything was committed live; insert whatever is still
                    // coalesced before clearing the recording state.
                    liveInsertCoalescer.flushNow()
                    isDictationRecording = false
                    isDictationProcessing = false
                    keepActiveOverlayVisible()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        settingsStore = graph.settingsStore
        historyStore = graph.historyStore
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        DictationSessionBus.addListener(sessionEventListener)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        showServiceReadyNotification()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !event.isFocusRelevant()) {
            return
        }

        val node = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: event.source
        if (node == null) {
            if (isDictationRecording || isDictationProcessing) {
                keepActiveOverlayVisible()
            } else {
                hideOverlay()
                lastDetection = null
                lastFocusedSnapshot = null
            }
            return
        }

        try {
            val snapshot = node.toFocusedFieldSnapshot(
                eventPackageName = event.packageName?.toString(),
                eventClassName = event.className?.toString(),
            )
            val detection = FocusedFieldDetector.detect(
                snapshot = snapshot,
                settings = settingsStore.load(),
            )
            lastDetection = detection
            lastFocusedSnapshot = snapshot

            if (detection.shouldShowOverlay) {
                surfacingTarget = null
                showOrUpdateOverlay()
            } else if (isDictationRecording || isDictationProcessing) {
                keepActiveOverlayVisible()
            } else {
                hideOverlay()
                surfaceHideReason(detection)
            }
        } finally {
            node.recycle()
        }
    }

    override fun onInterrupt() {
        hideOverlay()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        hideOverlay()
        stopDictationRecording()
        liveInsertCoalescer.discard()
        runCatching { correctionPipeline.close() }
        DictationSessionBus.removeListener(sessionEventListener)
        cancelServiceReadyNotification()
        super.onDestroy()
    }

    private fun showOrUpdateOverlay() {
        overlayController.showOrUpdate()
    }

    /**
     * The mic silently vanishing on password/code fields was the single most
     * confusing piece of overlay feedback: users assumed the app died. The
     * toast fires once per field (reset when a normal field shows the
     * overlay again) so repeated focus events on the same field do not spam.
     */
    private fun surfaceHideReason(detection: FocusedFieldDetection) {
        if (detection.hideReason != FocusedFieldHideReason.SensitiveField) return
        val target = lastFocusedSnapshot ?: return
        if (surfacingTarget == target) return
        surfacingTarget = target
        showToast(getString(R.string.overlay_hidden_sensitive_field))
    }

    private fun hideOverlay() {
        hideOverlay(stopRecording = true)
    }

    private fun hideOverlay(stopRecording: Boolean) {
        if (stopRecording) stopDictationRecording()
        overlayController.hide()
    }

    private fun keepActiveOverlayVisible() {
        if (lastDetection != null) {
            overlayController.updateIfAttached()
        }
    }

    private fun currentOverlayPresentation(): OverlayPresentation {
        val settings = settingsStore.load()
        val state = currentOverlayState()
        return OverlayPresentation(
            label = getString(QuietTypeAccessibilityPresentation.overlayLabel(state = state)),
            color = overlayColorFor(state, settings.overlayColorPreset),
        )
    }

    private fun confirmHideCurrentTarget() {
        val target = lastFocusedSnapshot?.let(HiddenFieldTarget::bestFor)
        if (target == null) {
            showToast(getString(R.string.hide_unidentified_field))
            return
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.hide_dialog_title))
            .setMessage(getString(R.string.hide_dialog_message, target.displayName))
            .setNegativeButton(getString(R.string.hide_dialog_cancel), null)
            .setPositiveButton(getString(R.string.hide_dialog_confirm)) { _, _ ->
                val settings = settingsStore.load()
                if (settings.hiddenTargets.none { it == target }) {
                    settingsStore.save(settings.copy(hiddenTargets = settings.hiddenTargets + target))
                }
                hideOverlay(stopRecording = true)
                showToast(getString(R.string.hide_done, target.displayName))
            }
            .create()
        dialog.window?.setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
        dialog.show()
    }

    private fun correctFocusedFieldText() {
        // One correction at a time: a second Fix tap while the pipeline is
        // running must not spawn a concurrent rewrite of the same field.
        if (isCorrectionRunning) {
            return
        }
        // Fix and live insertion both write the field with ACTION_SET_TEXT;
        // a correction computed from pre-insert text would silently swallow
        // text inserted while it runs. Wait for the dictation to finish.
        if (isDictationRecording || isDictationProcessing) {
            showToast(getString(R.string.correction_dictation_in_progress))
            return
        }
        val focusedNode = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focusedNode == null) {
            showToast(getString(R.string.no_editable_field_focused))
            return
        }

        val snapshot = focusedNode.toFocusedFieldSnapshot(
            eventPackageName = focusedNode.packageName?.toString(),
            eventClassName = focusedNode.className?.toString(),
        )
        val originalText = focusedNode.text?.toString().orEmpty()
        val request = TextCorrectionRequest(
            focusedField = snapshot,
            existingText = originalText,
            hintText = focusedNode.hintText?.toString(),
            selectionStart = focusedNode.textSelectionStart,
            selectionEnd = focusedNode.textSelectionEnd,
        )
        focusedNode.recycle()
        val settings = settingsStore.load()

        isCorrectionRunning = true
        keepActiveOverlayVisible()
        showToast(getString(R.string.fixing_focused_text))

        serviceScope.launch {
            val result = correctionPipeline.correct(request, settings)
            mainHandler.post {
                applyCorrectionResult(
                    result = result,
                    originalSnapshot = snapshot,
                    originalText = originalText,
                )
            }
        }
    }

    private fun applyCorrectionResult(
        result: CorrectionExecutionResult,
        originalSnapshot: FocusedFieldSnapshot,
        originalText: String,
    ) {
        try {
            when (result) {
                is CorrectionExecutionResult.Blocked -> {
                    vibrateFeedback(success = false)
                    showToast(getString(R.string.correction_failed_template, blockReasonText(result.draft.blockReason)))
                    return
                }

                is CorrectionExecutionResult.Corrected -> {
                    val draft = result.draft
                    if (!draft.canCorrect) {
                        vibrateFeedback(success = false)
                        showToast(getString(R.string.correction_failed_template, blockReasonText(draft.blockReason)))
                        return
                    }

                    val focusedNode = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                    if (focusedNode == null) {
                        vibrateFeedback(success = false)
                        showToast(getString(R.string.correction_finished_no_field))
                        return
                    }

                    try {
                        val currentSnapshot = focusedNode.toFocusedFieldSnapshot(
                            eventPackageName = focusedNode.packageName?.toString(),
                            eventClassName = focusedNode.className?.toString(),
                        )
                        if (!currentSnapshot.matchesCorrectionTarget(originalSnapshot)) {
                            vibrateFeedback(success = false)
                            showToast(getString(R.string.correction_field_changed))
                            return
                        }
                        // The correction was computed from [originalText]; any
                        // edit that landed while the model ran (a racing live
                        // insert, the user typing) must not be overwritten.
                        if (focusedNode.text?.toString().orEmpty() != originalText) {
                            vibrateFeedback(success = false)
                            showToast(getString(R.string.correction_field_changed))
                            return
                        }

                        val arguments = Bundle().apply {
                            putCharSequence(
                                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                                draft.textToSet,
                            )
                        }
                        if (focusedNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)) {
                            draft.cursorPosition?.let { cursor ->
                                val selectionArguments = Bundle().apply {
                                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor)
                                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor)
                                }
                                focusedNode.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selectionArguments)
                            }
                            showToast(
                                when {
                                    result.usedFallback && result.attemptedModelName != null ->
                                        getString(R.string.correction_fallback_template, result.attemptedModelName, result.backendLabel)
                                    else -> getString(R.string.corrected_with_template, result.backendLabel)
                                },
                            )
                        } else {
                            vibrateFeedback(success = false)
                            showToast(getString(R.string.correction_not_supported))
                        }
                    } finally {
                        focusedNode.recycle()
                    }
                }
            }
        } finally {
            isCorrectionRunning = false
            keepActiveOverlayVisible()
        }
    }

    private fun FocusedFieldSnapshot.matchesCorrectionTarget(other: FocusedFieldSnapshot): Boolean {
        return packageName == other.packageName &&
            className == other.className &&
            viewIdResourceName == other.viewIdResourceName
    }

    /**
     * One insertion attempt for [transcript] into the focused field, verified
     * by reading the field back afterwards. Sensitive-field blocking stays
     * terminal — the transcript must NOT go to the clipboard in that case,
     * or the block would be trivially bypassable.
     */
    private sealed interface InsertAttempt {
        data class Readback(val value: InsertionReadback) : InsertAttempt
        data class Blocked(val reason: TextInsertionBlockReason) : InsertAttempt
        data object Failed : InsertAttempt
    }

    private fun insertTranscriptIntoFocusedField(transcript: String, recordHistory: Boolean) {
        var attempt = attemptInsertIntoFocusedField(transcript)
        if (attempt == InsertAttempt.Failed ||
            attempt == InsertAttempt.Readback(InsertionReadback.FieldUnchanged)
        ) {
            // Nothing landed: one retry on a fresh node. The first node may
            // have been stale (focus moved during the final decode), the
            // field may have refused the first action, or the read-back
            // showed an unchanged field — all cases where a second attempt
            // cannot duplicate text. An ambiguous read-back (field changed
            // but without the transcript) is NOT retried for exactly that
            // reason.
            attempt = attemptInsertIntoFocusedField(transcript)
        }
        when (attempt) {
            is InsertAttempt.Readback -> when (attempt.value) {
                InsertionReadback.Inserted -> {
                    if (recordHistory) {
                        historyStore.recordTranscript(
                            transcript = transcript,
                            historyEnabled = settingsStore.load().transcriptHistoryEnabled,
                        )
                        // Live segments insert silently; only the final insert gets
                        // a confirmation so live dictation does not spam toasts.
                        showToast(getString(R.string.inserted_dictation))
                    }
                }
                // performAction lied or the editor transformed the text: the
                // transcript must not be destroyed.
                else -> copyTranscriptToClipboard(transcript)
            }
            is InsertAttempt.Blocked -> when (attempt.reason) {
                // Sensitive-field blocking stays terminal — the transcript
                // must NOT go to the clipboard, or the block would be
                // trivially bypassable. An empty transcript has nothing to
                // preserve.
                TextInsertionBlockReason.SensitiveField,
                TextInsertionBlockReason.EmptyTranscript ->
                    showToast(getString(R.string.insertion_failed_template, blockReasonText(attempt.reason)))
                // Not editable (and any other block): clipboard fallback.
                else -> copyTranscriptToClipboard(transcript)
            }
            InsertAttempt.Failed -> copyTranscriptToClipboard(transcript)
        }
    }

    private fun attemptInsertIntoFocusedField(transcript: String): InsertAttempt {
        val focusedNode = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: return InsertAttempt.Failed

        try {
            val snapshot = focusedNode.toFocusedFieldSnapshot(
                eventPackageName = focusedNode.packageName?.toString(),
                eventClassName = focusedNode.className?.toString(),
            )
            val existingText = focusedNode.text?.toString().orEmpty()
            val draft = TextInsertionDraft.from(
                TextInsertionRequest(
                    focusedField = snapshot,
                    existingText = existingText,
                    hintText = focusedNode.hintText?.toString(),
                    selectionStart = focusedNode.textSelectionStart,
                    selectionEnd = focusedNode.textSelectionEnd,
                    transcript = transcript,
                ),
            )
            if (!draft.canInsert) {
                return InsertAttempt.Blocked(draft.blockReason)
            }

            val arguments = Bundle().apply {
                putCharSequence(
                    AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                    draft.textToSet,
                )
            }
            if (!focusedNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)) {
                return InsertAttempt.Failed
            }
            draft.cursorPosition?.let { cursor ->
                val selectionArguments = Bundle().apply {
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor)
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor)
                }
                focusedNode.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selectionArguments)
            }

            // Verify by reading the field back: performAction returning true
            // does not mean the text actually landed (stale node, lying
            // webview, input filter). An unreadable field is treated as
            // ambiguous — no retry, straight to the clipboard.
            val readbackText = readBackFocusedFieldText()
            val readback = if (readbackText == null) {
                InsertionReadback.ChangedWithoutTranscript
            } else {
                InsertionReadbackVerifier.check(existingText, readbackText, transcript)
            }
            return InsertAttempt.Readback(readback)
        } finally {
            focusedNode.recycle()
        }
    }

    /**
     * Re-resolves the focused field and forces a fresh snapshot of its text.
     * The node from the insertion attempt may be sealed or cached; refresh()
     * re-reads the live view so the verification compares current state.
     */
    private fun readBackFocusedFieldText(): String? {
        val node = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return null
        return try {
            if (!node.refresh()) return null
            node.text?.toString()
        } finally {
            node.recycle()
        }
    }

    private fun copyTranscriptToClipboard(transcript: String) {
        val copied = runCatching {
            val clipboard = getSystemService(ClipboardManager::class.java)
            clipboard.setPrimaryClip(
                ClipData.newPlainText(getString(R.string.clipboard_dictation_label), transcript),
            )
            true
        }.getOrDefault(false)
        showToast(
            getString(
                if (copied) {
                    R.string.insertion_failed_copied
                } else {
                    R.string.insertion_failed_copy_failed
                },
            ),
        )
        // The transcript is safe on the clipboard; now offer the sturdier
        // path for THIS app, at most once per package per service lifetime.
        offerImeSwitch()
    }

    /**
     * When accessibility insertion fails in an app, the QuietType keyboard
     * commits through the input framework instead. The offer opens the
     * system keyboard picker (apps cannot switch keyboards themselves) and
     * is shown at most once per app package.
     */
    private fun offerImeSwitch() {
        val packageName = lastFocusedSnapshot?.packageName ?: return
        if (!imeSwitchOfferedPackages.add(packageName)) return
        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.ime_switch_title))
            .setMessage(getString(R.string.ime_switch_body))
            .setNegativeButton(getString(R.string.ime_switch_not_now), null)
            .setPositiveButton(getString(R.string.ime_switch_confirm)) { _, _ ->
                runCatching {
                    getSystemService(InputMethodManager::class.java).showInputMethodPicker()
                }
            }
            .create()
        runCatching { dialog.show() }
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    /**
     * Block reasons are enum values; users get a readable phrase instead of
     * the enum name, resolved through resources so it translates with the UI.
     */
    private fun blockReasonText(reason: TextInsertionBlockReason): String = when (reason) {
        TextInsertionBlockReason.None -> ""
        TextInsertionBlockReason.NotEditable -> getString(R.string.block_reason_not_editable)
        TextInsertionBlockReason.SensitiveField -> getString(R.string.block_reason_sensitive_field)
        TextInsertionBlockReason.EmptyTranscript -> getString(R.string.block_reason_empty_transcript)
    }

    private fun blockReasonText(reason: TextCorrectionBlockReason): String = when (reason) {
        TextCorrectionBlockReason.None -> ""
        TextCorrectionBlockReason.NotEditable -> getString(R.string.block_reason_not_editable)
        TextCorrectionBlockReason.SensitiveField -> getString(R.string.block_reason_sensitive_field)
        TextCorrectionBlockReason.EmptyText -> getString(R.string.block_reason_empty_text)
        TextCorrectionBlockReason.NoChange -> getString(R.string.block_reason_no_change)
    }

    private fun persistOverlayPosition(position: OverlayPosition) {
        val settings = settingsStore.load()
        settingsStore.save(
            settings.copy(
                overlayOffsetXDp = position.xDp,
                overlayOffsetYDp = position.yDp,
            ),
        )
    }

    private fun handleDictationCommand(command: DictationCommand) {
        when (command) {
            DictationCommand.None -> Unit
            DictationCommand.StartRecording -> startDictationRecording()
            DictationCommand.StopRecording -> stopDictationRecording()
            DictationCommand.ToggleRecording -> if (isDictationRecording) {
                stopDictationRecording()
            } else {
                startDictationRecording()
            }
            DictationCommand.DiscardRecording -> discardDictationRecording()
        }
    }

    private fun discardDictationRecording() {
        if (!isDictationRecording) return
        runCatching { startService(QuietTypeRecordingService.discardIntent(this)) }
        // Optimistic, like the stop path; the SessionDiscarded event lands
        // the live-text restore and the toast.
        isDictationRecording = false
        isDictationProcessing = false
        keepActiveOverlayVisible()
    }

    /**
     * Restores the pre-session field text after a discard, but only when the
     * field still matches the post-insert snapshot — the user editing (or an
     * app transforming) the text meanwhile forfeits the restore, the same
     * never-destroy rule as the correction path.
     */
    private fun restoreFieldBeforeLiveInserts() {
        val startText = liveSessionStartFieldText
        val lastText = liveLastFieldText
        liveSessionStartFieldText = null
        liveLastFieldText = null
        if (startText == null || lastText == null || startText == lastText) return
        val focusedNode = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return
        try {
            val currentText = focusedNode.text?.toString().orEmpty()
            if (currentText != lastText) return
            val arguments = Bundle().apply {
                putCharSequence(
                    AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                    startText,
                )
            }
            focusedNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
        } finally {
            focusedNode.recycle()
        }
    }

    private fun startDictationRecording() {
        if (!hasMicrophonePermission()) {
            showToast(getString(R.string.mic_permission_needed))
            isDictationRecording = false
            return
        }
        runCatching {
            ContextCompat.startForegroundService(
                this,
                // The focused app's package drives per-app profile defaults;
                // it is resolved again inside the recording service, which
                // falls back to the global model when it has no override.
                QuietTypeRecordingService.startIntent(
                    this,
                    DictationOrigin.Overlay,
                    focusedPackage = lastFocusedSnapshot?.packageName,
                ),
            )
        }.onSuccess {
            isDictationRecording = true
            isDictationProcessing = false
            vibrateFeedback(success = true)
            keepActiveOverlayVisible()
        }.onFailure { error ->
            isDictationRecording = false
            vibrateFeedback(success = false)
            keepActiveOverlayVisible()
            showToast(getString(R.string.start_dictation_failed_template, error.message ?: error::class.java.simpleName))
        }
    }

    private fun stopDictationRecording() {
        val wasRecording = isDictationRecording
        // stopService() would destroy the service outright and never deliver the
        // ActionStop intent to onStartCommand; starting the stop intent lets the
        // service signal its worker and stay alive until the final transcript is
        // decoded and broadcast.
        runCatching { startService(QuietTypeRecordingService.stopIntent(this)) }
        isDictationRecording = false
        isDictationProcessing = QuietTypeAccessibilityPresentation.stateAfterStopRequested(wasRecording) == OverlayDictationState.Processing
        if (wasRecording) vibrateFeedback(success = true)
        keepActiveOverlayVisible()
    }

    /**
     * Brief haptic ticks so record start/stop and failures are perceptible
     * without looking at the overlay; failures use a double pulse. Failure
     * to vibrate never affects the dictation flow.
     */
    private fun vibrateFeedback(success: Boolean) {
        runCatching {
            val vibrator = getSystemService(Vibrator::class.java) ?: return
            if (success) {
                vibrator.vibrate(VibrationEffect.createOneShot(30L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                vibrator.vibrate(
                    VibrationEffect.createWaveform(longArrayOf(0L, 40L, 60L, 40L), -1),
                )
            }
        }
    }

    private fun currentOverlayState(): OverlayDictationState = when {
        isDictationRecording -> OverlayDictationState.Listening
        isDictationProcessing -> OverlayDictationState.Processing
        isCorrectionRunning -> OverlayDictationState.Fixing
        else -> OverlayDictationState.Idle
    }

    @SuppressLint("MissingPermission")
    private fun showServiceReadyNotification() {
        ensureNotificationChannel()
        val notification = buildQuietTypeNotification(
            channelId = ServiceChannelId,
            titleRes = R.string.overlay_notification_title,
            text = getString(R.string.overlay_notification_text),
        )
        runCatching {
            getSystemService(NotificationManager::class.java).notify(ServiceNotificationId, notification)
        }
    }

    private fun cancelServiceReadyNotification() {
        runCatching {
            getSystemService(NotificationManager::class.java).cancel(ServiceNotificationId)
        }
    }

    private fun ensureNotificationChannel() {
        ensureNotificationChannel(
            channelId = ServiceChannelId,
            nameRes = R.string.overlay_notification_channel_name,
            descriptionRes = R.string.overlay_notification_channel_description,
        )
    }

    private fun overlayLayoutParams(): WindowManager.LayoutParams {
        val settings = settingsStore.load()
        val (overlayX, overlayY) = OverlayPlacementPolicy.toPx(
            position = OverlayPosition(settings.overlayOffsetXDp, settings.overlayOffsetYDp),
            density = resources.displayMetrics.density,
        )
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            x = overlayX
            y = overlayY
        }
    }

    private fun AccessibilityEvent.isFocusRelevant(): Boolean = eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED ||
        eventType == AccessibilityEvent.TYPE_VIEW_CLICKED ||
        eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED ||
        eventType == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED ||
        eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
        eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
        eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED

    private fun AccessibilityNodeInfo.toFocusedFieldSnapshot(
        eventPackageName: String?,
        eventClassName: String?,
    ): FocusedFieldSnapshot = FocusedFieldSnapshot(
        packageName = packageName?.toString() ?: eventPackageName,
        className = className?.toString() ?: eventClassName,
        isFocused = isFocused,
        isEditable = isEditable,
        isPassword = isPassword,
        viewIdResourceName = viewIdResourceName,
        hintText = hintText?.toString(),
    )

    companion object {
        private const val ServiceChannelId = "quiettype_accessibility"
        private const val ServiceNotificationId = 2001

        @ColorInt
        private fun overlayColorFor(state: OverlayDictationState, preset: OverlayColorPreset): Int = when (state) {
            OverlayDictationState.Listening -> preset.listeningColor
            OverlayDictationState.Processing -> preset.processingColor
            OverlayDictationState.Fixing -> preset.fixingColor
            OverlayDictationState.Idle -> preset.idleColor
        }
    }

    private class OverlayMoveTouchListener(
        private val windowManager: WindowManager,
        private val density: Float,
        private val onMoved: (OverlayPosition) -> Unit,
    ) : View.OnTouchListener {
        private var startX = 0
        private var startY = 0
        private var downRawX = 0f
        private var downRawY = 0f

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            val params = (view.parent as? View)?.layoutParams as? WindowManager.LayoutParams ?: return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    params.x = (startX - dx).coerceAtLeast(0)
                    params.y = (startY - dy).coerceAtLeast(0)
                    windowManager.updateViewLayout(view.parent as View, params)
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    view.performClick()
                    onMoved(OverlayPlacementPolicy.fromPx(params.x, params.y, density))
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    onMoved(OverlayPlacementPolicy.fromPx(params.x, params.y, density))
                    return true
                }
            }
            return false
        }
    }

    private class OverlayDictationTouchListener(
        private val onDictationCommand: (DictationCommand) -> Unit,
        private val interaction: () -> DictationInteraction,
        private val isRecording: () -> Boolean,
        private val onDiscardHintChanged: (Boolean) -> Unit,
        private val density: Float,
    ) : View.OnTouchListener {
        private var downRawY = 0f

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawY = event.rawY
                    onDictationCommand(
                        DictationInteractionController.onButtonDown(
                            interaction = interaction(),
                            isRecording = isRecording(),
                        ),
                    )
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    // Dragging the held mic upward arms the discard; the hint
                    // tells the user what the release will do.
                    val armed = DiscardGesturePolicy.shouldDiscard(
                        interaction = interaction(),
                        isRecording = isRecording(),
                        dragUpDp = (downRawY - event.rawY) / density,
                    )
                    onDiscardHintChanged(armed)
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    view.performClick()
                    val discard = DiscardGesturePolicy.shouldDiscard(
                        interaction = interaction(),
                        isRecording = isRecording(),
                        dragUpDp = (downRawY - event.rawY) / density,
                    )
                    onDiscardHintChanged(false)
                    if (discard) {
                        onDictationCommand(DictationCommand.DiscardRecording)
                        return true
                    }
                    onDictationCommand(
                        DictationInteractionController.onButtonUp(
                            interaction = interaction(),
                            isRecording = isRecording(),
                            wasDragging = false,
                        ),
                    )
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    onDiscardHintChanged(false)
                    onDictationCommand(
                        DictationInteractionController.onButtonUp(
                            interaction = interaction(),
                            isRecording = isRecording(),
                            wasDragging = false,
                        ),
                    )
                    return true
                }
            }
            return true
        }
    }

}
