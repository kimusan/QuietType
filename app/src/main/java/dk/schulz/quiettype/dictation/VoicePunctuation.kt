package dk.schulz.quiettype.dictation

/**
 * Maps spoken punctuation commands in ASR output to real punctuation:
 * "comma"/"komma" → ",", "period"/"punktum" → ".", "new line"/"ny linje"
 * → a line break. Command words match as whole words, case-insensitively;
 * Unicode letters and digits around a candidate block the match (so
 * "periodic", "preperiod", or a Danish compound like "rødkomma" never map).
 *
 * The mapping also does the basic punctuation formatting the models without
 * native punctuation cannot: the word after a mapped period or line break is
 * capitalized, and no space is left before the inserted punctuation. A
 * trailing period is deliberately NOT added — that stays an explicit Fix.
 */
object VoicePunctuation {
    private val pattern = Regex(
        """(?<![\p{L}\p{N}])(new line|ny linje|period|punktum|comma|komma)(?![\p{L}\p{N}])""",
        RegexOption.IGNORE_CASE,
    )

    fun apply(text: String): String {
        if (!pattern.containsMatchIn(text)) return text
        return buildString {
            var index = 0
            for (match in pattern.findAll(text)) {
                // The word capitalized after a previous command can already
                // start this match; that match was consumed, skip it.
                if (match.range.first < index) continue
                val word = match.groupValues[1].lowercase()
                val replacement = when (word) {
                    "new line", "ny linje" -> '\n'
                    "period", "punktum" -> '.'
                    else -> ','
                }
                // Whatever separated the command from the previous word is
                // dropped: "hello , world" must become "hello, world".
                append(text.substring(index, match.range.first).trimEnd(' ', '\t'))
                append(replacement)
                index = match.range.last + 1
                // Absorb the whitespace after the command and format what
                // follows: ", still lower", ". Capitalized" / ". 5", and a
                // line break starts directly at the next line.
                while (index < text.length && (text[index] == ' ' || text[index] == '\t')) index++
                if (replacement != '\n' && index < text.length && text[index] != '\n') append(' ')
                if (replacement != ',' && index < text.length && text[index].isLetter()) {
                    append(text[index].titlecaseChar())
                    index++
                }
            }
            append(text.substring(index))
        }
    }
}
