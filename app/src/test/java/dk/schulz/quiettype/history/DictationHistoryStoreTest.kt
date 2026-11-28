package dk.schulz.quiettype.history

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DictationHistoryStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val store = DictationHistoryStore(context)

    @Test
    fun recordedTranscriptsRoundTripThroughPreferences() {
        store.clear()

        store.recordTranscript("hello | 100% new\nline", historyEnabled = true)

        val entries = store.load()
        assertEquals(1, entries.size)
        assertEquals("hello | 100% new\nline", entries.single().text)
    }

    @Test
    fun recordingRespectsTheHistoryPolicy() {
        store.clear()

        store.recordTranscript("kept", historyEnabled = true)
        store.recordTranscript("ignored: history off", historyEnabled = false)
        store.recordTranscript("   ", historyEnabled = true)

        assertEquals(listOf("kept"), store.load().map { it.text })
    }

    @Test
    fun deleteRemovesOnlyTheTargetEntry() {
        store.clear()
        store.recordTranscript("first", historyEnabled = true)
        store.recordTranscript("second", historyEnabled = true)
        val firstId = store.load().last().id

        store.delete(firstId)

        assertEquals(listOf("second"), store.load().map { it.text })
    }

    @Test
    fun historyIsCappedAtThePolicyMaximum() {
        store.clear()

        repeat(DictationHistoryPolicy.MaxEntries + 5) { index ->
            store.recordTranscript("entry $index", historyEnabled = true)
        }

        val entries = store.load()
        assertEquals(DictationHistoryPolicy.MaxEntries, entries.size)
        // Newest entry wins; the overflow is dropped oldest-first.
        assertEquals("entry ${DictationHistoryPolicy.MaxEntries + 4}", entries.first().text)
        assertTrue(entries.none { it.text.startsWith("entry 0") || it.text.startsWith("entry 1 ") || it.text == "entry 1" })
    }
}
