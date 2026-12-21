package com.fishbot.ui.release

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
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
import com.fishbot.design.FishTokens

/**
 * Token tampilan aplikasi. Nilai warna/ukuran berasal dari [FishTokens]
 * supaya aplikasi dan panel overlay tidak punya angka ganda.
 */
object FishColors {
    val Bg = FishTokens.Bg
    val Surface = FishTokens.Surface
    val Row = FishTokens.Row
    val Line = FishTokens.Line
    val Text = FishTokens.Text
    val TextDim = FishTokens.TextDim
    val Accent = FishTokens.Accent
    val AccentDeep = FishTokens.AccentDeep
    val OnAccent = FishTokens.OnAccent
    val Secondary = FishTokens.Secondary
    val Off = FishTokens.Off
    val KnobOn = FishTokens.KnobOn
    val Track = FishTokens.Track
    val Danger = FishTokens.Danger
    val DangerDeep = FishTokens.DangerDeep
    val DangerText = FishTokens.DangerText
    val DangerBg = FishTokens.DangerBg
    val Warn = FishTokens.Warn
    val WarnBorder = FishTokens.WarnBorder
    val WarnBg = FishTokens.WarnBg
    val ChipBg = FishTokens.ChipBg
    val ToastBorder = FishTokens.ToastBorder
    val Scrim = FishTokens.Scrim
    val PreviewTop = FishTokens.PreviewTop
    val PreviewBottom = FishTokens.PreviewBottom
    val White = Color.White

    val AccentBrush = Brush.verticalGradient(listOf(Accent, AccentDeep))
    val DangerBrush = Brush.verticalGradient(listOf(Danger, DangerDeep))
    val SecondaryBrush = Brush.verticalGradient(listOf(Secondary, Secondary))
}

object FishShapes {
    val Card = RoundedCornerShape(FishTokens.APP_RADIUS_CARD.dp)
    val Dialog = RoundedCornerShape(FishTokens.APP_RADIUS_DIALOG.dp)
    val Button = RoundedCornerShape(FishTokens.APP_RADIUS_CARD.dp)
    val BigButton = RoundedCornerShape(FishTokens.APP_RADIUS_CARD.dp)
    val Tile = RoundedCornerShape(FishTokens.APP_RADIUS_CARD.dp)
    val Inner = RoundedCornerShape(FishTokens.APP_RADIUS_CARD.dp)
    val Pill = RoundedCornerShape(percent = 50)
}

object FishDims {
    val Edge = 16.dp
    val Border = FishTokens.BORDER_DP.dp
    val TouchTarget = FishTokens.TOUCH_DP.dp
}

val Nunito = FontFamily(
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
        color = FishColors.Text,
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

private val FishColorScheme = darkColorScheme(
    primary = FishColors.Accent,
    onPrimary = FishColors.OnAccent,
    secondary = FishColors.Secondary,
    onSecondary = FishColors.Text,
    background = FishColors.Bg,
    onBackground = FishColors.Text,
    surface = FishColors.Surface,
    onSurface = FishColors.Text,
    surfaceVariant = FishColors.Row,
    onSurfaceVariant = FishColors.TextDim,
    error = FishColors.Danger,
    onError = FishColors.White,
    outline = FishColors.Line,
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
