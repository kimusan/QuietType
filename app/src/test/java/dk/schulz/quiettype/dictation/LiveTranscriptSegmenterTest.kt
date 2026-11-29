package dk.schulz.quiettype.dictation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveTranscriptSegmenterTest {
    @Test
    fun emitsCompletedSentencesOnlyOnce() {
        val segmenter = LiveTranscriptSegmenter()

        assertNull(segmenter.nextCompletedSegment("hello wor"))
        assertEquals("hello world.", segmenter.nextCompletedSegment("hello world. this is"))
        assertNull(segmenter.nextCompletedSegment("hello world. this is"))
        assertEquals("this is live.", segmenter.nextCompletedSegment("hello world. this is live."))
    }

    @Test
    fun emitsStableWordChunksWhenStreamingModelHasNoPunctuation() {
        val segmenter = LiveTranscriptSegmenter()

        assertNull(segmenter.nextStableSegment("HELLO"))
        assertEquals("Hello", segmenter.nextStableSegment("HELLO WORLD"))
        assertEquals("world", segmenter.nextStableSegment("HELLO WORLD THIS"))
        assertEquals("this is", segmenter.nextStableSegment("HELLO WORLD THIS IS LIVE"))
    }

    @Test
    fun remainingSegmentReturnsUncommittedTailAtStop() {
        val segmenter = LiveTranscriptSegmenter()

        assertEquals("First sentence.", segmenter.nextCompletedSegment("FIRST SENTENCE. UNFINISHED TAIL"))
        // The tail follows a sentence terminal, so the formatting pass
        // capitalizes it like a new sentence.
        assertEquals("Unfinished tail", segmenter.remainingSegment("FIRST SENTENCE. UNFINISHED TAIL"))
        assertNull(segmenter.remainingSegment("FIRST SENTENCE. UNFINISHED TAIL"))
    }

    @Test
    fun preservesMixedCaseTranscripts() {
        val segmenter = LiveTranscriptSegmenter()

        assertEquals("Hello", segmenter.nextStableSegment("Hello world"))
        assertEquals("world", segmenter.remainingSegment("Hello world"))
    }

    @Test
    fun newlineIsACommitBoundaryAndSurvivesTheCommit() {
        val segmenter = LiveTranscriptSegmenter()

        // The model transcribes a short pause as a newline; the word before it
        // commits with the line break intact instead of stalling.
        assertEquals("hello", segmenter.nextStableSegment("hello world"))
        assertEquals("world\n", segmenter.nextStableSegment("hello world\ntoday"))
        assertNull(segmenter.nextStableSegment("hello world\ntoday"))
        assertEquals("today", segmenter.nextStableSegment("hello world\ntoday more"))
    }

    @Test
    fun newlineAfterASpaceCommitsAsAStandaloneLineBreak() {
        val segmenter = LiveTranscriptSegmenter()

        assertEquals("hello", segmenter.nextStableSegment("hello world"))
        assertEquals("\n", segmenter.nextStableSegment("hello \nnext"))
    }

    @Test
    fun allCapsSegmentGetsSentenceFormattingAcrossLineBreaks() {
        val segmenter = LiveTranscriptSegmenter()

        assertEquals("Hello", segmenter.nextStableSegment("HELLO WORLD"))
        assertEquals("world\n", segmenter.nextStableSegment("HELLO WORLD\nTODAY MORE"))
        // The segment after the line break starts a new sentence: capitalized.
        assertEquals("Today", segmenter.nextStableSegment("HELLO WORLD\nTODAY MORE"))
    }

    @Test
    fun allCapsSegmentCapitalizesAfterSentenceTerminalsInsideIt() {
        val segmenter = LiveTranscriptSegmenter()

        // The force-commit path can hand the segmenter a whole sentence at
        // once; letters after an internal terminal still get capitalized.
        assertEquals("Hello world. Today", segmenter.remainingSegment("HELLO WORLD. TODAY"))
    }

    @Test
    fun trailingSpacesAroundANewlineAreNormalized() {
        val segmenter = LiveTranscriptSegmenter()

        assertEquals("hello\n", segmenter.nextStableSegment("hello \n today"))
    }

    @Test
    fun voiceCommandInAStableSegmentMapsToPunctuation() {
        val segmenter = LiveTranscriptSegmenter()

        // Mixed-case segment: the command maps but the first letter is not
        // capitalized (the transcript may append mid-sentence).
        assertEquals("hej, med", segmenter.nextStableSegment("hej komma med dig "))
        assertEquals("dig", segmenter.remainingSegment("hej komma med dig "))
    }

    @Test
    fun mappedPeriodStartsANewSentenceForTheNextSegment() {
        val segmenter = LiveTranscriptSegmenter()

        // "PUNKTUM" ends the first segment as a mapped period; the next
        // segment is a sentence start and gets all-caps formatting.
        assertEquals("Første.", segmenter.nextStableSegment("FØRSTE PUNKTUM SEJ "))
        assertEquals("Sej", segmenter.nextStableSegment("FØRSTE PUNKTUM SEJ SAG"))
    }

    @Test
    fun allCapsSegmentCapitalizesAfterMappedTerminalsInsideIt() {
        val segmenter = LiveTranscriptSegmenter()

        // Force-commit path: internal mapped terminals format like native
        // ones.
        assertEquals("Hello world. Today", segmenter.remainingSegment("HELLO WORLD PUNKTUM TODAY"))
    }

    @Test
    fun mappedNewlineBehavesLikeANativeNewline() {
        val segmenter = LiveTranscriptSegmenter()

        assertEquals("hello\nToday", segmenter.remainingSegment("hello new line today"))
    }
}
