package com.fishbot.ui.release

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** False when the user turned system animations off (reduced motion). */
@Composable
fun rememberMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) > 0f
        }.getOrDefault(true)
    }
}

val FishSpring = spring<Float>(dampingRatio = 0.55f, stiffness = 600f)

/** 3D press: scale 0.94 + 2dp down while held. */
@Composable
fun Modifier.fishPress(
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
): Modifier {
    val motion = rememberMotionEnabled()
    val pressed by interactionSource.collectIsPressedAsState()
    val down = enabled && pressed && motion
    return this
        .scale(if (down) 0.94f else 1f)
        .graphicsLayer { translationY = if (down) 2.dp.toPx() else 0f }
}

/** 1 -> 0.88 -> 1.07 -> 1 pop, no-op when reduced motion is on. */
@Composable
fun rememberPopScale(trigger: Any?): Animatable<Float, *> {
    val scale = remember { Animatable(1f) }
    val motion = rememberMotionEnabled()
    var first by remember { androidx.compose.runtime.mutableStateOf(true) }
    LaunchedEffect(trigger) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (!motion) return@LaunchedEffect
        scale.snapTo(0.88f)
        scale.animateTo(1.07f, tween(90))
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioHighBouncy))
    }
    return scale
}
