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
    fun resumeContinuesFromPausedValueWithoutReset() {
        val timer = SessionTimer()
        timer.start(1_000)
        assertEquals(4_000L, timer.elapsedMs(5_000))
        timer.stop(5_000)
        assertEquals(4_000L, timer.elapsedMs(60_000))
        // Bot OFF/ON: lanjut dari 4 detik, bukan reset ke 0.
        timer.resume(60_000)
        assertEquals(4_000L, timer.elapsedMs(60_000))
        assertEquals(6_500L, timer.elapsedMs(62_500))
        timer.resume(70_000) // idempotent saat sudah jalan
        assertEquals(6_500L, timer.elapsedMs(62_500))
        // Reset hanya saat start sesi capture baru.
        timer.start(80_000)
        assertEquals(0L, timer.elapsedMs(80_000))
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
