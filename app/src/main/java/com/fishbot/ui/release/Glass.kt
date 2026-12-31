package com.fishbot.ui.release

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fishbot.design.FishTokens
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

/** Backdrop root + sakelar efektif glass untuk seluruh layar aplikasi. */
data class GlassHost(
    /** Latar ambient (aman dipakai permukaan kaca di dalam konten). */
    val backdrop: LayerBackdrop,
    val active: Boolean,
    /** Ambient + konten layar; dipakai navbar mengambang sesuai docs. */
    val navBackdrop: LayerBackdrop = backdrop,
)

val LocalGlass = staticCompositionLocalOf<GlassHost?> { null }

/**
 * Permukaan kaca: Backdrop asli (vibrancy + blur + lensa + highlight) saat
 * glass aktif di Android 12+; kalau tidak, jatuh ke tampilan solid lama.
 */
@Composable
fun Modifier.glassSurface(
    shape: Shape,
    tint: Color,
    fallback: Color,
    borderColor: Color,
    borderWidth: Dp = FishDims.Border,
    // Urutan efek mengikuti dokumentasi Backdrop: vibrancy -> blur -> lens.
    // blur 4 dp dan refractionHeight harus <= corner radius shape.
    blurDp: Float = 4f,
    lensRefractionDp: Float = 8f,
    lensAmountDp: Float = 16f,
    highlightAlpha: Float = 0.55f,
    sheenAlpha: Float = 0f,
    useNavBackdrop: Boolean = false,
    shadowRadiusDp: Float = 18f,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
): Modifier {
    val host = LocalGlass.current
    if (host != null && host.active) {
        val glass = this
            .drawBackdrop(
                backdrop = if (useNavBackdrop) host.navBackdrop else host.backdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    blur(blurDp.dp.toPx())
                    if (shape is CornerBasedShape) {
                        lens(lensRefractionDp.dp.toPx(), lensAmountDp.dp.toPx())
                    }
                },
                highlight = {
                    if (highlightAlpha > 0f) {
                        Highlight.Default.copy(alpha = highlightAlpha)
                    } else {
                        null
                    }
                },
                layerBlock = layerBlock,
                shadow = if (shadowRadiusDp > 0f) {
                    val radius = shadowRadiusDp.dp
                    val shadowLambda: () -> Shadow? = {
                        Shadow(
                            radius = radius,
                            color = Color.Black.copy(alpha = 0.28f),
                        )
                    }
                    shadowLambda
                } else {
                    null
                },
                onDrawSurface = {
                    drawRect(tint)
                    if (sheenAlpha > 0f) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = sheenAlpha),
                                    Color.Transparent,
                                    Color.White.copy(alpha = sheenAlpha * 0.35f),
                                ),
                            ),
                        )
                    }
                },
            )
        return if (borderWidth > 0.dp) {
            glass.border(borderWidth, FishTokens.GlassBorder, shape)
        } else {
            glass
        }
    }
    val solid = this.clip(shape).background(fallback, shape)
    return if (borderWidth > 0.dp) {
        solid.border(borderWidth, borderColor, shape)
    } else {
        solid
    }
}

/** Latar dasar polos (warna default aplikasi) untuk backdrop komponen kaca. */
@Composable
fun AmbientBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawRect(FishColors.Bg)
    }
}
