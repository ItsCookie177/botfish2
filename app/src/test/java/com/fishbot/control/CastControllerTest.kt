package com.fishbot.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CastControllerTest {

    private fun controller() = CastController(
        threshold = 0.92f,
        releaseDelayMs = 60,
        maxHoldMs = 4_000,
        adaptive = false,
        latencyMs = 120,
    )

    @Test
    fun doesNotReleaseBelowThreshold() {
        val c = controller()
        c.start(0)
        assertEquals(CastController.Action.NONE, c.update(0.5f, 100))
        assertEquals(CastController.Action.NONE, c.update(0.8f, 200))
        assertEquals(CastController.Action.NONE, c.update(0.91f, 300))
    }

    @Test
    fun waitsReleaseDelayAfterThreshold() {
        val c = controller()
        c.start(0)
        assertEquals(CastController.Action.NONE, c.update(0.93f, 100))
        assertEquals(CastController.Action.NONE, c.update(0.93f, 130))
        assertEquals(CastController.Action.RELEASE, c.update(0.93f, 160))
    }

    @Test
    fun delayAlsoAppliesWhenBarJumpsToFull() {
        val c = controller()
        c.start(0)
        assertEquals(CastController.Action.NONE, c.update(1f, 50))
        assertEquals(CastController.Action.RELEASE, c.update(1f, 110))
    }

    @Test
    fun longerDelayDelaysFullBarFurther() {
        val c = CastController(
            threshold = 0.92f,
            releaseDelayMs = 250,
            maxHoldMs = 4_000,
            adaptive = false,
            latencyMs = 120,
        )
        c.start(0)
        assertEquals(CastController.Action.NONE, c.update(1f, 50))
        assertEquals(CastController.Action.NONE, c.update(1f, 290))
        assertEquals(CastController.Action.RELEASE, c.update(1f, 300))
    }

    @Test
    fun forcesReleaseAtMaxHold() {
        val c = controller()
        c.start(0)
        assertEquals(CastController.Action.NONE, c.update(0.4f, 3_900))
        assertEquals(CastController.Action.RELEASE, c.update(0.4f, 4_000))
    }

    @Test
    fun adaptiveReleasesBeforeThresholdWhenLatencyBudgetReached() {
        val c = CastController(
            threshold = 0.92f,
            releaseDelayMs = 60,
            maxHoldMs = 4_000,
            adaptive = true,
            latencyMs = 120,
        )
        c.start(0)
        assertEquals(CastController.Action.NONE, c.update(0.5f, 100))
        assertEquals(CastController.Action.NONE, c.update(0.7f, 300))
        assertEquals(CastController.Action.NONE, c.update(0.85f, 500))
        assertTrue(c.update(0.9f, 700) == CastController.Action.RELEASE)
        assertTrue(c.reason?.startsWith("prediksi") == true)
    }

    @Test
    fun levelBarBelowThresholdKeepsWaitingUntilMaxHold() {
        val c = controller()
        c.start(0)
        assertEquals(CastController.Action.NONE, c.update(0.7f, 100))
        assertEquals(CastController.Action.NONE, c.update(0.7f, 3_999))
        assertEquals(CastController.Action.RELEASE, c.update(0.7f, 4_000))
    }
}
