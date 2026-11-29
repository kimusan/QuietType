package dk.schulz.quiettype.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadbackSettlePolicyTest {
    @Test
    fun unchangedSampleIsInconclusive() {
        assertNull(ReadbackSettlePolicy.sampleVerdict("old", "old", "hello"))
    }

    @Test
    fun unreadableSampleIsInconclusive() {
        assertNull(ReadbackSettlePolicy.sampleVerdict("old", null, "hello"))
    }

    @Test
    fun sampleContainingTheTranscriptIsInserted() {
        assertEquals(
            InsertionReadback.Inserted,
            ReadbackSettlePolicy.sampleVerdict("old", "old hello", "hello"),
        )
    }

    @Test
    fun changedSampleWithoutTheTranscriptIsTerminal() {
        assertEquals(
            InsertionReadback.ChangedWithoutTranscript,
            ReadbackSettlePolicy.sampleVerdict("old", "1234", "hello"),
        )
    }

    @Test
    fun exhaustedSettlingWithARealSampleMeansGenuinelyUnchanged() {
        assertEquals(InsertionReadback.FieldUnchanged, ReadbackSettlePolicy.exhaustedVerdict("old"))
    }

    @Test
    fun exhaustedSettlingWithAnUnreadableFieldStaysAmbiguous() {
        // Never retried: an unreadable field must not trigger a second insert.
        assertEquals(InsertionReadback.ChangedWithoutTranscript, ReadbackSettlePolicy.exhaustedVerdict(null))
    }
}
