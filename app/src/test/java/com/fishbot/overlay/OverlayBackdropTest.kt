package com.fishbot.overlay

import androidx.compose.ui.graphics.Color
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
    fun fauxGlassGradientColorsStayBounded() {
        val base = Color(0xFF18181C)
        val top = FauxGlass.topColor(base, 0.85f)
        val bottom = FauxGlass.bottomColor(base, 0.85f)
        assertEquals(0.85f, top.alpha, 0.001f)
        assertEquals(0.85f * OverlayTokens.GLASS_GRADIENT_BOTTOM_ALPHA, bottom.alpha, 0.001f)
        assertTrue(top.red >= base.red)
        assertTrue(bottom.red <= base.red)
        assertEquals(1f, FauxGlass.topColor(base, 2f).alpha, 0.001f)
    }

    @Test
    fun fauxGlassTokensStaySubtle() {
        assertTrue(OverlayTokens.GLASS_SHEEN_ALPHA in 0.04f..0.12f)
        assertTrue(OverlayTokens.GLASS_BORDER_HIGHLIGHT_ALPHA in 0.25f..0.65f)
        assertTrue(OverlayTokens.GLASS_GRADIENT_TOP_TINT in 0.05f..0.25f)
        assertTrue(OverlayTokens.GLASS_GRADIENT_BOTTOM_ALPHA in 0.75f..1f)
    }
}
