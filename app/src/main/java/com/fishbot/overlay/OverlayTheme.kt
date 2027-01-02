package com.fishbot.overlay

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.fishbot.R
import com.fishbot.design.FishTokens
import com.fishbot.design.PanelColor

enum class OverlayThemeName(val label: String) {
    LAUNCHER("Launcher"),
    KREM("Krem"),
    GELAP("Gelap"),
    LAUT("Laut"),
}

data class OverlayPalette(
    val surface: Color,
    val surface2: Color,
    val outline: Color,
    val onSurface: Color,
    val onSurface2: Color,
    val track: Color,
    val accent: Color = FishTokens.Accent,
    val accentDeep: Color = FishTokens.AccentDeep,
    val onAccent: Color = FishTokens.OnAccent,
)

object OverlayTheme {
    /** Palette legacy untuk renderer pil dan kompatibilitas preferensi lama. */
    val Launcher = OverlayPalette(
        surface = Color(0xFF18181C),
        surface2 = Color(0xFF2B2B31),
        outline = Color(0xFF2B2B31),
        onSurface = Color(0xFFF2F2F5),
        onSurface2 = Color(0xFF9A9AA6),
        track = Color(0xFF3B3B44),
        accent = Color(0xFFECECF1),
        accentDeep = Color(0xFFCFCFD8),
        onAccent = Color(0xFF111111),
    )

    val Krem = OverlayPalette(
        surface = Color(0xFFF3EDE2),
        surface2 = Color(0xFFFFFCF6),
        outline = Color(0xFFE2D9C8),
        onSurface = Color(0xFF352A24),
        onSurface2 = Color(0xFF6E5E55),
        track = Color(0xFFCBBBA7),
    )
    val Rose = OverlayPalette(
        surface = Color(0xFFF6E8EB),
        surface2 = Color(0xFFFFFFFF),
        outline = Color(0xFFE8D1D7),
        onSurface = Color(0xFF35272B),
        onSurface2 = Color(0xFF765E66),
        track = Color(0xFFD7B9C2),
    )
    val Persik = OverlayPalette(
        surface = Color(0xFFF8EBE3),
        surface2 = Color(0xFFFFFFFF),
        outline = Color(0xFFEBD6C8),
        onSurface = Color(0xFF382925),
        onSurface2 = Color(0xFF765E56),
        track = Color(0xFFD5B9AA),
    )
    val Gelap = OverlayPalette(
        surface = Color(0xFF2A2F36),
        surface2 = Color(0xFF39404A),
        outline = Color(0xFF454D58),
        onSurface = Color(0xFFF2EDE4),
        onSurface2 = Color(0xFFB7B0A5),
        track = Color(0xFF5E6772),
    )
    val Laut = OverlayPalette(
        surface = Color(0xFFE3F1F7),
        surface2 = Color(0xFFC7E1EE),
        outline = Color(0xFFD5EAF3),
        onSurface = Color(0xFF1D3B4D),
        onSurface2 = Color(0xFF4D7084),
        track = Color(0xFF9CB9C9),
    )

    val DangerLight = Color(0xFFEE6A55)
    val DangerDark = Color(0xFFB8392B)
    val BagBorder = Color.White.copy(alpha = OverlayTokens.BAG_CHIP_WHITE_ALPHA)
    val Error = Color(0xFFF5A623)
    val OnAction = Color.White

    val DangerBrush = Brush.verticalGradient(listOf(DangerLight, DangerDark))

    /** Gradien air di belakang editor pil; viewport tengah dibiarkan transparan. */
    val EditorWaterTop = Color(0xFF2F94C0)
    val EditorWaterBottom = Color(0xFF1F6F96)
    val EditorWaterBrush = Brush.verticalGradient(listOf(EditorWaterTop, EditorWaterBottom))
    val ShadowE2 = Color(0xFF000000).copy(alpha = OverlayTokens.SHADOW_E2_ALPHA)

