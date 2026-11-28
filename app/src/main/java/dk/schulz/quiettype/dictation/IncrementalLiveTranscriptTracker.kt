package dk.schulz.quiettype.dictation

/**
 * Tracks live transcript commits for incremental offline decoding.
 *
 * Live decodes cover only the audio of the current *region* — the span since
 * the last committed text — so decode work per tick is O(new audio) instead of
 * re-decoding the whole session every interval. Each region owns a
 * [LiveTranscriptSegmenter]; stable words of the region's latest decode are
 * committed as they appear. When the region grows past [maxWindowSamples], its
 * remaining text is force-committed and a fresh region starts at the current
 * audio end, bounding window size for arbitrarily long dictations.
 *
 * The final decode only needs to cover the current region's audio (the tail);
 * [onFinalTailDecoded] commits whatever the tail decode produced.
 *
 * Known v1 tradeoff: a force-commit boundary can split the word being spoken
 * at that instant. Regions are capped at [maxWindowSamples], so this only
 * affects dictations longer than the cap.
 */
class IncrementalLiveTranscriptTracker(
    private val maxWindowSamples: Int,
) {
    private var regionStartSamples = 0
    private var segmenter = LiveTranscriptSegmenter()    /** Audio sample index where the current (uncommitted) region starts. */
    fun regionStart(): Int = regionStartSamples

    /**
     * Feeds the decode of the region's audio and returns newly committed text.
     * [windowEndSamples] must be the total samples captured when the decode
     * ran; the caller decodes starting at [regionStart].
     */
    fun onWindowDecoded(windowText: String, windowEndSamples: Int): String? {
        val trimmed = windowText.trim()
        var delta = segmenter.nextStableSegment(trimmed)
        if (windowEndSamples - regionStartSamples >= maxWindowSamples) {
            delta = joinDeltas(delta, segmenter.remainingSegment(trimmed))
            regionStartSamples = windowEndSamples
            segmenter = LiveTranscriptSegmenter()
        }
        return delta
    }

    /** Commits the remaining text of the final tail decode as the last delta. */
    fun onFinalTailDecoded(tailText: String): String? = segmenter.remainingSegment(tailText.trim())

    private fun joinDeltas(first: String?, second: String?): String? = when {
        first == null -> second
        second == null -> first
        else -> "$first $second"
    }

    companion object {
        const val DefaultMaxWindowSeconds = 10
    }
}
