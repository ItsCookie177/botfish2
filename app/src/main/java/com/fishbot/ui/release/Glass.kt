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

/** Latar ambient bergradasi supaya efek kaca punya warna untuk dibiaskan. */
@Composable
fun AmbientBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val span = maxOf(w, h)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    FishTokens.GlassAmbientTop,
                    FishTokens.GlassAmbientMid,
                    FishTokens.Bg,
                ),
            ),
        )
        // Pita diagonal tipis: memberi tepi warna yang jelas supaya blur/lens
        // kaca terlihat (gradien polos terlalu halus untuk dibedakan).
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color(0x14FFFFFF),
                    Color.Transparent,
                    Color(0x10FFFFFF),
                    Color.Transparent,
                ),
                start = Offset(0f, h * 0.15f),
                end = Offset(w, h * 0.85f),
            ),
        )
        fun orb(color: Color, cx: Float, cy: Float, fraction: Float) {
            val radius = span * fraction
            val center = Offset(w * cx, h * cy)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to color,
                        0.55f to color.copy(alpha = color.alpha * 0.7f),
                        1f to color.copy(alpha = 0f),
                    ),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }
        orb(FishTokens.GlassOrbBlue, 0.15f, 0.12f, 0.65f)
        orb(FishTokens.GlassOrbViolet, 0.90f, 0.30f, 0.55f)
        orb(FishTokens.GlassOrbTeal, 0.20f, 0.85f, 0.60f)
        orb(FishTokens.GlassOrbWarm, 0.85f, 0.95f, 0.45f)
        orb(FishTokens.GlassOrbBlue, 0.55f, 0.55f, 0.38f)
        // Aksen terang di area bawah supaya navbar punya warna untuk dibiaskan.
        orb(FishTokens.GlassOrbTeal, 0.12f, 0.94f, 0.34f)
        orb(FishTokens.GlassOrbViolet, 0.72f, 0.92f, 0.32f)
        orb(FishTokens.GlassOrbBlue, 0.42f, 0.98f, 0.28f)
    }
}
