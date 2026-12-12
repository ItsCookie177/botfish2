package com.fishbot.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OverlayMathTest {

    @Test
    fun pillSnapsOnlyInsideEdgeZone() {
        assertEquals(PillSnap.LEFT, OverlayMath.snapSide(x = 20, width = 200, screenWidth = 1080, zone = 48))
        assertEquals(PillSnap.RIGHT, OverlayMath.snapSide(x = 850, width = 200, screenWidth = 1080, zone = 48))
        assertNull(OverlayMath.snapSide(x = 400, width = 200, screenWidth = 1080, zone = 48))
    }

    @Test
    fun snappedXKeepsSixDpMargin() {
        assertEquals(6, OverlayMath.snappedX(PillSnap.LEFT, width = 200, screenWidth = 1080, margin = 6))
        assertEquals(874, OverlayMath.snappedX(PillSnap.RIGHT, width = 200, screenWidth = 1080, margin = 6))
    }

    @Test
    fun pillStaysInsideScreenWhileDragged() {
        assertEquals(IntPosition(0, 0), OverlayMath.clampPillPosition(-20, -40, 200, 52, 1080, 2400))
        assertEquals(
            IntPosition(880, 2348),
            OverlayMath.clampPillPosition(1200, 2500, 200, 52, 1080, 2400),
        )
    }

    @Test
    fun panelIsCenteredAndFitsSmallLandscape() {
        val full = OverlayMath.panelBounds(1080f, 2400f, 1560f, 900f, 72f)
        assertEquals(540f, (full.left + full.right) / 2f, 0.01f)
        assertEquals(1200f, (full.top + full.bottom) / 2f, 0.01f)
        assertEquals(936f, full.width, 0.01f)
        assertEquals(900f, full.height, 0.01f)

        val small = OverlayMath.panelBounds(1080f, 1080f, 1560f, 900f, 72f)
        assertEquals(936f, small.width, 0.01f)
        assertEquals(900f, small.height, 0.01f)
        assertEquals(72f, small.left, 0.01f)
        assertEquals(90f, small.top, 0.01f)
    }

    @Test
    fun sliderSnapsToStep() {
        assertEquals(1500, OverlayMath.sliderValue(500f, 1000f, 500, 2500, 25, 33f))
        assertEquals(500, OverlayMath.sliderValue(0f, 1000f, 500, 2500, 25, 33f))
        assertEquals(2500, OverlayMath.sliderValue(1000f, 1000f, 500, 2500, 25, 33f))
    }
}
