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

/** Warna dan kilau faux glass; semuanya gradien halus (tanpa sel/grid). */
object FauxGlass {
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
 * Kaca prosedural: isi semi-opak bergradien vertikal, kilau diagonal halus,
 * sheen tipis di tepi atas, dan border highlight. Sengaja tanpa grain per-sel
 * supaya tidak muncul kotak-kotak saat blur kaca dinaikkan; tidak memakai
 * FLAG_BLUR_BEHIND maupun API tersembunyi sehingga aman di semua perangkat.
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
            // Kilau diagonal lembut pengganti grain: gradien kontinu, bukan grid.
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = OverlayTokens.GLASS_SHEEN_ALPHA),
                        Color.Transparent,
                        Color.White.copy(alpha = OverlayTokens.GLASS_SHEEN_ALPHA * 0.35f),
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                ),
                size = size,
            )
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
