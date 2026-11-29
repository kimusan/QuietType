package dk.schulz.quiettype.correction

import org.junit.Assert.assertEquals
import org.junit.Test

class QuickCorrectionPolicyTest {
    @Test
    fun normalizeSpacingTrimsAndCollapsesWhitespace() {
        assertEquals(
            "hello world this is quiettype",
            QuickCorrectionPolicy.apply("  hello   world\nthis\t is quiettype  ", QuickCorrectionAction.NormalizeSpacing),
        )
    }

    @Test
    fun capitalizeFirstLetterKeepsRestOfTextUntouched() {
        assertEquals(
            "Hello WORLD",
            QuickCorrectionPolicy.apply("hello WORLD", QuickCorrectionAction.CapitalizeFirst),
        )
    }

    @Test
    fun sentenceCaseMakesReadableSentence() {
        assertEquals(
            "Hello world from quiettype",
            QuickCorrectionPolicy.apply("HELLO WORLD FROM QUIETTYPE", QuickCorrectionAction.SentenceCase),
        )
    }

    @Test
    fun addPeriodAvoidsDuplicateTerminalPunctuation() {
        assertEquals("Hello world.", QuickCorrectionPolicy.apply("Hello world", QuickCorrectionAction.AddPeriod))
        assertEquals("Hello world!", QuickCorrectionPolicy.apply("Hello world!", QuickCorrectionAction.AddPeriod))
    }

    @Test
    fun suggestedActionsAreSafeAndOrderedForDictationText() {
        assertEquals(
            listOf(
                QuickCorrectionAction.NormalizeSpacing,
                QuickCorrectionAction.CapitalizeFirst,
                QuickCorrectionAction.SentenceCase,
                QuickCorrectionAction.AddPeriod,
            ),
            QuickCorrectionPolicy.suggestedActions("  HELLO   WORLD "),
        )
    }

    @Test
    fun autoCorrectPreservesNamesAndAcronymsInMixedCaseText() {
        // The destructive old behavior lowercased everything and
        // re-capitalized only the first letter ("Kim Schulz" -> "Kim schulz").
        assertEquals(
            "Kim Schulz works at Samsung on NATO projects.",
            QuickCorrectionPolicy.autoCorrect("Kim Schulz works at Samsung on NATO projects"),
        )
    }

    @Test
    fun autoCorrectNormalizesAndPolishesNormalText() {
        assertEquals("Hello world.", QuickCorrectionPolicy.autoCorrect("  hello   world  "))
        assertEquals("Hello world.", QuickCorrectionPolicy.autoCorrect("hello world"))
    }

    @Test
    fun autoCorrectSentenceCasesUnpunctuatedAllCapsAsrOutput() {
        // All-caps is a recognizer artifact here, not user casing.
        assertEquals(
            "Hello world from quiettype.",
            QuickCorrectionPolicy.autoCorrect("HELLO WORLD FROM QUIETTYPE"),
        )
    }

    @Test
    fun autoCorrectKeepsAllCapsAcronymsThatArePartOfMixedCaseText() {
        // Mixed case means the capitals are the user's; the NATO stays.
        assertEquals(
            "The NATO summit ended.",
            QuickCorrectionPolicy.autoCorrect("the NATO summit ended"),
        )
    }
}
