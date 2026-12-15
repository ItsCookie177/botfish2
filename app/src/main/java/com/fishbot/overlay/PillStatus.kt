package com.fishbot.overlay

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor

enum class PillStatus { OFF, ON, ERROR, FULL }

data class PillStyle(
    val border: Color,
    val ring: Color,
    val ringAlpha: Float,
)

/** Warna status pil yang murni, tanpa Compose runtime. */
object PillStyles {
    val Off = PillStyle(OverlayTheme.Launcher.outline, Color.Transparent, 0f)
    val On = PillStyle(OverlayTheme.Launcher.accent, OverlayTheme.Launcher.accent, OverlayTokens.PILL_RING_ALPHA)
    val Error = PillStyle(OverlayTheme.Error, OverlayTheme.Error, OverlayTokens.PILL_RING_ALPHA)
    val Full = PillStyle(OverlayTheme.BagBorder, OverlayTheme.DangerLight, OverlayTokens.BAG_RING_ALPHA)

    /** Prioritas: tas penuh > error > jalan > mati. */
    fun of(bagFull: Boolean, hasError: Boolean, running: Boolean): PillStatus = when {
        bagFull -> PillStatus.FULL
        hasError -> PillStatus.ERROR
        running -> PillStatus.ON
        else -> PillStatus.OFF
    }

    fun style(status: PillStatus, palette: OverlayPalette): PillStyle = when (status) {
        PillStatus.OFF -> PillStyle(palette.outline, Color.Transparent, 0f)
        PillStatus.ON -> PillStyle(palette.accent, palette.accent, OverlayTokens.PILL_RING_ALPHA)
        PillStatus.ERROR -> Error
        PillStatus.FULL -> Full
    }

    fun style(status: PillStatus): PillStyle = style(status, OverlayTheme.Launcher)

    /** Kapsul datar: latar surface; tas penuh memakai gradien merah. */
    fun background(palette: OverlayPalette, status: PillStatus): Brush =
        if (status == PillStatus.FULL) {
            OverlayTheme.DangerBrush
        } else {
            SolidColor(palette.surface)
        }

    fun shortError(text: String?): String? {
        val trimmed = text?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return if (trimmed.length <= OverlayTokens.PILL_SHORT_ERROR_MAX) {
            trimmed
        } else {
            trimmed.take(OverlayTokens.PILL_SHORT_ERROR_MAX)
        }
    }
}
