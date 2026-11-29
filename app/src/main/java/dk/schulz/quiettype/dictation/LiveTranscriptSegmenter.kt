package dk.schulz.quiettype.dictation

import java.util.Locale

class LiveTranscriptSegmenter {
    private var committedLength: Int = 0
    private var lastCommittedChar: Char? = null

    fun nextCompletedSegment(transcript: String): String? {
        val clean = transcript.trim()
        if (clean.length <= committedLength) return null
        val completedEnd = completedSentenceEnd(clean, start = committedLength)
            ?: return null
        return commitSegment(clean, completedEnd)
    }

    fun nextStableSegment(transcript: String): String? {
        val clean = transcript.trim()
        if (clean.length <= committedLength) return null
        val stableEnd = stableWordEnd(clean, start = committedLength)
            ?: return null
        return commitSegment(clean, stableEnd)
    }

    fun remainingSegment(transcript: String): String? {
        val clean = transcript.trim()
        if (clean.length <= committedLength) return null
        return commitSegment(clean, clean.length)
    }

    private fun commitSegment(text: String, end: Int): String? {
        val startsSentence = lastCommittedChar == null ||
            lastCommittedChar == '\n' ||
            lastCommittedChar!!.isSentenceTerminal()
        val raw = text.substring(committedLength, end)
        committedLength = end
        // Voice punctuation maps before the all-caps normalization so the
        // command words themselves can be all caps, and so
        // [lastCommittedChar] reflects the mapped punctuation — the next
        // segment after "…punktum" is a sentence start.
        val segment = VoicePunctuation.apply(normalizeWhitespace(raw))
        if (segment.isNotEmpty()) lastCommittedChar = segment.last()
        return normalizeAsrText(segment, startsSentence)
            .takeIf { it.isNotBlank() || it.contains('\n') }
    }

    private fun completedSentenceEnd(text: String, start: Int): Int? {
        for (index in start until text.length) {
            if (text[index].isSentenceTerminal()) {
                return index + 1
            }
        }
        return null
    }

    private fun stableWordEnd(text: String, start: Int): Int? {
        if (start >= text.length) return null
        // Only spaces are padding here: trimStart() would also eat the newline
        // that is itself the commit boundary we are looking for.
        val remainder = text.substring(start).trimStart(' ')
        if (!remainder.contains(' ') && !remainder.contains('\n')) return null
        // A newline is a commit boundary by itself, so the short pause the ASR
        // model transcribes as a newline produces a prompt live line break
        // instead of stalling until the next space-separated word arrives.
        val newlineEnd = text.indexOf('\n', start)
        if (newlineEnd >= 0) return newlineEnd + 1
        val lastSpace = text.lastIndexOf(' ')
        return lastSpace.takeIf { it > start }
    }

    /**
     * Trims padding spaces around a committed segment but keeps the decoded
     * formatting: a trailing newline survives, and newlines inside the segment
     * are left exactly as the model produced them.
     */
    private fun normalizeWhitespace(segment: String): String {
        val outer = segment.trimStart(' ', '\t').trimEnd(' ', '\t')
        val trailingNewline = if (outer.endsWith('\n')) "\n" else ""
        val core = if (trailingNewline.isEmpty()) outer else outer.dropLast(1).trimEnd(' ', '\t')
        return core + trailingNewline
    }

    private fun normalizeAsrText(text: String, startsSentence: Boolean): String {
        if (!text.looksLikeAllCapsAsr()) return text
        return capitalizeSentenceStarts(text.lowercase(Locale.getDefault()), startsSentence)
    }

    /**
     * Capitalizes the first letter of the segment when it opens a sentence and
     * after every sentence terminal or line break inside it, giving all-caps
     * ASR output normal sentence formatting.
     */
    private fun capitalizeSentenceStarts(text: String, startsSentence: Boolean): String = buildString {
        var capitalizeNext = startsSentence
        for (ch in text) {
            append(
                when {
                    capitalizeNext && ch.isLetter() -> ch.titlecaseChar()
                    else -> ch
                },
            )
            when {
                ch == '\n' || ch.isSentenceTerminal() -> capitalizeNext = true
                ch.isLetter() -> capitalizeNext = false
                // Spaces and other punctuation keep the current state so the
                // letter after "word. " still gets capitalized.
            }
        }
    }

    private fun String.looksLikeAllCapsAsr(): Boolean {
        val letters = filter { it.isLetter() }
        return letters.length >= 2 && letters.all { it.isUpperCase() }
    }

    private fun Char.isSentenceTerminal(): Boolean = this in setOf('.', '!', '?', '。', '！', '？')
}
