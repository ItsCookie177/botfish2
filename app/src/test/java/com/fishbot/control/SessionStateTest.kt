package com.fishbot.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionStateTest {

    @Test
    fun fishCountIsPerCaptureSessionAndSurvivesBotToggle() {
        val s = SessionState()
        s.captureStarted()
        assertEquals(0, s.fish)

        repeat(5) { s.caughtFish() }
        assertEquals(5, s.fish)

        // Bot stop/start tidak mereset; capture tetap jalan.
        s.onBotStarted()
        assertEquals(5, s.fish)

        repeat(2) { s.caughtFish() }
        assertEquals(7, s.fish)

        // Capture berhenti -> 0; capture mulai -> 0.
        s.captureStopped()
        assertEquals(0, s.fish)
        s.captureStarted()
        assertEquals(0, s.fish)
    }

    @Test
    fun captureStopResetsAfterErrorOrPermissionLoss() {
        val s = SessionState()
        s.captureStarted()
        repeat(3) { s.caughtFish() }
        assertEquals(3, s.fish)
        // Capture error / izin dicabut memanggil captureStopped.
        s.captureStopped()
        assertEquals(0, s.fish)
    }

    @Test
    fun bagEmptiedClearsLatchButKeepsFish() {
        val s = SessionState()
        s.captureStarted()
        repeat(4) { s.caughtFish() }
        s.onBagFull()
        assertTrue(s.bagFull)

        // Recheck berkala menemukan tas kosong: latch lepas, ikan tetap.
        s.bagEmptied()
        assertFalse(s.bagFull)
        assertEquals(4, s.fish)
    }

    @Test
    fun bagFullLatchesUntilBotStartsOrCaptureStops() {
        val s = SessionState()
        s.captureStarted()
        s.caughtFish()
        s.onBagFull()
        assertTrue(s.bagFull)
        assertEquals("ikan tetap tampil saat tas penuh", 1, s.fish)

        s.onBotStarted()
        assertFalse(s.bagFull)
        assertEquals("ikan tidak reset saat bot dijalankan lagi", 1, s.fish)

        s.onBagFull()
        assertTrue(s.bagFull)
        s.captureStopped()
        assertFalse(s.bagFull)
        assertEquals(0, s.fish)
    }
}
