package dk.schulz.quiettype.dictation

import android.os.Handler
import android.os.Looper

/**
 * Keeps the most recently used recognizer resident across dictation sessions so
 * consecutive dictations skip the 0.5-3s model load, and evicts it after an
 * idle timeout. At most one recognizer is resident at a time to bound RAM
 * (~0.5 GB for a Parakeet-class int8 model).
 *
 * The cache key must cover every input that affects recognizer construction
 * (model id, whisper language, thread count); a key mismatch on acquire
 * releases the stale entry immediately.
 *
 * [shared] is the process-wide instance used by the recording service. Unit
 * tests construct their own instance with a fake scheduler instead.
 */
class RecognizerResidency(
    private val idleEvictionMs: Long = DefaultIdleEvictionMs,
    private val scheduleIdleEviction: (Runnable, Long) -> Unit = { runnable, delayMs ->
        Handler(Looper.getMainLooper()).postDelayed(runnable, delayMs)
    },
    private val cancelIdleEviction: (Runnable) -> Unit = { runnable ->
        Handler(Looper.getMainLooper()).removeCallbacks(runnable)
    },
) {
    private inner class Slot(
        val key: String,
        val value: Any,
        private val releaser: (Any) -> Unit,
    ) {
        val idleEvictor = Runnable { evictIfCurrent(this) }

        fun release() {
            releaser(value)
        }
    }

    private val lock = Any()
    private var slot: Slot? = null

    /**
     * Returns the resident recognizer for [key], or null when nothing (or a
     * different key) is resident. A stale entry is released synchronously.
     * The idle eviction timer is cancelled; [retain] reschedules it.
     */
    fun acquire(key: String): Any? {
        val stale = synchronized(lock) {
            val current = slot ?: return null
            if (current.key == key) {
                cancelIdleEviction(current.idleEvictor)
                return current.value
            }
            slot = null
            cancelIdleEviction(current.idleEvictor)
            current
        }
        stale.release()
        return null
    }

    /** Stores [value] as the resident recognizer and (re)starts the idle timer. */
    fun retain(key: String, value: Any, release: (Any) -> Unit) {
        val newSlot = Slot(key, value, release)
        val stale = synchronized(lock) {
            val old = slot
            slot = newSlot
            old
        }
        if (stale != null) {
            cancelIdleEviction(stale.idleEvictor)
            stale.release()
        }
        scheduleIdleEviction(newSlot.idleEvictor, idleEvictionMs)
    }

    /** Releases the resident recognizer, if any. Safe to call repeatedly. */
    fun evictAll() {
        val current = synchronized(lock) {
            val s = slot
            slot = null
            s
        } ?: return
        cancelIdleEviction(current.idleEvictor)
        current.release()
    }

    /** The key of the resident recognizer, or null — for tests and debugging. */
    fun residentKey(): String? = synchronized(lock) { slot?.key }

    private fun evictIfCurrent(target: Slot) {
        val current = synchronized(lock) {
            if (slot === target) {
                slot = null
                target
            } else {
                null
            }
        } ?: return
        current.release()
    }

    companion object {
        const val DefaultIdleEvictionMs = 5 * 60_000L

        /** Process-wide instance used by the recording service. */
        val shared = RecognizerResidency()
    }
}
