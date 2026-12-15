package com.fishbot.overlay

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.fishbot.R
import com.fishbot.design.FishTokens
import com.fishbot.design.PanelColor

enum class OverlayThemeName(val label: String) {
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
)

object OverlayTheme {
    val Krem = OverlayPalette(
        surface = Color(0xFFFFF4DF),
        surface2 = Color(0xFFF3E2BD),
        outline = Color(0xFFFBF1DC),
        onSurface = Color(0xFF4A3524),
        onSurface2 = Color(0xFF7B6A58),
        track = Color(0xFFC9BBA0),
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

    val PrimaryLight = Color(0xFF47A851)
    val PrimaryDark = Color(0xFF236F2D)
    val DangerLight = Color(0xFFEE6A55)
    val DangerDark = Color(0xFFB8392B)
    val BagBorder = Color(0xFFF8D2CB)
    val InfoLight = Color(0xFF3A92F0)
    val InfoDark = Color(0xFF0E4FB5)
    val Neutral = Color(0xFF93A1AE)
    val Highlight = Color(0xFFFFE9A8)
    val OnHighlight = Color(0xFF4A3524)
    val OnAction = Color.White
    val Scrim = Color(0xFF051926)

    val PrimaryBrush = Brush.verticalGradient(listOf(PrimaryLight, PrimaryDark))
    val DangerBrush = Brush.verticalGradient(listOf(DangerLight, DangerDark))
    val InfoBrush = Brush.verticalGradient(listOf(InfoLight, InfoDark))

    fun palette(name: OverlayThemeName): OverlayPalette = when (name) {
        OverlayThemeName.KREM -> Krem
        OverlayThemeName.GELAP -> Gelap
        OverlayThemeName.LAUT -> Laut
    }

    /** Palet panel: warna pilihan pengguna, teks selalu terang. */
    fun panelPalette(color: PanelColor): OverlayPalette = OverlayPalette(
        surface = color.surface,
        surface2 = color.row,
        outline = color.line,
        onSurface = FishTokens.Text,
        onSurface2 = FishTokens.TextDim,
        track = FishTokens.Track,
    )
}

val LocalOverlayPalette = staticCompositionLocalOf { OverlayTheme.Krem }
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
                primary = OverlayTheme.PrimaryLight,
                onPrimary = OverlayTheme.OnAction,
                secondary = OverlayTheme.InfoLight,
                onSecondary = OverlayTheme.OnAction,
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
