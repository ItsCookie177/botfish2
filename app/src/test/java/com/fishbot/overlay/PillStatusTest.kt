package com.fishbot.overlay

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class PillStatusTest {

    @Test
    fun statusPriorityIsFullThenErrorThenRunningThenOff() {
        assertEquals(PillStatus.FULL, PillStyles.of(bagFull = true, hasError = true, running = true))
        assertEquals(PillStatus.ERROR, PillStyles.of(bagFull = false, hasError = true, running = true))
        assertEquals(PillStatus.ON, PillStyles.of(bagFull = false, hasError = false, running = true))
        assertEquals(PillStatus.OFF, PillStyles.of(bagFull = false, hasError = false, running = false))
    }

    @Test
    fun statusColorsMatchSpec() {
        assertEquals(Color(0xFF93A1AE), PillStyles.Off.tint)
        assertEquals(Color(0xFF7F8FA0), PillStyles.Off.rim)
        assertEquals(0.40f, PillStyles.Off.glowAlpha, 0.001f)

        assertEquals(Color(0xFF47A851), PillStyles.On.tint)
        assertEquals(0.42f, PillStyles.On.glowAlpha, 0.001f)

        assertEquals(Color(0xFFF5A623), PillStyles.Error.tint)
        assertEquals(0.50f, PillStyles.Error.glowAlpha, 0.001f)

        assertEquals(Color(0xFFF8D2CB), OverlayTheme.BagBorder)
        assertEquals(Color(0xFF8F2A20), PillStyles.Full.rim)
        assertEquals(Color(0xFFB8392B), PillStyles.Full.glow)
        assertEquals(0.50f, PillStyles.Full.glowAlpha, 0.001f)
    }

    @Test
    fun errorGradientKeepsPrimaryTextReadableOnEveryTheme() {
        // mix(a, b, t) = a*(1-t) + b*t; top = surface 94% + white, bottom = surface 68% + tint.
        val themes = listOf(OverlayTheme.Krem, OverlayTheme.Gelap, OverlayTheme.Laut)
        themes.forEach { palette ->
            val top = PillStyles.mix(palette.surface, Color.White, 0.06f)
            val bottom = PillStyles.mix(palette.surface, PillStyles.Error.tint, 0.32f)
            assertTrue(
                "teks utama di atas gradient error harus >= 4.5:1",
                contrast(palette.onSurface, top) >= 4.5,
            )
            assertTrue(
                "teks utama di bawah gradient error harus >= 4.5:1",
                contrast(palette.onSurface, bottom) >= 4.5,
            )
        }
        // Nilai acuan yang sudah diverifikasi saat desain.
        val kremTop = PillStyles.mix(OverlayTheme.Krem.surface, Color.White, 0.06f)
        val kremBottom = PillStyles.mix(
            OverlayTheme.Krem.surface,
            PillStyles.Error.tint,
            0.32f,
        )
        assertEquals(10.6, contrast(OverlayTheme.Krem.onSurface, kremTop), 0.1)
        assertEquals(8.6, contrast(OverlayTheme.Krem.onSurface, kremBottom), 0.1)
    }

    @Test
    fun shortErrorFitsThePillLine() {
        assertEquals("Capture terputus", PillStyles.shortError("Capture terputus"))
        assertEquals(null, PillStyles.shortError(null))
        assertEquals(null, PillStyles.shortError("   "))
        val long = "Gagal membuka perangkat sentuh sama sekali"
        assertTrue(PillStyles.shortError(long)!!.length <= OverlayTokens.PILL_SHORT_ERROR_MAX)
    }

    @Test
    fun spacingAndAnimationTokensMatchRevision() {
        assertEquals(8, OverlayTokens.PILL_SECTION_GAP_DP)
        assertEquals(4, OverlayTokens.PILL_STAT_GAP_DP)
        assertEquals(8, OverlayTokens.PILL_CHIP_PADDING_DP)
        assertEquals(5, OverlayTokens.PILL_BORDER_DP + OverlayTokens.PILL_PADDING_DP)

        assertEquals(120, OverlayTokens.DURATION_FAST_MS)
        assertEquals(240, OverlayTokens.DURATION_BASE_MS)
        assertEquals(4, OverlayTokens.PILL_TEXT_BLUR_DP)
        assertEquals(6, OverlayTokens.PILL_TEXT_RISE_DP)
        assertEquals(4, OverlayTokens.PILL_RIM_OFFSET_DP)
        assertEquals(9, OverlayTokens.PILL_GLOW_DP)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun luminance(c: Color): Double {
        fun channel(v: Float): Double {
            val x = v.toDouble()
            return if (x <= 0.03928) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    }
}
