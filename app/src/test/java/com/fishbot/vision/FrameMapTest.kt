package com.fishbot.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameMapTest {
    @Test
    fun mapsScaledFrameToRealScreen() {
        val map = FrameMap(
            frameWidth = 800,
            frameHeight = 360,
            screenWidth = 2400,
            screenHeight = 1080,
        )
        assertTrue(map.usable)
        assertEquals(3f, map.scaleX, 1e-4f)
        assertEquals(3f, map.scaleY, 1e-4f)
        assertEquals(600f, map.toScreenX(200f), 0.01f)
        assertEquals(540f, map.toScreenY(180f), 0.01f)
    }

    @Test
    fun appliesRoiOriginOffset() {
        val map = FrameMap(
            frameWidth = 400,
            frameHeight = 180,
            screenWidth = 2400,
            screenHeight = 1080,
            originX = 100,
            originY = 20,
        )
        assertTrue(map.usable)
        assertEquals(6f, map.scaleX, 1e-4f)
        assertEquals(900f, map.toScreenX(50f), 0.01f)
        assertEquals(180f, map.toScreenY(10f), 0.01f)
    }

    @Test
    fun clampsToScreenBounds() {
        val map = FrameMap(800, 360, 2400, 1080)
        assertEquals(0f, map.toScreenX(-50f), 0.01f)
        assertEquals(0f, map.toScreenY(-50f), 0.01f)
        assertEquals(2399f, map.toScreenX(900f), 0.01f)
        assertEquals(1079f, map.toScreenY(400f), 0.01f)
    }

    @Test
    fun rejectsFrameFromDifferentOrientation() {
        val portraitFrameLandscapeScreen = FrameMap(360, 800, 2400, 1080)
        assertFalse(portraitFrameLandscapeScreen.usable)
        val landscapeFramePortraitScreen = FrameMap(800, 360, 1080, 2400)
        assertFalse(landscapeFramePortraitScreen.usable)
    }

    @Test
    fun rejectsAspectMismatchFromStaleRotationFrame() {
        val stretched = FrameMap(800, 800, 2400, 1080)
        assertFalse(stretched.usable)
        val rotatedAspect = FrameMap(1080, 800, 1080, 2400)
        assertFalse(rotatedAspect.usable)
    }

    @Test
    fun acceptsPortraitFrameOnPortraitScreen() {
        val map = FrameMap(360, 800, 1080, 2400)
        assertTrue(map.usable)
        assertEquals(3f, map.scaleX, 1e-4f)
        assertEquals(3f, map.scaleY, 1e-4f)
    }
}
