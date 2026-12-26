package com.fishbot.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayBackdropTest {
    @Test
    fun blurOnlyAvailableOnApi31WithCrossWindowEnabled() {
        assertFalse(OverlayBackdropPolicy.blurAvailable(30, true))
        assertFalse(OverlayBackdropPolicy.blurAvailable(31, false))
        assertTrue(OverlayBackdropPolicy.blurAvailable(31, true))
        assertTrue(OverlayBackdropPolicy.blurAvailable(34, true))
    }

    @Test
    fun panelBlurDisabledWhileCaptureOrBotRuns() {
        assertFalse(OverlayBackdropPolicy.safeWithoutCapture(botRunning = true, captureRunning = false))
        assertFalse(OverlayBackdropPolicy.safeWithoutCapture(botRunning = false, captureRunning = true))
        assertTrue(OverlayBackdropPolicy.safeWithoutCapture(botRunning = false, captureRunning = false))

        assertEquals(12, OverlayBackdropPolicy.panelBlurDp(12, available = true, safe = true))
        assertEquals(24, OverlayBackdropPolicy.panelBlurDp(99, available = true, safe = true))
        assertEquals(0, OverlayBackdropPolicy.panelBlurDp(12, available = true, safe = false))
        assertEquals(0, OverlayBackdropPolicy.panelBlurDp(12, available = false, safe = true))
    }

    @Test
    fun editorAndPanelBlurAreSeparatePolicies() {
        assertTrue(OverlayBackdropPolicy.editorBlurActive(available = true, safe = true))
        assertFalse(OverlayBackdropPolicy.editorBlurActive(available = true, safe = false))
        assertFalse(OverlayBackdropPolicy.editorBlurActive(available = false, safe = true))
    }

    @Test
    fun blurNoteExplainsUnavailableAndUnsafeStates() {
        assertNotNull(OverlayBackdropPolicy.blurNote(30, true, false, false))
        assertTrue(
            OverlayBackdropPolicy.blurNote(31, false, false, false)!!.contains("tidak aktif"),
        )
        val unsafe = OverlayBackdropPolicy.blurNote(31, true, botRunning = true, captureRunning = false)
        assertNotNull(unsafe)
        assertTrue(unsafe!!.contains("kaca buram"))
        assertNull(OverlayBackdropPolicy.blurNote(33, true, false, false))
    }

    @Test
    fun fauxGlassNoiseIsDeterministicBoundedAndVaried() {
        val first = FauxGlass.noiseAlpha(3, 7)
        assertEquals(first, FauxGlass.noiseAlpha(3, 7), 0f)
        var nonZero = 0
        var zero = 0
        val values = HashSet<Float>()
        for (y in 0 until 32) {
            for (x in 0 until 32) {
                val a = FauxGlass.noiseAlpha(x, y)
                assertTrue("noise=$a", a >= 0f)
                assertTrue("noise=$a", a <= OverlayTokens.GLASS_NOISE_MAX_ALPHA)
                if (a == 0f) zero++ else nonZero++
                values += a
            }
        }
        assertTrue(nonZero > zero)
        assertTrue(zero > 0)
        assertTrue(values.size > 20)
    }

    @Test
    fun fauxGlassTokensStaySubtle() {
        assertTrue(OverlayTokens.GLASS_NOISE_MAX_ALPHA in 0.01f..0.06f)
        assertTrue(OverlayTokens.GLASS_BORDER_HIGHLIGHT_ALPHA in 0.25f..0.65f)
        assertTrue(OverlayTokens.GLASS_GRADIENT_TOP_TINT in 0.05f..0.25f)
        assertTrue(OverlayTokens.GLASS_GRADIENT_BOTTOM_ALPHA in 0.75f..1f)
        assertTrue(OverlayTokens.GLASS_NOISE_GRID_MAX in 64..160)
    }
}
