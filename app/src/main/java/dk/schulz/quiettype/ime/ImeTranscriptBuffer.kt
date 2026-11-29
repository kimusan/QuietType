package dk.schulz.quiettype.ime

/**
 * Accumulates live transcript deltas as IME composing text and decides when
 * to commit — pure, so the insertion policy is JVM-testable without an
 * InputConnection. Live deltas land in [ImeTextAction.Compose] (the editor
 * shows them as replaceable ghost text); the final delta commits everything;
 * a discard wipes only the composing text, so live-shown words vanish
 * without touching anything the user typed.
 */
class ImeTranscriptBuffer {
    private val composing = StringBuilder()

    /** Live delta from the segmenter. */
    fun onLiveDelta(delta: String): ImeTextAction {
        if (delta.isBlank()) return ImeTextAction.None
        composing.append(delta)
        return ImeTextAction.Compose(composing.toString())
    }

    /** Final delta: everything composed so far plus this becomes real text. */
    fun onFinalDelta(delta: String): ImeTextAction {
        composing.append(delta)
        val text = composing.toString()
        composing.clear()
        return if (text.isBlank()) ImeTextAction.None else ImeTextAction.Commit(text)
    }

    /** Session ended with no final delta: commit whatever is still composing. */
    fun onEnded(): ImeTextAction {
        if (composing.isBlank()) return ImeTextAction.None
        val text = composing.toString()
        composing.clear()
        return ImeTextAction.Commit(text)
    }

    /** Failure: already-recognized words are committed, never lost. */
    fun onFailed(): ImeTextAction = onEnded()

    /** Discard: the composing text is withdrawn; committed text is untouched. */
    fun onDiscarded(): ImeTextAction {
        if (composing.isEmpty()) return ImeTextAction.None
        composing.clear()
        return ImeTextAction.ClearComposing
    }

    fun reset() {
        composing.clear()
    }
}

sealed interface ImeTextAction {
    /** Replace the current composing region with [text]. */
    data class Compose(val text: String) : ImeTextAction

    /** Turn everything into real, committed text. */
    data class Commit(val text: String) : ImeTextAction

    /** Remove the composing region without committing anything. */
    data object ClearComposing : ImeTextAction

    data object None : ImeTextAction
}
