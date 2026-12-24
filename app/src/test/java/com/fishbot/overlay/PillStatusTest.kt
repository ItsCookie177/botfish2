package com.fishbot.overlay

import androidx.compose.ui.graphics.Color
import com.fishbot.control.CastTuning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class PillStatusTest {

    @Test
    fun stageTextKeepsSiapAndMenunggu() {
        assertEquals("Siap", PillFormatting.stageText(true, "Siap"))
        assertEquals("Menunggu", PillFormatting.stageText(true, "Menunggu"))
        assertEquals("Ikan besar", PillFormatting.stageText(true, "Ikan besar"))
        assertEquals("Menunggu", PillFormatting.stageText(true, "   "))
        assertEquals("Idle", PillFormatting.stageText(false, "Siap"))
    }

    @Test
    fun delaySliderBoundsMatchCastRuntime() {
        assertEquals(CastTuning.HOLD_MIN_MS, OverlayTokens.DELAY_MIN_MS)
        assertEquals(CastTuning.HOLD_MAX_MS, OverlayTokens.DELAY_MAX_MS)
        assertEquals(0, (OverlayTokens.DELAY_MAX_MS - OverlayTokens.DELAY_MIN_MS) % OverlayTokens.DELAY_STEP_MS)
        assertTrue(OverlayTokens.DEFAULT_DELAY_MS in OverlayTokens.DELAY_MIN_MS..OverlayTokens.DELAY_MAX_MS)
    }

    @Test
    fun statusPriorityIsFullThenErrorThenRunningThenOff() {
        assertEquals(PillStatus.FULL, PillStyles.of(bagFull = true, hasError = true, running = true))
        assertEquals(PillStatus.ERROR, PillStyles.of(bagFull = false, hasError = true, running = true))
        assertEquals(PillStatus.ON, PillStyles.of(bagFull = false, hasError = false, running = true))
        assertEquals(PillStatus.OFF, PillStyles.of(bagFull = false, hasError = false, running = false))
    }

    @Test
    fun statusColorsMatchLauncherSpec() {
        val off = PillStyles.style(PillStatus.OFF, OverlayTheme.Launcher)
        assertEquals(Color(0xFF2B2B31), off.border)
        assertEquals(0f, off.ringAlpha, 0.001f)

        val on = PillStyles.style(PillStatus.ON, OverlayTheme.Launcher)
        assertEquals(Color(0xFFECECF1), on.border)
        assertEquals(Color(0xFFECECF1), on.ring)
        assertEquals(0.22f, on.ringAlpha, 0.001f)

        val error = PillStyles.style(PillStatus.ERROR, OverlayTheme.Launcher)
        assertEquals(Color(0xFFF5A623), error.border)
        assertEquals(0.22f, error.ringAlpha, 0.001f)

        val full = PillStyles.style(PillStatus.FULL, OverlayTheme.Launcher)
        assertEquals(1f, full.border.red, 0.001f)
        assertEquals(0.25f, full.border.alpha, 0.001f)
        assertEquals(Color(0xFFEE6A55), full.ring)
        assertEquals(Color(0xFFEE6A55), OverlayTheme.DangerLight)
        assertEquals(Color(0xFFB8392B), OverlayTheme.DangerDark)
    }

    @Test
    fun launcherIsDefaultAndUsesNeutralTokens() {
        assertEquals(OverlayThemeName.LAUNCHER, OverlayThemeName.entries.first())
        assertEquals(OverlayThemeName.LAUNCHER, OverlaySettings().theme)
        val palette = OverlayTheme.Launcher
        assertEquals(Color(0xFF18181C), palette.surface)
        assertEquals(Color(0xFF2B2B31), palette.surface2)
        assertEquals(Color(0xFF2B2B31), palette.outline)
        assertEquals(Color(0xFFF2F2F5), palette.onSurface)
        assertEquals(Color(0xFF9A9AA6), palette.onSurface2)
        assertEquals(Color(0xFF3B3B44), palette.track)
        assertEquals(Color(0xFFECECF1), palette.accent)
        assertEquals(Color(0xFFCFCFD8), palette.accentDeep)
        assertEquals(Color(0xFF111111), palette.onAccent)
        listOf(
            OverlayThemeName.KREM to OverlayTheme.Krem,
            OverlayThemeName.GELAP to OverlayTheme.Gelap,
            OverlayThemeName.LAUT to OverlayTheme.Laut,
        ).forEach { (name, theme) ->
            assertEquals(theme, OverlayTheme.palette(name))
        }
    }

    @Test
    fun launcherTextStaysReadableOnSurface() {
        val palette = OverlayTheme.Launcher
        assertTrue(contrast(palette.onSurface, palette.surface) >= 4.5)
        assertTrue(contrast(palette.onAccent, palette.accent) >= 4.5)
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
    fun spacingAndAnimationTokensMatchLauncherRevision() {
        assertEquals(1, OverlayTokens.PILL_BORDER_DP)
        assertEquals(4, OverlayTokens.PILL_PADDING_DP)
        assertEquals(5, OverlayTokens.PILL_BORDER_DP + OverlayTokens.PILL_PADDING_DP)
        assertEquals(30, OverlayTokens.PILL_SHADOW_DP)
        assertEquals(10, OverlayTokens.PILL_SHADOW_OFFSET_DP)
        assertEquals(0.50f, OverlayTokens.PILL_SHADOW_ALPHA, 0.001f)
        assertEquals(3, OverlayTokens.PILL_RING_DP)
        assertEquals(0.22f, OverlayTokens.PILL_RING_ALPHA, 0.001f)
        assertEquals(6, OverlayTokens.PILL_PULSE_RING_DP)
        assertEquals(0.35f, OverlayTokens.PILL_PULSE_RING_ALPHA, 0.001f)

        assertEquals(44, OverlayTokens.PILL_SMALL_HEIGHT_DP)
        assertEquals(34, OverlayTokens.PILL_SMALL_BUTTON_DP)
        assertEquals(52, OverlayTokens.PILL_MEDIUM_HEIGHT_DP)
        assertEquals(42, OverlayTokens.PILL_MEDIUM_BUTTON_DP)
        assertEquals(58, OverlayTokens.PILL_LARGE_HEIGHT_DP)
        assertEquals(48, OverlayTokens.PILL_LARGE_BUTTON_DP)
        assertEquals(48, OverlayTokens.PILL_TOUCH_DP)

        assertEquals(120, OverlayTokens.DURATION_FAST_MS)
        assertEquals(240, OverlayTokens.DURATION_BASE_MS)
        assertEquals(4, OverlayTokens.PILL_TEXT_BLUR_DP)
        assertEquals(6, OverlayTokens.PILL_TEXT_RISE_DP)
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
