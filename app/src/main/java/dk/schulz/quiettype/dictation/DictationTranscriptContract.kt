package dk.schulz.quiettype.dictation

object DictationTranscriptContract {
    fun cleanFinalTranscript(text: String?): String? = cleanTranscript(text)

    fun cleanLiveTranscript(text: String?): String? = cleanTranscript(text)

    private fun cleanTranscript(text: String?): String? = text
        ?.trim()
        ?.takeIf { it.isNotBlank() }
}
