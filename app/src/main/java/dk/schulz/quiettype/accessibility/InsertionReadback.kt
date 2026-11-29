package dk.schulz.quiettype.accessibility

/**
 * Outcome of reading a field back after an accessibility text insertion.
 *
 * The distinction drives the recovery strategy: only [FieldUnchanged] is safe
 * to retry — the insert demonstrably did not land, so a second attempt cannot
 * duplicate text. [ChangedWithoutTranscript] means the field changed but not
 * into anything containing the transcript (an input filter or editor
 * transformation); retrying could duplicate a transformed copy, so the
 * transcript goes to the clipboard instead.
 */
internal sealed interface InsertionReadback {
    data object Inserted : InsertionReadback
    data object FieldUnchanged : InsertionReadback
    data object ChangedWithoutTranscript : InsertionReadback
}

/**
 * Pure classifier for a post-insertion read-back of the focused field.
 * The unchanged check comes first: a field that merely already contained the
 * transcript text before the attempt must not pass as inserted.
 */
internal object InsertionReadbackVerifier {
    fun check(existingText: String, newText: String, transcript: String): InsertionReadback = when {
        newText == existingText -> InsertionReadback.FieldUnchanged
        newText.contains(transcript) -> InsertionReadback.Inserted
        else -> InsertionReadback.ChangedWithoutTranscript
    }
}
