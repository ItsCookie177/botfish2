package com.fishbot.overlay

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class PillStatus { OFF, ON, ERROR, FULL }

data class PillStyle(
    val tint: Color,
    val rim: Color,
    val glow: Color,
    val glowAlpha: Float,
)

/** Pure pill status maths/colors, unit-tested without Compose runtime. */
object PillStyles {
    val Off = PillStyle(Color(0xFF93A1AE), Color(0xFF7F8FA0), Color(0xFF7F8FA0), 0.40f)
    val On = PillStyle(Color(0xFF47A851), Color(0xFF47A851), Color(0xFF47A851), 0.42f)
    val Error = PillStyle(Color(0xFFF5A623), Color(0xFFF5A623), Color(0xFFF5A623), 0.50f)
    val Full = PillStyle(OverlayTheme.DangerLight, Color(0xFF8F2A20), Color(0xFFB8392B), 0.50f)

    /** Priority: bag full > error > running > off. */
    fun of(bagFull: Boolean, hasError: Boolean, running: Boolean): PillStatus = when {
        bagFull -> PillStatus.FULL
        hasError -> PillStatus.ERROR
        running -> PillStatus.ON
        else -> PillStatus.OFF
    }

    fun style(status: PillStatus): PillStyle = when (status) {
        PillStatus.OFF -> Off
        PillStatus.ON -> On
        PillStatus.ERROR -> Error
        PillStatus.FULL -> Full
    }

    /** Linear mix where [t] is the weight of [b]. */
    fun mix(a: Color, b: Color, t: Float): Color = Color(
        red = a.red + (b.red - a.red) * t,
        green = a.green + (b.green - a.green) * t,
        blue = a.blue + (b.blue - a.blue) * t,
        alpha = a.alpha + (b.alpha - a.alpha) * t,
    )

    /** Normal: surface 94% + white -> surface 68% + tint. Full keeps the danger gradient. */
    fun background(palette: OverlayPalette, status: PillStatus): Brush {
        if (status == PillStatus.FULL) return OverlayTheme.DangerBrush
        val tint = style(status).tint
        return Brush.verticalGradient(
            listOf(
                mix(palette.surface, Color.White, 0.06f),
                mix(palette.surface, tint, 0.32f),
            ),
        )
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
