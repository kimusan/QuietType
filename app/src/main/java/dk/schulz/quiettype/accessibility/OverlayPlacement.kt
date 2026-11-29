package dk.schulz.quiettype.accessibility

data class OverlayPosition(
    val xDp: Int,
    val yDp: Int,
)

object OverlayPlacementPolicy {
    val DefaultPosition = OverlayPosition(
        xDp = 16,
        yDp = 320,
    )

    // The default position keeps a margin above whatever sits at the bottom
    // of the screen — most often the IME, whose top edge we measure at
    // attach time so the bubble does not hide behind the keyboard.
    const val DefaultBottomMarginDp = 16

    fun toPx(position: OverlayPosition, density: Float): Pair<Int, Int> =
        (position.xDp * density).toInt().coerceAtLeast(0) to
            (position.yDp * density).toInt().coerceAtLeast(0)

    fun fromPx(x: Int, y: Int, density: Float): OverlayPosition = OverlayPosition(
        xDp = (x / density).toInt().coerceAtLeast(0),
        yDp = (y / density).toInt().coerceAtLeast(0),
    )

    /**
     * The position the overlay should use, given the persisted position and
     * the IME's top edge in pixels (null when no IME window is visible). A
     * user-dragged position is law and passes through untouched; only the
     * default position adapts, sitting [DefaultBottomMarginDp] above the
     * keyboard when one is showing.
     */
    fun effectivePosition(
        persisted: OverlayPosition,
        imeTopPx: Int?,
        density: Float,
        screenHeightPx: Int,
    ): OverlayPosition {
        if (persisted != DefaultPosition) return persisted
        if (imeTopPx == null || imeTopPx <= 0 || imeTopPx >= screenHeightPx) return DefaultPosition
        val aboveKeyboardDp = ((screenHeightPx - imeTopPx) / density).toInt()
        return DefaultPosition.copy(yDp = aboveKeyboardDp + DefaultBottomMarginDp)
    }
}
