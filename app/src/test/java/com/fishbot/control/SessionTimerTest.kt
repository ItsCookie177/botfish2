package com.fishbot.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionTimerTest {

    @Test
    fun startsAtZeroStopsAndKeepsLastValue() {
        val timer = SessionTimer()
        assertEquals(0L, timer.elapsedMs(1_000))
        timer.start(1_000)
        assertTrue(timer.running)
        assertEquals(4_500L, timer.elapsedMs(5_500))
        timer.stop(5_500)
        assertFalse(timer.running)
        assertEquals(4_500L, timer.elapsedMs(60_000))
        timer.stop(70_000)
        assertEquals(4_500L, timer.elapsedMs(80_000))
    }

    @Test
    fun startAgainResetsToZero() {
        val timer = SessionTimer()
        timer.start(1_000)
        timer.stop(8_000)
        assertEquals(7_000L, timer.elapsedMs(20_000))
        timer.start(20_000)
        assertEquals(0L, timer.elapsedMs(20_000))
        assertEquals(2_000L, timer.elapsedMs(22_000))
    }

    @Test
    fun formatsHoursMinutesSeconds() {
        assertEquals("0:00:00", formatSessionTime(0))
        assertEquals("0:00:05", formatSessionTime(5_900))
        assertEquals("0:01:00", formatSessionTime(60_000))
        assertEquals("1:02:03", formatSessionTime(3_723_000))
        assertEquals("0:00:00", formatSessionTime(-1_000))
    }
}
