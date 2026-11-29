package dk.schulz.quiettype.ime

import android.inputmethodservice.InputMethodService
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputConnection
import android.widget.LinearLayout
import android.widget.TextView
import dk.schulz.quiettype.AppGraph
import dk.schulz.quiettype.QuietTypeApplication
import dk.schulz.quiettype.R
import dk.schulz.quiettype.dictation.DictationOrigin
import dk.schulz.quiettype.dictation.DictationSessionBus
import dk.schulz.quiettype.dictation.DictationSessionEvent
import dk.schulz.quiettype.dictation.QuietTypeRecordingService
import dk.schulz.quiettype.util.hasMicrophonePermission

/**
 * The minimal QuietType keyboard: a mic button and a status line. Tap the mic
 * to start a local dictation (same recording service and models as the
 * accessibility overlay); live text appears as composing ghost text and the
 * final transcript is committed through the [InputConnection] — the most
 * reliable insertion API, and the one that works in webviews and custom
 * editors where accessibility ACTION_SET_TEXT fails.
 *
 * Only sessions with [DictationOrigin.Ime] are consumed here; dictations
 * started from the floating overlay keep inserting through the accessibility
 * path.
 */
class QuietTypeImeService : InputMethodService() {
    private val graph: AppGraph get() = (application as QuietTypeApplication).graph
    private var micButton: TextView? = null
    private var statusView: TextView? = null
    private val transcriptBuffer = ImeTranscriptBuffer()

    // Origin of the in-flight session; see QuietTypeAccessibilityService for
    // the same guard on the overlay side.
    private var sessionOrigin: DictationOrigin? = null
    private var isOurSessionActive: Boolean = false

    private val sessionEventListener: (DictationSessionEvent) -> Unit = { event ->
        when (event) {
            is DictationSessionEvent.SessionStarted -> {
                sessionOrigin = event.origin
                isOurSessionActive = event.origin == DictationOrigin.Ime
                if (isOurSessionActive) {
                    transcriptBuffer.reset()
                    setStatus(getString(R.string.ime_status_listening))
                    setStatusColor(listening = true)
                }
            }
            is DictationSessionEvent.LiveTranscript -> if (isOurSessionActive) {
                applyAction(transcriptBuffer.onLiveDelta(event.transcript))
            }
            is DictationSessionEvent.FinalTranscript -> if (isOurSessionActive) {
                applyAction(transcriptBuffer.onFinalDelta(event.transcript))
                sessionFinished(getString(R.string.ime_status_inserted))
            }
            is DictationSessionEvent.SessionEnded -> if (isOurSessionActive) {
                applyAction(transcriptBuffer.onEnded())
                sessionFinished(getString(R.string.ime_status_inserted))
            }
            is DictationSessionEvent.SessionFailed -> if (isOurSessionActive) {
                // Already-recognized words are committed, never lost.
                applyAction(transcriptBuffer.onFailed())
                sessionFinished(event.reason)
            }
            is DictationSessionEvent.SessionDiscarded -> if (isOurSessionActive) {
                applyAction(transcriptBuffer.onDiscarded())
                sessionFinished(getString(R.string.ime_status_discarded))
            }
            is DictationSessionEvent.ProcessingStateChanged -> if (isOurSessionActive) {
                setStatus(
                    if (event.isProcessing) {
                        getString(R.string.ime_status_processing)
                    } else {
                        getString(R.string.ime_status_listening)
                    },
                )
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        DictationSessionBus.addListener(sessionEventListener)
    }

    override fun onDestroy() {
        DictationSessionBus.removeListener(sessionEventListener)
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val status = TextView(this).apply {
            text = getString(R.string.ime_status_idle)
            textSize = 15f
            setPadding(dp(16), dp(8), dp(16), dp(8))
            gravity = Gravity.CENTER_VERTICAL
        }
        val mic = TextView(this).apply {
            text = getString(R.string.ime_mic_label)
            textSize = 17f
            gravity = Gravity.CENTER
            minWidth = dp(96)
            minHeight = dp(52)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setTextColor(0xFFFFFFFF.toInt())
            contentDescription = getString(R.string.ime_mic_content_description)
            setOnClickListener { toggleDictation() }
        }
        val settings = TextView(this).apply {
            text = "⚙"
            textSize = 18f
            gravity = Gravity.CENTER
            minWidth = dp(48)
            minHeight = dp(52)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setTextColor(0xFF37474F.toInt())
            contentDescription = getString(R.string.ime_open_app_content_description)
            setOnClickListener { openQuietTypeApp() }
        }
        val hide = TextView(this).apply {
            text = "▼"
            textSize = 18f
            gravity = Gravity.CENTER
            minWidth = dp(48)
            minHeight = dp(52)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setTextColor(0xFF37474F.toInt())
            contentDescription = getString(R.string.ime_hide_content_description)
            setOnClickListener { requestHideSelf(0) }
        }
        micButton = mic
        statusView = status
        setStatusColor(listening = false)
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            addView(status, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(mic)
            addView(settings)
            addView(hide)
        }
    }

    private fun toggleDictation() {
        if (isOurSessionActive) {
            runCatching { startService(QuietTypeRecordingService.stopIntent(this)) }
            return
        }
        if (!hasMicrophonePermission()) {
            setStatus(getString(R.string.ime_permission_needed))
            return
        }
        runCatching {
            startService(QuietTypeRecordingService.startIntent(this, DictationOrigin.Ime))
        }.onFailure { error ->
            setStatus(
                getString(
                    R.string.start_dictation_failed_template,
                    error.message ?: error::class.java.simpleName,
                ),
            )
        }
    }

    private fun openQuietTypeApp() {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { startActivity(intent) }
        }
    }

    private fun sessionFinished(status: String) {
        isOurSessionActive = false
        setStatus(status)
        setStatusColor(listening = false)
    }

    private fun applyAction(action: ImeTextAction) {
        val connection = currentInputConnection ?: return
        when (action) {
            is ImeTextAction.Compose -> connection.setComposingText(action.text, 1)
            is ImeTextAction.Commit -> connection.commitText(action.text, 1)
            ImeTextAction.ClearComposing -> connection.setComposingText("", 1)
            ImeTextAction.None -> Unit
        }
    }

    private fun setStatus(status: String) {
        statusView?.text = status
    }

    private fun setStatusColor(listening: Boolean) {
        val preset = graph.settingsStore.load().overlayColorPreset
        val color = if (listening) preset.listeningColor else preset.idleColor
        micButton?.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 24f
            setColor(color)
        }
    }

    /**
     * The user switched away mid-dictation: finish composing so recognized
     * words survive as real text, then end the session. The tail transcript
     * arrives with the keyboard hidden; the input connection is usually gone
     * by then, so the tail is committed only if the editor is still alive.
     */
    override fun onWindowHidden() {
        if (isOurSessionActive) {
            runCatching { startService(QuietTypeRecordingService.stopIntent(this)) }
        }
        super.onWindowHidden()
    }
}
