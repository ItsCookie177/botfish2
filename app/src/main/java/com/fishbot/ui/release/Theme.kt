package com.fishbot.ui.release

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fishbot.R

/**
 * Design tokens from docs/ref/FishBot – Prototype Release.html.
 * Composables must read colors from here (or MaterialTheme), never literals.
 */
object FishColors {
    val Cream = Color(0xFFFFF4DF)
    val Ring = Color(0xFFFBF1DC)
    val Ink = Color(0xFF4A3524)
    val Sand = Color(0xFFF3E2BD)
    val NavMoving = Color(0xFFEBD5A6)
    val Chip = Color(0xFFFFE9A8)
    val GreenLight = Color(0xFF47A851)
    val GreenDark = Color(0xFF236F2D)
    val RedLight = Color(0xFFEE6A55)
    val RedDark = Color(0xFFB8392B)
    val BlueLight = Color(0xFF3A92F0)
    val BlueDark = Color(0xFF0E4FB5)
    val GrayLight = Color(0xFF93A1AE)
    val GrayDark = Color(0xFF5B6B7A)
    val SkyTop = Color(0xFF2F94C0)
    val SkyBottom = Color(0xFF2379A3)
    val FullscreenBg = Color(0xFF0B2A3A)
    val ReadyBg = Color(0xFF1E3F2B)
    val ReadyAccent = Color(0xFF4ADE80)
    val NotReadyBg = Color(0xFF350A07)
    val NotReadyAccent = Color(0xFFF5A623)
    val ChipGreen = Color(0xFFCFE9CF)
    val ChipRed = Color(0xFFF8D2CB)
    val Scrim = Color(0x8C0A283C)
    val Shadow = Color(0x476E5A32)
    val White = Color(0xFFFFFFFF)
    val OptionSelected = Color(0xFFE4F2DC)
    val SkeletonHighlight = Color(0xFFFBECCB)
    val TextShadowStrong = Color(0x59000000)
    val TextShadowSoft = Color(0x4D000000)

    val GreenBrush = Brush.verticalGradient(listOf(GreenLight, GreenDark))
    val RedBrush = Brush.verticalGradient(listOf(RedLight, RedDark))
    val BlueBrush = Brush.verticalGradient(listOf(BlueLight, BlueDark))
    val SkyBrush = Brush.verticalGradient(listOf(SkyTop, SkyBottom))

    /** Status colors for history rows: g = ok, r = bad, "" = neutral. */
    fun historyChip(kind: String): Color = when (kind) {
        "g" -> ChipGreen
        "r" -> ChipRed
        else -> Chip
    }
}

object FishShapes {
    val Card = RoundedCornerShape(22.dp)
    val Button = RoundedCornerShape(18.dp)
    val BigButton = RoundedCornerShape(26.dp)
    val Tile = RoundedCornerShape(18.dp)
    val Inner = RoundedCornerShape(14.dp)
    val Pill = RoundedCornerShape(percent = 50)
}

object FishDims {
    val Edge = 16.dp
    val CardBorder = 4.dp
    val ButtonBorder = 3.dp
    val TouchTarget = 48.dp
}

private val Nunito = FontFamily(
    Font(R.font.nunito_bold, FontWeight.Bold),
    Font(R.font.nunito_extrabold, FontWeight.ExtraBold),
)

private val FishTypography = Typography(
    headlineLarge = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp),
    headlineMedium = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp),
    headlineSmall = TextStyle(
        fontFamily = Nunito,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp,
        color = FishColors.White,
    ),
    titleMedium = TextStyle(
        fontFamily = Nunito,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 18.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = Nunito,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 16.sp,
    ),
    titleLarge = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp),
    bodyLarge = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 16.sp),
    bodyMedium = TextStyle(
        fontFamily = Nunito,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = Nunito,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
    ),
    labelMedium = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 12.sp),
    labelLarge = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 14.sp),
    labelSmall = TextStyle(
        fontFamily = Nunito,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 11.sp,
    ),
)

private val FishColorScheme = lightColorScheme(
    primary = FishColors.GreenLight,
    onPrimary = FishColors.White,
    secondary = FishColors.BlueLight,
    onSecondary = FishColors.White,
    background = FishColors.SkyTop,
    onBackground = FishColors.White,
    surface = FishColors.Cream,
    onSurface = FishColors.Ink,
    surfaceVariant = FishColors.Sand,
    onSurfaceVariant = FishColors.Ink,
    error = FishColors.RedLight,
    onError = FishColors.White,
    outline = FishColors.Ring,
)

@Composable
fun FishTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FishColorScheme,
        typography = FishTypography,
        shapes = Shapes(
            extraSmall = FishShapes.Inner,
            small = FishShapes.Button,
            medium = FishShapes.Card,
            large = FishShapes.BigButton,
        ),
        content = content,
    )
}
