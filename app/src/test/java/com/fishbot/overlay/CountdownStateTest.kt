package com.fishbot.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CountdownStateTest {
    private val fiveMin = 5 * 60_000L

    @Test
    fun perOnOffStartsFullEveryOn() {
        val c = CountdownState()
        c.configure(fiveMin, PillTimerMode.PER_ON_OFF, true, true, 1_000)
        assertEquals(fiveMin, c.remainingMs(1_000))
        assertEquals(fiveMin - 60_000L, c.remainingMs(61_000))

        c.configure(fiveMin, PillTimerMode.PER_ON_OFF, true, false, 61_000)
        assertEquals(fiveMin - 60_000L, c.remainingMs(120_000))

        c.configure(fiveMin, PillTimerMode.PER_ON_OFF, true, true, 200_000)
        assertEquals(fiveMin, c.remainingMs(200_000))
        assertEquals(fiveMin - 30_000L, c.remainingMs(230_000))
    }

    @Test
    fun perSessionResumesRemainingAfterPause() {
        val c = CountdownState()
        c.configure(fiveMin, PillTimerMode.PER_SESSION, true, true, 1_000)
        assertEquals(fiveMin - 60_000L, c.remainingMs(61_000))

        c.configure(fiveMin, PillTimerMode.PER_SESSION, true, false, 61_000)
        assertEquals(fiveMin - 60_000L, c.remainingMs(300_000))

        c.configure(fiveMin, PillTimerMode.PER_SESSION, true, true, 300_000)
        assertEquals(fiveMin - 60_000L, c.remainingMs(300_000))
        assertEquals(fiveMin - 90_000L, c.remainingMs(330_000))
    }

    @Test
    fun expiredCountdownStartsFullNextOn() {
        val c = CountdownState()
        c.configure(fiveMin, PillTimerMode.PER_SESSION, true, true, 0)
        assertFalse(c.isExpired(fiveMin - 1))
        assertTrue(c.isExpired(fiveMin))
        assertEquals(0L, c.remainingMs(fiveMin))

        c.configure(fiveMin, PillTimerMode.PER_SESSION, true, false, fiveMin)
        c.configure(fiveMin, PillTimerMode.PER_SESSION, true, true, fiveMin + 10_000)
        assertEquals(fiveMin, c.remainingMs(fiveMin + 10_000))
    }

    @Test
    fun captureStopResetsRemainingToFull() {
        val c = CountdownState()
        c.configure(fiveMin, PillTimerMode.PER_SESSION, true, true, 0)
        assertEquals(fiveMin - 120_000L, c.remainingMs(120_000))
        c.onCaptureReset(120_000, botRunning = false)
        assertEquals(fiveMin, c.remainingMs(500_000))
    }

    @Test
    fun durationChangeStoppedResetsFullAndRunningKeepsElapsed() {
        val c = CountdownState()
        c.configure(fiveMin, PillTimerMode.PER_SESSION, true, false, 0)
        assertEquals(fiveMin, c.remainingMs(60_000))
        c.configure(10 * 60_000L, PillTimerMode.PER_SESSION, true, false, 100_000)
        assertEquals(10 * 60_000L, c.remainingMs(100_000))

        c.configure(10 * 60_000L, PillTimerMode.PER_SESSION, true, true, 200_000)
        assertEquals(10 * 60_000L - 60_000L, c.remainingMs(260_000))
        // Saat jalan: durasi baru - waktu berjalan (60 dtk), bukan reset penuh.
        c.configure(fiveMin, PillTimerMode.PER_SESSION, true, true, 260_000)
        assertEquals(fiveMin - 60_000L, c.remainingMs(260_000))
        // Lebih pendek dari waktu berjalan -> min 0.
        c.configure(30_000L, PillTimerMode.PER_SESSION, true, true, 260_000)
        assertEquals(0L, c.remainingMs(260_000))
    }

    @Test
    fun fishTargetOnlyStopsWhenCrossedFromBelow() {
        assertFalse(PillAutoStop.targetReached(previousFish = 15, currentFish = 16, targetFish = 10))
        assertFalse(PillAutoStop.targetReached(previousFish = 15, currentFish = 15, targetFish = 20))
        assertFalse(PillAutoStop.targetReached(previousFish = 20, currentFish = 21, targetFish = 20))
        assertTrue(PillAutoStop.targetReached(previousFish = 19, currentFish = 20, targetFish = 20))
        assertTrue(PillAutoStop.targetReached(previousFish = 15, currentFish = 25, targetFish = 20))
    }

    @Test
    fun targetChipAndWarningFor15Versus10() {
        val c = PillConfig(targetEnabled = true, targetFish = 10)
        assertEquals("15/10", PillFormatting.fishChipText(15, c))
        assertEquals(
            "Sekarang 15 ikan, target harus lebih besar.",
            PillFormatting.targetWarning(15, c),
        )
        assertEquals(null, PillFormatting.targetWarning(9, c))
        assertEquals(null, PillFormatting.targetWarning(15, c.copy(targetEnabled = false)))
        val ok = PillConfig(targetEnabled = true, targetFish = 20)
        assertEquals("15/20", PillFormatting.fishChipText(15, ok))
        assertEquals(null, PillFormatting.targetWarning(15, ok))
    }

    @Test
    fun glassAlphaTurnsMoreTransparentAsBlurRises() {
        assertEquals(0.85f, PillFormatting.glassSurfaceAlpha(0), 0.001f)
        assertEquals(0.55f, PillFormatting.glassSurfaceAlpha(24), 0.001f)
        assertTrue(
            PillFormatting.glassSurfaceAlpha(12) < PillFormatting.glassSurfaceAlpha(0),
        )
        assertTrue(PillFormatting.glassSurfaceAlpha(12) > PillFormatting.glassSurfaceAlpha(24))
    }

    @Test
    fun controlSurfaceThirdLevelAndPressedTint() {
        val palette = OverlayTheme.Launcher
        val normal = OverlayTheme.controlSurface(palette)
        val pressed = OverlayTheme.controlSurface(palette, pressed = true)
        assertTrue(palette.surface2 != normal)
        assertTrue(normal != pressed)
        // Dekat #3B3B41..#3F3F45 dari ink 10% di atas surface2 Launcher.
        assertTrue(normal.red in 0.22f..0.27f)
        assertTrue(normal.blue > normal.red)
    }
}
