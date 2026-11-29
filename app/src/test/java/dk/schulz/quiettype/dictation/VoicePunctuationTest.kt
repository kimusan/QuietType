package dk.schulz.quiettype.dictation

import org.junit.Assert.assertEquals
import org.junit.Test

class VoicePunctuationTest {
    @Test
    fun englishCommandsMapToPunctuation() {
        assertEquals("Hello, world. New line", VoicePunctuation.apply("Hello comma world period new line"))
    }

    @Test
    fun danishCommandsMapToPunctuation() {
        assertEquals("Hej, verden. Ny", VoicePunctuation.apply("Hej komma verden punktum ny"))
    }

    @Test
    fun wordAfterAMappedPeriodIsCapitalized() {
        // The first word is untouched — the transcript may be appended
        // mid-sentence — but the word after mapped punctuation is formatted.
        assertEquals("first. Second, third", VoicePunctuation.apply("first period second comma third"))
    }

    @Test
    fun newLineStartsTheNextWordWithoutLeadingSpace() {
        assertEquals("line one\nLine two", VoicePunctuation.apply("line one new line line two"))
    }

    @Test
    fun commandAtTheEndLeavesNoTrailingSpace() {
        assertEquals("done.", VoicePunctuation.apply("done punktum"))
        assertEquals("done,", VoicePunctuation.apply("done komma"))
    }

    @Test
    fun allCapsCommandsStillMap() {
        assertEquals("HEJ, VERDEN.", VoicePunctuation.apply("HEJ KOMMA VERDEN PUNKTUM"))
    }

    @Test
    fun substringsAndCompoundsNeverMap() {
        assertEquals("periodic preperiod periods", VoicePunctuation.apply("periodic preperiod periods"))
        // Standalone "komma" maps; the compound "aakkomma" must not.
        assertEquals("rød, te aakkomma", VoicePunctuation.apply("rød komma te aakkomma"))
    }

    @Test
    fun textWithoutCommandsIsReturnedUntouched() {
        val text = "the signal was short"
        assertEquals(text, VoicePunctuation.apply(text))
    }

    @Test
    fun plainSpokenPeriodMapsToo() {
        // Inherent voice-command ambiguity, same as every voice keyboard:
        // "period" as a word also maps. Users who need the literal word can
        // disable live text via Fix or rephrase; the tradeoff is documented.
        assertEquals("the. Of the signal", VoicePunctuation.apply("the period of the signal"))
    }

    @Test
    fun adjacentCommandsDoNotBreakTheMapper() {
        // Degenerate input must not crash and must not duplicate text.
        assertEquals(". Comma", VoicePunctuation.apply("period comma"))
    }

    @Test
    fun digitAfterAPeriodKeepsItsSpace() {
        assertEquals("chapter. 5 onward", VoicePunctuation.apply("chapter period 5 onward"))
    }
}
