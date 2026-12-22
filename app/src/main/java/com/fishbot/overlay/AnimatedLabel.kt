package com.fishbot.overlay

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val EaseOutQuint = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/** Fade + blur + rise when the label changes. Timer stays outside this. */
@Composable
internal fun AnimatedLabel(
    text: String,
    color: Color,
    fontSizeSp: Float,
    fontWeight: FontWeight,
    motion: Boolean,
    maxLines: Int = 1,
    textAlign: TextAlign = TextAlign.Start,
    modifier: Modifier = Modifier,
) {
    if (!motion) {
        Text(
            text = text,
            color = color,
            fontSize = fontSizeSp.sp,
            fontWeight = fontWeight,
            maxLines = maxLines,
            textAlign = textAlign,
            modifier = modifier,
        )
        return
    }
    val risePx = with(LocalDensity.current) {
        OverlayTokens.PILL_TEXT_RISE_DP.dp.roundToPx()
    }
    AnimatedContent(
        targetState = text,
        modifier = modifier,
        transitionSpec = {
            val enter = fadeIn(
                tween(OverlayTokens.DURATION_BASE_MS, easing = EaseOutQuint),
            ) + slideInVertically(
                tween(OverlayTokens.DURATION_BASE_MS, easing = EaseOutQuint),
            ) { risePx }
            val exit = fadeOut(
                tween(OverlayTokens.DURATION_FAST_MS, easing = EaseOutQuint),
            ) + slideOutVertically(
                tween(OverlayTokens.DURATION_FAST_MS, easing = EaseOutQuint),
            ) { -risePx }
            enter togetherWith exit
        },
        label = "pill-label",
    ) { value ->
        val blurRadius by transition.animateFloat(
            transitionSpec = {
                tween(
                    if (targetState == EnterExitState.Visible) {
                        OverlayTokens.DURATION_BASE_MS
                    } else {
                        OverlayTokens.DURATION_FAST_MS
                    },
                    easing = EaseOutQuint,
                )
            },
            label = "pill-label-blur",
        ) { state ->
            if (state == EnterExitState.Visible) 0f else OverlayTokens.PILL_TEXT_BLUR_DP.toFloat()
        }
        Text(
            text = value,
            color = color,
            fontSize = fontSizeSp.sp,
            fontWeight = fontWeight,
            maxLines = maxLines,
            textAlign = textAlign,
            modifier = Modifier.blur(blurRadius.dp),
        )
    }
}
