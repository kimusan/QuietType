package dk.schulz.quiettype.correction

enum class QuickCorrectionAction(val label: String) {
    NormalizeSpacing("Clean spacing"),
    CapitalizeFirst("Capitalize first"),
    SentenceCase("Sentence case"),
    AddPeriod("Add period"),
}

object QuickCorrectionPolicy {
    fun suggestedActions(text: String): List<QuickCorrectionAction> = listOf(
        QuickCorrectionAction.NormalizeSpacing,
        QuickCorrectionAction.CapitalizeFirst,
        QuickCorrectionAction.SentenceCase,
        QuickCorrectionAction.AddPeriod,
    ).filter { action -> apply(text, action) != text }
        .ifEmpty { listOf(QuickCorrectionAction.NormalizeSpacing, QuickCorrectionAction.AddPeriod) }

    fun apply(text: String, action: QuickCorrectionAction): String = when (action) {
        QuickCorrectionAction.NormalizeSpacing -> normalizeSpacing(text)
        QuickCorrectionAction.CapitalizeFirst -> capitalizeFirst(text)
        QuickCorrectionAction.SentenceCase -> sentenceCase(text)
        QuickCorrectionAction.AddPeriod -> addPeriod(text)
    }

    /**
     * Non-destructive cleanup: normal mixed-case text keeps its casing
     * ("Kim Schulz", "NATO") and only gets spacing, a leading capital, and a
     * trailing period. Sentence-casing — which lowercases everything — is
     * applied only to text that looks like unpunctuated all-caps ASR output,
     * where the capitals are an artifact of the recognizer, not the user.
     */
    fun autoCorrect(text: String): String {
        val normalized = normalizeSpacing(text)
        val cased = if (looksLikeAllCapsAsr(normalized)) sentenceCase(normalized) else normalized
        return addPeriod(capitalizeFirst(cased))
    }

    private fun looksLikeAllCapsAsr(text: String): Boolean {
        val letters = text.filter { it.isLetter() }
        return letters.length >= 2 && letters.all { it.isUpperCase() }
    }

    private fun normalizeSpacing(text: String): String = text.trim().replace(Regex("\\s+"), " ")

    private fun capitalizeFirst(text: String): String {
        val normalized = text.trimStart()
        val firstLetterIndex = normalized.indexOfFirst { it.isLetter() }
        if (firstLetterIndex < 0) return normalized
        return normalized.replaceRange(
            firstLetterIndex,
            firstLetterIndex + 1,
            normalized[firstLetterIndex].uppercaseChar().toString(),
        )
    }

    private fun sentenceCase(text: String): String {
        val lower = normalizeSpacing(text).lowercase()
        return capitalizeFirst(lower)
    }

    private fun addPeriod(text: String): String {
        val normalized = text.trim()
        if (normalized.isEmpty()) return normalized
        return if (normalized.last() in setOf('.', '!', '?')) normalized else "$normalized."
    }
}
