package dk.schulz.quiettype.accessibility

/**
 * Read-back verification for editors that apply accessibility writes
 * asynchronously. Classic `EditText` fields update their node text inside
 * `ACTION_SET_TEXT`, but Compose text fields (and some webviews) only
 * publish the new text to their accessibility semantics after recomposition
 * — a read-back taken in the same stack as the insert is stale *by
 * construction*, which used to turn successful inserts into false
 * "couldn't insert, copied to clipboard" outcomes.
 *
 * The service polls a bounded number of samples; this policy decides, per
 * sample, whether a verdict is already final or the editor may still be
 * settling.
 */
internal object ReadbackSettlePolicy {
    const val MaxSettleSamples = 5
    const val SettleSampleIntervalMs = 120L

    /**
     * Verdict for one read-back sample, or null when the editor may still be
     * settling and another sample should be taken: an unreadable field (the
     * semantics node may be mid-recreate) and an unchanged field are both
     * inconclusive until the settle budget is exhausted.
     */
    fun sampleVerdict(existingText: String, sample: String?, transcript: String): InsertionReadback? = when {
        sample == null -> null
        sample == existingText -> null
        else -> InsertionReadbackVerifier.check(existingText, sample, transcript)
    }

    /**
     * Verdict once the settle budget ran out. An exhausted-but-unchanged
     * field is a genuine [InsertionReadback.FieldUnchanged] (safe to retry);
     * a field that stayed unreadable the whole time is ambiguous —
     * [InsertionReadback.ChangedWithoutTranscript], never retried, straight
     * to the clipboard, exactly like a single-shot unreadable read-back.
     */
    fun exhaustedVerdict(lastSample: String?): InsertionReadback =
        if (lastSample == null) {
            InsertionReadback.ChangedWithoutTranscript
        } else {
            InsertionReadback.FieldUnchanged
        }
}