    fun palette(name: OverlayThemeName): OverlayPalette = when (name) {
        OverlayThemeName.LAUNCHER -> Launcher
        OverlayThemeName.KREM -> Krem
        OverlayThemeName.GELAP -> Gelap
        OverlayThemeName.LAUT -> Laut
    }

    /**
     * Tingkat ketiga untuk kontrol di dalam elemen surface2: tinta ink 10%
     * di atas surface2 (18% saat ditekan), sehingga lingkaran/track/chip tetap
     * terlihat tanpa harus memakai surface2 lagi.
     */
    fun controlSurface(palette: OverlayPalette, pressed: Boolean = false): Color =
        lerp(
            palette.surface2,
            palette.onSurface,
            if (pressed) {
                OverlayTokens.CONTROL_SURFACE_PRESSED_INK_ALPHA
            } else {
                OverlayTokens.CONTROL_SURFACE_INK_ALPHA
            },
        )

    /** Palet panel: warna pilihan pengguna, teks selalu terang. */
    fun panelPalette(color: PanelColor): OverlayPalette = OverlayPalette(
        surface = color.surface,
        surface2 = color.row,
        outline = color.line,
        onSurface = when (color) {
            PanelColor.TERANG -> Color(0xFF202228)
            PanelColor.PERAK -> Color(0xFF26282D)
            PanelColor.KREM -> Color(0xFF352A24)
            PanelColor.ROSE -> Color(0xFF35272B)
            PanelColor.PERSIK -> Color(0xFF382925)
        },
        onSurface2 = when (color) {
            PanelColor.TERANG -> Color(0xFF646871)
            PanelColor.PERAK -> Color(0xFF686D76)
            PanelColor.KREM -> Color(0xFF6E5E55)
            PanelColor.ROSE -> Color(0xFF765E66)
            PanelColor.PERSIK -> Color(0xFF765E56)
        },
        track = when (color) {
            PanelColor.TERANG -> Color(0xFFC5C9D0)
            PanelColor.PERAK -> Color(0xFFB9BEC8)
            PanelColor.KREM -> Color(0xFFCBBBA7)
            PanelColor.ROSE -> Color(0xFFD7B9C2)
            PanelColor.PERSIK -> Color(0xFFD5B9AA)
        },
    )
}

val LocalOverlayPalette = staticCompositionLocalOf { OverlayTheme.Launcher }
val LocalOverlayMotion = staticCompositionLocalOf { true }

private val Nunito = FontFamily(
    Font(R.font.nunito_bold, FontWeight.Bold),
    Font(R.font.nunito_extrabold, FontWeight.ExtraBold),
)

private val OverlayTypography = Typography(
    titleLarge = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp),
    titleMedium = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp),
    bodyMedium = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 14.sp),
    bodySmall = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 12.sp),
    labelLarge = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp),
    labelMedium = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 11.sp),
)

@Composable
fun OverlayThemeProvider(
    theme: OverlayThemeName,
    motion: Boolean,
    content: @Composable () -> Unit,
) {
    val palette = OverlayTheme.palette(theme)
    CompositionLocalProvider(
        LocalOverlayPalette provides palette,
        LocalOverlayMotion provides motion,
    ) {
        MaterialTheme(
            colorScheme = lightColorScheme(
                primary = palette.accent,
                onPrimary = palette.onAccent,
                secondary = palette.accentDeep,
                onSecondary = palette.onAccent,
                background = palette.surface,
                onBackground = palette.onSurface,
                surface = palette.surface,
                onSurface = palette.onSurface,
                surfaceVariant = palette.surface2,
                onSurfaceVariant = palette.onSurface2,
                outline = palette.outline,
                error = OverlayTheme.DangerLight,
                onError = OverlayTheme.OnAction,
            ),
            typography = OverlayTypography,
            content = content,
        )
    }
}
