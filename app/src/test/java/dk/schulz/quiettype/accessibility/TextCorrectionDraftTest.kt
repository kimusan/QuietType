package dk.schulz.quiettype.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextCorrectionDraftTest {
    @Test
    fun correctionPreparationExtractsSelectedTextInActiveEditableField() {
        val preparation = TextCorrectionDraft.prepare(
            TextCorrectionRequest(
                focusedField = editableField(),
                existingText = "Please send HELLO   WORLD today",
                selectionStart = 12,
                selectionEnd = 25,
            ),
        )

        val prepared = (preparation as TextCorrectionPreparationResult.Ready).prepared
        assertEquals("HELLO   WORLD", prepared.textToCorrect)
        assertEquals(12, prepared.replacementStart)
        assertEquals(25, prepared.replacementEnd)
    }

    @Test
    fun fromPreparedRebuildsTheTrailingSegmentWhenCursorIsAtTheEnd() {
        val preparation = TextCorrectionDraft.prepare(
            TextCorrectionRequest(
                focusedField = editableField(),
                existingText = "  HELLO   WORLD  ",
                selectionStart = 17,
                selectionEnd = 17,
            ),
        )

        val prepared = (preparation as TextCorrectionPreparationResult.Ready).prepared
        val draft = TextCorrectionDraft.fromPrepared(prepared, "Hello world.")
        assertTrue(draft.canCorrect)
        assertEquals("Hello world.", draft.textToSet)
        assertEquals(12, draft.cursorPosition)
    }

    @Test
    fun noSelectionFixTargetsOnlyTheTrailingSegmentAtTheCursor() {
        // The default Fix range is the text since the last sentence
        // boundary — normally the last dictated segment — not the whole
        // field. Earlier sentences are never rewritten.
        val preparation = TextCorrectionDraft.prepare(
            TextCorrectionRequest(
                focusedField = editableField(),
                existingText = "First sentence. Kim Schulz typed this manually",
                selectionStart = 46,
                selectionEnd = 46,
            ),
        )

        val prepared = (preparation as TextCorrectionPreparationResult.Ready).prepared
        assertEquals("Kim Schulz typed this manually", prepared.textToCorrect)
        assertEquals(16, prepared.replacementStart)
        assertEquals(46, prepared.replacementEnd)

        val draft = TextCorrectionDraft.fromPrepared(prepared, "Kim Schulz typed this manually.")
        assertEquals("First sentence. Kim Schulz typed this manually.", draft.textToSet)
    }

    @Test
    fun segmentBoundaryKeepsTheSeparatingSpace() {
        // The boundary's whitespace belongs to the prefix; correcting the
        // segment must never collapse "One. Two" into "One.Two".
        val preparation = TextCorrectionDraft.prepare(
            TextCorrectionRequest(
                focusedField = editableField(),
                existingText = "One. two three",
                selectionStart = 15,
                selectionEnd = 15,
            ),
        )

        val prepared = (preparation as TextCorrectionPreparationResult.Ready).prepared
        assertEquals("two three", prepared.textToCorrect)

        val draft = TextCorrectionDraft.fromPrepared(prepared, "Two three.")
        assertEquals("One. Two three.", draft.textToSet)
    }

    @Test
    fun newlineStartsAFreshSegment() {
        val preparation = TextCorrectionDraft.prepare(
            TextCorrectionRequest(
                focusedField = editableField(),
                existingText = "first line\nsecond line",
                selectionStart = 22,
                selectionEnd = 22,
            ),
        )

        val prepared = (preparation as TextCorrectionPreparationResult.Ready).prepared
        assertEquals("second line", prepared.textToCorrect)

        val draft = TextCorrectionDraft.fromPrepared(prepared, "Second line.")
        assertEquals("first line\nSecond line.", draft.textToSet)
    }

    @Test
    fun missingSelectionInformationFallsBackToTheWholeField() {
        val preparation = TextCorrectionDraft.prepare(
            TextCorrectionRequest(
                focusedField = editableField(),
                existingText = "One sentence only",
            ),
        )

        val prepared = (preparation as TextCorrectionPreparationResult.Ready).prepared
        assertEquals("One sentence only", prepared.textToCorrect)
        assertEquals(0, prepared.replacementStart)
        assertEquals(17, prepared.replacementEnd)
    }

    @Test
    fun correctionDoesNotTouchSensitiveFields() {
        val preparation = TextCorrectionDraft.prepare(
            TextCorrectionRequest(
                focusedField = editableField(isPassword = true),
                existingText = "HELLO WORLD",
                selectionStart = 0,
                selectionEnd = 11,
            ),
        )

        val blocked = (preparation as TextCorrectionPreparationResult.Blocked).draft
        assertFalse(blocked.canCorrect)
        assertEquals(TextCorrectionBlockReason.SensitiveField, blocked.blockReason)
    }

    private fun editableField(isPassword: Boolean = false) = FocusedFieldSnapshot(
        packageName = "com.example.notes",
        className = "android.widget.EditText",
        isFocused = true,
        isEditable = true,
        isPassword = isPassword,
    )
}
