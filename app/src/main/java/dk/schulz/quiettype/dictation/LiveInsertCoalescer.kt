package dk.schulz.quiettype.dictation

/**
 * Coalesces short bursts of live transcript segments into fewer field
 * insertions: each segment restarts a short timer, and the accumulated text is
 * inserted once the burst pauses. Terminal events (final transcript, session
 * end/failure) must call [flushNow] first so no committed word is lost.
 *
 * Pure JVM logic with injected scheduling and insertion, so it is unit
 * testable; the accessibility service wires it to a main-thread Handler and
 * its insertion path.
 */
class LiveInsertCoalescer(
    private val coalesceMs: Long,
    private val post: (Runnable, Long) -> Unit,
    private val cancel: (Runnable) -> Unit,
    private val insert: (String) -> Unit,
) {
    private val pending = StringBuilder()
    private val flushRunnable = Runnable { flushNow() }

    /** Offers a committed live segment; restarts the flush timer. */
    fun onLiveSegment(text: String) {
        // No joining space across a line break — the newline already separates
        // the two segments.
        if (
            pending.isNotEmpty() &&
            !pending.endsWith('\n') &&
            !text.startsWith('\n')
        ) {
            pending.append(' ')
        }
        pending.append(text)
        cancel(flushRunnable)
        post(flushRunnable, coalesceMs)
    }

    /** Inserts any pending text immediately and cancels the timer. */
    fun flushNow() {
        cancel(flushRunnable)
        if (pending.isEmpty()) return
        val text = pending.toString()
        pending.setLength(0)
        insert(text)
    }

    /** Drops pending text without inserting — for service teardown. */
    fun discard() {
        cancel(flushRunnable)
        pending.setLength(0)
    }

    fun hasPending(): Boolean = pending.isNotEmpty()

    companion object {
        const val DefaultCoalesceMs = 400L
    }
}
