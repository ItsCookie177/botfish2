package com.fishbot.control

import com.fishbot.vision.BarReading
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControllerTest {

    private val controller = Controller(lookaheadMs = 150f, deadzone = 10f)

    private fun bar(top: Int, bottom: Int, fish: Int?) =
        BarReading(top, bottom, fish, boxConfidence = 1f, fishConfidence = 1f)

    @Test
    fun holdsWhenBoxBelowFish() {
        assertTrue(controller.update(bar(200, 240, fish = 100), now = 0))
    }

    @Test
    fun releasesWhenBoxAboveFish() {
        assertFalse(controller.update(bar(60, 100, fish = 200), now = 0))
    }

    @Test
    fun keepsPreviousInsideDeadzone() {
        assertTrue(controller.update(bar(200, 240, fish = 100), now = 0))
        assertTrue(controller.update(bar(140, 180, fish = 95), now = 50))
        assertTrue(controller.update(bar(140, 180, fish = 110), now = 100))
    }

    @Test
    fun lookaheadReleasesBeforeCrossingFish() {
        assertTrue(controller.update(bar(200, 240, fish = 150), now = 0))
        assertFalse(controller.update(bar(160, 200, fish = 150), now = 50))
    }

    @Test
    fun resetClearsHold() {
        assertTrue(controller.update(bar(200, 240, fish = 100), now = 0))
        controller.reset()
        assertTrue(controller.update(bar(200, 240, fish = 100), now = 1000))
    }
}
