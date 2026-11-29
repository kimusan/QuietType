package dk.schulz.quiettype.accessibility

import org.junit.Assert.assertEquals
import org.junit.Test

class InsertionReadbackVerifierTest {
    @Test
    fun fieldNowContainsTheTranscriptIsInserted() {
        assertEquals(
            InsertionReadback.Inserted,
            InsertionReadbackVerifier.check(
                existingText = "",
                newText = "hello world",
                transcript = "hello world",
            ),
        )
        assertEquals(
            InsertionReadback.Inserted,
            InsertionReadbackVerifier.check(
                existingText = "existing text",
                newText = "existing text hello",
                transcript = "hello",
            ),
        )
        // A selection replace: the field changed into something containing
        // the transcript, even though it lost the old selection.
        assertEquals(
            InsertionReadback.Inserted,
            InsertionReadbackVerifier.check(
                existingText = "old words",
                newText = "new words",
                transcript = "new words",
            ),
        )
    }

    @Test
    fun unchangedFieldIsNeverInsertedEvenIfItAlreadyContainedTheTranscript() {
        // The insert did not land; a previous occurrence of the same text
        // must not mask the failure — that would silently drop the retry and
        // the clipboard fallback.
        assertEquals(
            InsertionReadback.FieldUnchanged,
            InsertionReadbackVerifier.check(
                existingText = "hello again",
                newText = "hello again",
                transcript = "hello",
            ),
        )
        assertEquals(
            InsertionReadback.FieldUnchanged,
            InsertionReadbackVerifier.check(
                existingText = "",
                newText = "",
                transcript = "hello",
            ),
        )
    }

    @Test
    fun changedFieldWithoutTheTranscriptIsAmbiguous() {
        // An input filter or editor transformation altered the transcript:
        // retrying could duplicate a transformed copy, so this must not be
        // classified as retry-safe.
        assertEquals(
            InsertionReadback.ChangedWithoutTranscript,
            InsertionReadbackVerifier.check(
                existingText = "",
                newText = "Hello",
                transcript = "hello",
            ),
        )
        // A numbers-only field swallowed the letters entirely.
        assertEquals(
            InsertionReadback.ChangedWithoutTranscript,
            InsertionReadbackVerifier.check(
                existingText = "",
                newText = "42",
                transcript = "hello",
            ),
        )
    }

    @Test
    fun multiLineTranscriptsAreMatchedLiterally() {
        assertEquals(
            InsertionReadback.Inserted,
            InsertionReadbackVerifier.check(
                existingText = "",
                newText = "first line\nsecond line",
                transcript = "first line\nsecond line",
            ),
        )
        // The editor collapsed the line break: ambiguous, not retry-safe.
        assertEquals(
            InsertionReadback.ChangedWithoutTranscript,
            InsertionReadbackVerifier.check(
                existingText = "",
                newText = "first line second line",
                transcript = "first line\nsecond line",
            ),
        )
    }
}
