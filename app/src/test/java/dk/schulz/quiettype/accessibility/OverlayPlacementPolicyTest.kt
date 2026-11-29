package dk.schulz.quiettype.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayPlacementPolicyTest {
    @Test
    fun defaultPositionSitsAboveTypicalKeyboardArea() {
        assertEquals(16, OverlayPlacementPolicy.DefaultPosition.xDp)
        assertTrue(OverlayPlacementPolicy.DefaultPosition.yDp >= 320)
    }

    @Test
    fun overlayPositionRoundTripsBetweenDpSettingsAndWindowPixels() {
        val saved = OverlayPosition(xDp = 24, yDp = 360)

        val (xPx, yPx) = OverlayPlacementPolicy.toPx(saved, density = 2f)
        val restored = OverlayPlacementPolicy.fromPx(xPx, yPx, density = 2f)

        assertEquals(saved, restored)
    }

    @Test
    fun defaultPositionRisesAboveTheVisibleKeyboard() {
        // 2400px screen, keyboard top at 1800px, density 2 → 300dp keyboard.
        val effective = OverlayPlacementPolicy.effectivePosition(
            persisted = OverlayPlacementPolicy.DefaultPosition,
            imeTopPx = 1800,
            density = 2f,
            screenHeightPx = 2400,
        )

        assertEquals(OverlayPlacementPolicy.DefaultPosition.xDp, effective.xDp)
        assertEquals(300 + OverlayPlacementPolicy.DefaultBottomMarginDp, effective.yDp)
    }

    @Test
    fun defaultPositionIsUnchangedWithoutAVisibleKeyboard() {
        assertEquals(
            OverlayPlacementPolicy.DefaultPosition,
            OverlayPlacementPolicy.effectivePosition(
                persisted = OverlayPlacementPolicy.DefaultPosition,
                imeTopPx = null,
                density = 2f,
                screenHeightPx = 2400,
            ),
        )
        // Degenerate IME bounds are treated as "not visible".
        assertEquals(
            OverlayPlacementPolicy.DefaultPosition,
            OverlayPlacementPolicy.effectivePosition(
                persisted = OverlayPlacementPolicy.DefaultPosition,
                imeTopPx = 2400,
                density = 2f,
                screenHeightPx = 2400,
            ),
        )
    }

    @Test
    fun userDraggedPositionsPassThroughUntouched() {
        val custom = OverlayPosition(xDp = 40, yDp = 200)

        assertEquals(
            custom,
            OverlayPlacementPolicy.effectivePosition(custom, imeTopPx = 1800, density = 2f, screenHeightPx = 2400),
        )
        assertEquals(
            custom,
            OverlayPlacementPolicy.effectivePosition(custom, imeTopPx = null, density = 2f, screenHeightPx = 2400),
        )
    }
}
