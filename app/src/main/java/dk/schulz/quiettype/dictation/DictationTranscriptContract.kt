package dk.schulz.quiettype.dictation

object DictationTranscriptContract {
    fun cleanFinalTranscript(text: String?): String? = cleanTranscript(text)

    /**
     * Like the final cleaning, but a trailing newline is meaningful for live
     * segments — it is the line break the model decoded from a short pause —
     * so it is preserved instead of trimmed away.
     */
    fun cleanLiveTranscript(text: String?): String? {
        if (text == null) return null
        // trim() would strip the meaningful newline itself, so pad spaces are
        // removed explicitly and the line break is re-attached afterwards.
        val trimmed = text.trim(' ', '\t')
        val trailingNewline = if (trimmed.endsWith('\n')) "\n" else ""
        val core = if (trailingNewline.isEmpty()) trimmed else trimmed.dropLast(1).trim(' ', '\t')
        return (core + trailingNewline).takeIf { it.isNotEmpty() }
    }

    private fun cleanTranscript(text: String?): String? = text
        ?.trim()
        ?.takeIf { it.isNotBlank() }
}
