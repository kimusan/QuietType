package dk.schulz.quiettype.dictation

import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArrayList

/**
 * In-process channel for dictation transcript and session events.
 *
 * The recording service is the only publisher; the accessibility service and the
 * in-app UI subscribe. This replaces the previous implicit-broadcast transport,
 * which any installed app could spoof on Android 8-12 where the platform does not
 * enforce RECEIVER_NOT_EXPORTED (minSdk is 26).
 *
 * Events are delivered to listeners on the main thread, in publication order.
 */
object DictationSessionBus {
    private val listeners = CopyOnWriteArrayList<(DictationSessionEvent) -> Unit>()
    private var mainHandler: Handler? = null

    fun addListener(listener: (DictationSessionEvent) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (DictationSessionEvent) -> Unit) {
        listeners.remove(listener)
    }

    fun publish(event: DictationSessionEvent) {
        handler().post {
            listeners.forEach { listener ->
                listener(event)
            }
        }
    }

    private fun handler(): Handler = mainHandler ?: Handler(Looper.getMainLooper()).also { mainHandler = it }
}

/**
 * Which surface started a dictation session. The publisher routes text by
 * origin: the accessibility overlay inserts with ACTION_SET_TEXT, the IME
 * commits through its InputConnection, the in-app shell displays in the UI.
 * Without this, a dictation started from the keyboard would be inserted
 * twice — once by the IME and once by the still-running overlay.
 */
enum class DictationOrigin {
    Overlay,
    Ime,
    Shell,
}

sealed interface DictationSessionEvent {
    data class SessionStarted(
        val modelName: String,
        val origin: DictationOrigin = DictationOrigin.Overlay,
    ) : DictationSessionEvent
    data class SessionFailed(val reason: String) : DictationSessionEvent
    data class FinalTranscript(val transcript: String) : DictationSessionEvent
    data class LiveTranscript(val transcript: String) : DictationSessionEvent
    data class ProcessingStateChanged(val isProcessing: Boolean) : DictationSessionEvent

    /**
     * The session ended cleanly with no final text to insert — every word was
     * already committed live. Observers must clear their recording/processing
     * state without showing an error or inserting anything.
     */
    data object SessionEnded : DictationSessionEvent

    /**
     * The user discarded the dictation. The buffer was dropped without
     * decoding; no transcript will arrive. Live-inserted text is the
     * listener's to remove (the accessibility service removes the suffix it
     * inserted, when it can do so safely).
     */
    data object SessionDiscarded : DictationSessionEvent
}
