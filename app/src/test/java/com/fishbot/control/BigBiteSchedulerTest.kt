package com.fishbot.control

import com.fishbot.vision.BigBiteCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BigBiteSchedulerTest {
    private val candidate = BigBiteCandidate(
        centerX = 800f,
        centerY = 360f,
        widthPx = 115,
        heightPx = 112,
        areaPx = 8_000,
        medianHue = 12,
        avgR = 239,
        avgG = 131,
        avgB = 102,
        frameWidth = 1600,
        frameHeight = 720,
    )

    @Test
    fun tapsImmediatelyOnFirstFrame() {
        val scheduler = BigBiteScheduler()
        assertEquals(BigBiteAction.TAP, scheduler.onFrame(1_000, candidate, false, true))
        assertTrue(scheduler.active)
        assertEquals(1, scheduler.attempts)
    }

    @Test
    fun succeedsWhenBarAppears() {
        val scheduler = BigBiteScheduler()
        scheduler.onFrame(1_000, candidate, false, true)
        assertEquals(BigBiteAction.SUCCESS, scheduler.onFrame(1_016, candidate, true, true))
        assertFalse(scheduler.active)
        assertEquals(16L, scheduler.lastEvent?.ageMs)
        assertEquals("bar", scheduler.lastEvent?.reason)
    }

    @Test
    fun oneFrameButtonSucceedsWhenGone() {
        val scheduler = BigBiteScheduler()
        scheduler.onFrame(1_000, candidate, false, true)
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(1_016, null, false, true))
        assertEquals(BigBiteAction.SUCCESS, scheduler.onFrame(1_032, null, false, true))
        assertEquals("gone", scheduler.lastEvent?.reason)
    }

    @Test
    fun retriesEvery150msAndStopsAfterThreeAttempts() {
        val scheduler = BigBiteScheduler()
        assertEquals(BigBiteAction.TAP, scheduler.onFrame(1_000, candidate, false, true))
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(1_100, candidate, false, true))
        assertEquals(BigBiteAction.TAP, scheduler.onFrame(1_150, candidate, false, true))
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(1_200, candidate, false, true))
        assertEquals(BigBiteAction.TAP, scheduler.onFrame(1_300, candidate, false, true))
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(1_400, candidate, false, true))
        assertEquals(BigBiteAction.FAILED, scheduler.onFrame(1_450, candidate, false, true))
        assertFalse(scheduler.active)
        assertEquals(3, scheduler.lastEvent?.attempts)
        assertEquals("3 attempts", scheduler.lastEvent?.reason)
    }

    @Test
    fun smallButtonCountsAsGone() {
        val scheduler = BigBiteScheduler()
        scheduler.onFrame(1_000, candidate, false, true)
        val tiny = candidate.copy(areaPx = 1_000)
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(1_016, tiny, false, true))
        assertEquals(BigBiteAction.SUCCESS, scheduler.onFrame(1_032, tiny, false, true))
    }

    @Test
    fun leavingWaitingWithoutBarFails() {
        val scheduler = BigBiteScheduler()
        scheduler.onFrame(1_000, candidate, false, true)
        assertEquals(BigBiteAction.FAILED, scheduler.onFrame(1_016, candidate, false, false))
        assertEquals("state", scheduler.lastEvent?.reason)
    }

    @Test
    fun injectionFailureKeepsAge() {
        val scheduler = BigBiteScheduler()
        scheduler.onFrame(1_000, candidate, false, true)
        scheduler.onTapFailed(1_020)
        assertFalse(scheduler.active)
        assertEquals("inject", scheduler.lastEvent?.reason)
        assertEquals(20L, scheduler.lastEvent?.ageMs)
    }

    @Test
    fun resetClearsState() {
        val scheduler = BigBiteScheduler()
        scheduler.onFrame(1_000, candidate, false, true)
        scheduler.reset()
        assertFalse(scheduler.active)
        assertEquals(0, scheduler.attempts)
        assertEquals(null, scheduler.lastEvent)
    }
}
