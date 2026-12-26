package com.fishbot.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Kebijakan blur yang murni (tanpa API Android) agar bisa diuji unit.
 *
 * Blur asli hanya boleh dipakai saat platform mendukungnya DAN tidak ada
 * capture/bot yang sedang merekam layar: hasil blur ikut terekam MediaProjection
 * sehingga bisa mengaburkan frame yang dibaca vision. Saat tidak aman, panel
 * memakai faux glass (semi-opak + gradien + grain + border highlight).
 */
object OverlayBackdropPolicy {
    fun blurAvailable(api: Int, crossWindowBlurEnabled: Boolean): Boolean =
        api >= OverlayTokens.BLUR_API && crossWindowBlurEnabled

    fun safeWithoutCapture(botRunning: Boolean, captureRunning: Boolean): Boolean =
        !botRunning && !captureRunning

    fun panelBlurDp(blurDp: Int, available: Boolean, safe: Boolean): Int =
        if (available && safe) {
            blurDp.coerceIn(OverlayTokens.BLUR_MIN_DP, OverlayTokens.BLUR_MAX_DP)
        } else {
            0
        }

    fun editorBlurActive(available: Boolean, safe: Boolean): Boolean = available && safe

    fun blurNote(
        api: Int,
        crossWindowBlurEnabled: Boolean,
        botRunning: Boolean,
        captureRunning: Boolean,
    ): String? = when {
        api < OverlayTokens.BLUR_API ->
            "Blur memerlukan Android 12 atau lebih baru"
        !crossWindowBlurEnabled ->
            "Blur tidak aktif di perangkat ini"
        !safeWithoutCapture(botRunning, captureRunning) ->
            "Blur panel memakai kaca buram saat capture atau bot aktif"
        else -> null
    }
}

/** Grain deterministik per sel untuk faux glass; tanpa Math.random/allocasi per frame. */
object FauxGlass {
    fun noiseAlpha(cellX: Int, cellY: Int): Float {
        var h = (cellX * 73856093) xor (cellY * 19349663)
        h = h xor (h ushr 13)
        h *= 1274126177
        val n = ((h xor (h ushr 16)) ushr 8) and 0xFF
        if (n < 96) return 0f
        return ((n - 96) / 159f) * OverlayTokens.GLASS_NOISE_MAX_ALPHA
    }

    fun topColor(base: Color, surfaceAlpha: Float): Color =
        lerp(base, Color.White, OverlayTokens.GLASS_GRADIENT_TOP_TINT)
            .copy(alpha = surfaceAlpha.coerceIn(0f, 1f))

    fun bottomColor(base: Color, surfaceAlpha: Float): Color =
        lerp(base, Color.Black, OverlayTokens.GLASS_GRADIENT_BOTTOM_TINT)
            .copy(
                alpha = (surfaceAlpha.coerceIn(0f, 1f) *
                    OverlayTokens.GLASS_GRADIENT_BOTTOM_ALPHA).coerceIn(0f, 1f),
            )

    fun borderBrush(borderColor: Color): Brush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = OverlayTokens.GLASS_BORDER_HIGHLIGHT_ALPHA),
            borderColor,
            borderColor.copy(alpha = borderColor.alpha * 0.7f),
        ),
    )
}

/**
 * Kaca prosedural: isi semi-opak bergradien tipis, grain halus deterministik,
 * kilau atas tipis, dan border highlight. Tidak memakai FLAG_BLUR_BEHIND
 * maupun API tersembunyi; aman di semua perangkat.
 */
internal fun Modifier.fauxGlass(
    shape: Shape,
    base: Color,
    surfaceAlpha: Float,
    borderColor: Color,
    borderWidth: Dp,
): Modifier {
    val alpha = surfaceAlpha.coerceIn(0f, 1f)
    val top = FauxGlass.topColor(base, alpha)
    val bottom = FauxGlass.bottomColor(base, alpha)
    return this
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(listOf(top, bottom)),
            shape = shape,
        )
        .drawBehind {
            val baseCell = OverlayTokens.GLASS_NOISE_CELL_DP.dp.toPx().coerceAtLeast(1f)
            val step = maxOf(
                baseCell,
                size.width / OverlayTokens.GLASS_NOISE_GRID_MAX,
                size.height / OverlayTokens.GLASS_NOISE_GRID_MAX,
            )
            val cols = (size.width / step).toInt().coerceAtMost(OverlayTokens.GLASS_NOISE_GRID_MAX)
            val rows = (size.height / step).toInt().coerceAtMost(OverlayTokens.GLASS_NOISE_GRID_MAX)
            for (ry in 0 until rows) {
                for (rx in 0 until cols) {
                    val grain = FauxGlass.noiseAlpha(rx, ry)
                    if (grain <= 0f) continue
                    drawRect(
                        color = Color.White.copy(alpha = grain),
                        topLeft = Offset(rx * step, ry * step),
                        size = Size(step, step),
                    )
                }
            }
            val sheen = OverlayTokens.GLASS_HIGHLIGHT_DP.dp.toPx()
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = OverlayTokens.GLASS_HIGHLIGHT_ALPHA),
                        Color.Transparent,
                    ),
                    startY = 0f,
                    endY = sheen,
                ),
                size = Size(size.width, sheen),
            )
        }
        .then(
            if (borderWidth.value > 0f) {
                Modifier.border(borderWidth, FauxGlass.borderBrush(borderColor), shape)
            } else {
                Modifier
            },
        )
}
