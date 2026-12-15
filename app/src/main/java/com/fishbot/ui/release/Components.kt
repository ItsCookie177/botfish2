package com.fishbot.ui.release

import android.os.Build
import android.view.WindowManager
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.view.HapticFeedbackConstants
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.window.DialogWindowProvider
import com.fishbot.R
import com.fishbot.overlay.OverlayTokens
import kotlinx.coroutines.launch

@Composable
fun FishCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(FishShapes.Card)
            .background(FishColors.Surface)
            .border(FishDims.Border, FishColors.Line, FishShapes.Card)
            .padding(14.dp),
        content = content,
    )
}

enum class FishButtonVariant { Primary, Danger, Secondary }

@Composable
fun FishButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: FishButtonVariant = FishButtonVariant.Primary,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    big: Boolean = false,
    fillWidth: Boolean = true,
    loading: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = if (big) FishShapes.BigButton else FishShapes.Button
    val brush: Brush = when (variant) {
        FishButtonVariant.Primary -> FishColors.AccentBrush
        FishButtonVariant.Danger -> FishColors.DangerBrush
        FishButtonVariant.Secondary -> FishColors.SecondaryBrush
    }
    val contentColor = when (variant) {
        FishButtonVariant.Primary -> FishColors.OnAccent
        FishButtonVariant.Secondary -> FishColors.Text
        FishButtonVariant.Danger -> FishColors.White
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .height(if (big) 76.dp else FishDims.TouchTarget)
            .fishPress(enabled, interaction)
            .clip(shape)
            .background(brush)
            .border(FishDims.Border, FishColors.Line, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .alpha(if (enabled) 1f else 0.4f)
            .padding(horizontal = 12.dp),
    ) {
        if (loading) {
            androidx.compose.material3.CircularProgressIndicator(
                color = contentColor,
                strokeWidth = 3.dp,
                modifier = Modifier.size(if (big) 28.dp else 20.dp),
            )
            Spacer(Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(
                painter = painterResource(icon),
                contentDescription = text,
                tint = contentColor,
                modifier = Modifier.size(if (big) 28.dp else 22.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = contentColor,
            fontWeight = FontWeight.ExtraBold,
            fontSize = if (big) 22.sp else 14.sp,
        )
    }
}

@Composable
fun StatusPill(running: Boolean, label: String, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(FishColors.Surface)
            .border(FishDims.Border, FishColors.Line, RoundedCornerShape(percent = 50))
            .padding(start = 8.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .background(
                    if (running) FishColors.Accent else FishColors.Off,
                    RoundedCornerShape(percent = 50),
                ),
        )
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = FishColors.Text)
    }
}

enum class FishChipTone { Neutral, Positive, Negative }

@Composable
fun FishChip(
    text: String,
    tone: FishChipTone = FishChipTone.Neutral,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
) {
    val background = when (tone) {
        FishChipTone.Neutral -> FishColors.ChipBg
        FishChipTone.Positive -> Color(0x24FFFFFF)
        FishChipTone.Negative -> FishColors.DangerBg
    }
    val foreground = if (tone == FishChipTone.Negative) FishColors.DangerText else FishColors.Text
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(background)
            .border(
                FishDims.Border,
                if (tone == FishChipTone.Negative) {
                    FishColors.Danger.copy(alpha = 0.35f)
                } else {
                    FishColors.Line
                },
                RoundedCornerShape(percent = 50),
            )
            .padding(horizontal = 10.dp, vertical = 2.dp),
    ) {
        if (icon != null) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = foreground,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(3.dp))
        }
        Text(
            text = text,
            color = foreground,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
fun FeatureTile(
    label: String,
    @DrawableRes icon: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scale = rememberPopScale(checked)
    val shape = FishShapes.Tile
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .heightIn(min = 84.dp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                alpha = if (enabled) 1f else 0.45f
            }
            .clip(shape)
            .background(if (checked) FishColors.AccentBrush else FishColors.SecondaryBrush)
            .border(FishDims.Border, FishColors.Line, shape)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .semantics {
                stateDescription = when {
                    !enabled -> "Selalu aktif"
                    checked -> "Aktif"
                    else -> "Mati"
                }
            }
            .padding(horizontal = 2.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = if (checked) FishColors.OnAccent else FishColors.TextDim,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = if (checked) FishColors.OnAccent else FishColors.TextDim,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

@Composable
fun StatusBanner(
    ready: Boolean,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    val shape = FishShapes.Card
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 96.dp)
            .clip(shape)
            .background(FishColors.Surface)
            .border(FishDims.Border, FishColors.Line, shape)
            .semantics {
                contentDescription = "$title. $message"
                stateDescription = if (ready) "Siap digunakan" else "Belum siap"
            }
            .padding(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(FishColors.ChipBg)
                .border(FishDims.Border, FishColors.Line, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(if (ready) R.drawable.ic_check else R.drawable.ic_warn),
                contentDescription = null,
                tint = if (ready) FishColors.Accent else FishColors.Off,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = FishColors.Text,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = message,
                color = FishColors.TextDim,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun DelaySlider(
    value: Int,
    onValueChange: (Int) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    min: Int = 0,
    max: Int = 300,
    step: Int = 10,
) {
    val steps = ((max - min) / step - 1).coerceAtLeast(0)
    Slider(
        value = value.toFloat(),
        onValueChange = { raw ->
            val snapped = (raw / step).roundToInt() * step
            onValueChange(snapped.coerceIn(min, max))
        },
        onValueChangeFinished = onValueChangeFinished,
        valueRange = min.toFloat()..max.toFloat(),
        steps = steps,
        colors = SliderDefaults.colors(
            thumbColor = FishColors.Accent,
            activeTrackColor = FishColors.Accent,
            inactiveTrackColor = FishColors.Track,
            activeTickColor = FishColors.OnAccent,
            inactiveTickColor = FishColors.OnAccent,
        ),
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Lama tahan lempar dalam milidetik" },
    )
}

@Composable
fun SkeletonCard(height: Int = 100, modifier: Modifier = Modifier) {
    val motion = rememberMotionEnabled()
    val transition = rememberInfiniteTransition(label = "skeleton")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 200f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
        label = "shift",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(FishShapes.Card)
            .background(
                Brush.linearGradient(
                    colors = listOf(FishColors.Surface, FishColors.Line, FishColors.Surface),
                    start = Offset(if (motion) shift else 0f, 0f),
                    end = Offset(if (motion) shift + 400f else 400f, 0f),
                ),
            ),
    )
}

@Composable
fun StateCard(
    error: Boolean,
    @DrawableRes icon: Int,
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FishCard(modifier) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = if (error) FishColors.Danger else FishColors.TextDim,
                modifier = Modifier.size(52.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = FishColors.Text)
            Spacer(Modifier.height(6.dp))
            Text(
                text = message,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = FishColors.TextDim,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            FishButton(
                text = actionLabel,
                onClick = onAction,
                variant = if (error) FishButtonVariant.Danger else FishButtonVariant.Primary,
                fillWidth = false,
                modifier = Modifier.width(180.dp),
            )
        }
    }
}

/** Blur 12 dp di belakang dialog; butuh Android 12+. */
@Composable
private fun DialogBlurBehind() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val view = LocalView.current
    val radius = with(view.resources.displayMetrics) { (12f * density).roundToInt() }
    DisposableEffect(view) {
        view.post {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@post
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { setBlurBehindRadius(radius) }
        }
        onDispose { }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val motion = rememberMotionEnabled()
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val nudgePx = with(density) { 5.dp.toPx() }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = true,
        ),
    ) {
        DialogBlurBehind()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(FishColors.Scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        if (motion) {
                            scope.launch {
                                listOf(-nudgePx, nudgePx, -nudgePx, nudgePx, 0f).forEach {
                                    offset.animateTo(it, tween(45))
                                }
                            }
                        }
                    },
                )
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            FishCard(
                modifier = Modifier
                    .width(300.dp)
                    .graphicsLayer { translationX = offset.value }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Text(
                    text = title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = FishColors.Text,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = message,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = FishColors.TextDim,
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FishButton(
                        text = "Batal",
                        onClick = onDismiss,
                        variant = FishButtonVariant.Secondary,
                        modifier = Modifier.weight(1f),
                    )
                    FishButton(
                        text = confirmLabel,
                        onClick = onConfirm,
                        variant = FishButtonVariant.Danger,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
fun ToastHost(message: String?, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn() + scaleIn(initialScale = 0.86f, animationSpec = FishSpring),
        exit = fadeOut() + scaleOut(targetScale = 0.86f, animationSpec = FishSpring),
        modifier = modifier,
    ) {
        Text(
            text = message.orEmpty(),
            color = FishColors.Text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(percent = 50))
                .background(FishColors.Secondary)
                .border(FishDims.Border, FishColors.ToastBorder, RoundedCornerShape(percent = 50))
                .padding(horizontal = 18.dp, vertical = 10.dp),
        )
    }
}

@Composable
fun ScreenHeader(
    title: String,
    running: Boolean,
    statusLabel: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = FishDims.Edge, vertical = 12.dp),
        ) {
            Text(
                text = title,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = FishColors.Text,
            )
            StatusPill(running = running, label = statusLabel)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(FishDims.Border)
                .background(FishColors.Line),
        )
    }
}

@Composable
fun ScreenIn(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val motion = rememberMotionEnabled()
    val alpha = remember { Animatable(if (motion) 0f else 1f) }
    val offset = remember { Animatable(if (motion) 8f else 0f) }
    LaunchedEffect(Unit) {
        if (motion) {
            launch { alpha.animateTo(1f, tween(240)) }
            offset.animateTo(0f, FishSpring)
        }
    }
    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha.value
            translationY = offset.value.dp.toPx()
        },
        content = content,
    )
}

enum class FishTab(val route: String, val label: String, @DrawableRes val icon: Int) {
    Home("home", "Home", R.drawable.ic_nav_home),
    Fitur("fitur", "Fitur", R.drawable.ic_nav_fitur),
    Riwayat("riwayat", "Riwayat", R.drawable.ic_nav_riwayat),
    Tentang("tentang", "Tentang", R.drawable.ic_nav_tentang),
}

@Composable
fun BottomNav(
    currentRoute: String,
    onSelect: (FishTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = FishTab.entries
    val selectedIndex = tabs.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
    val motion = rememberMotionEnabled()
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val activeIndex by rememberUpdatedState(selectedIndex)
    val scale = density.fontScale

    var widthPx by remember { mutableIntStateOf(0) }
    var targetIndex by remember { mutableIntStateOf(selectedIndex) }
    var dimIndex by remember { mutableIntStateOf(-1) }
    var lastWidth by remember { mutableIntStateOf(0) }
    var edgesReady by remember { mutableStateOf(false) }
    val left = remember { Animatable(0f) }
    val right = remember { Animatable(0f) }
    val slop = with(density) { OverlayTokens.NAV_SLOP_DP.dp.toPx() }
    val tabW = if (widthPx > 0) widthPx / tabs.size.toFloat() else 0f

    fun animateEdges(l: Float, r: Float) {
        if (!motion) {
            scope.launch {
                left.snapTo(l)
                right.snapTo(r)
            }
            return
        }
        val movingRight = (l + r) / 2f > (left.value + right.value) / 2f
        val front = OverlayTokens.NAV_FRONT_STIFFNESS
        val back = OverlayTokens.NAV_BACK_STIFFNESS
        val damping = OverlayTokens.NAV_DAMPING
        scope.launch {
            left.animateTo(
                l,
                spring(dampingRatio = damping, stiffness = if (movingRight) back else front),
            )
        }
        scope.launch {
            right.animateTo(
                r,
                spring(dampingRatio = damping, stiffness = if (movingRight) front else back),
            )
        }
    }

    fun animateIndex(index: Int) {
        if (tabW <= 0f) return
        targetIndex = index
        animateEdges(index * tabW, (index + 1) * tabW)
    }

    fun animateCenter(center: Float) {
        if (tabW <= 0f) return
        val c = center.coerceIn(tabW / 2f, widthPx - tabW / 2f)
        animateEdges(c - tabW / 2f, c + tabW / 2f)
    }

    LaunchedEffect(selectedIndex, widthPx, motion) {
        if (widthPx <= 0) return@LaunchedEffect
        if (!edgesReady || widthPx != lastWidth) {
            left.snapTo(selectedIndex * tabW)
            right.snapTo((selectedIndex + 1) * tabW)
            targetIndex = selectedIndex
            edgesReady = true
            lastWidth = widthPx
        } else if (targetIndex != selectedIndex) {
            animateIndex(selectedIndex)
        }
    }

    var moving by remember { mutableStateOf(false) }
    LaunchedEffect(widthPx) {
        val threshold = with(density) { OverlayTokens.NAV_MOVING_DP_PER_S.dp.toPx() }
        while (true) {
            withFrameNanos {
                moving = abs(left.velocity) + abs(right.velocity) > threshold
            }
        }
    }
    val indicatorColor by animateFloatAsState(
        targetValue = if (moving) 1f else 0f,
        animationSpec = tween(150),
        label = "nav-indicator-color",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = OverlayTokens.NAV_MARGIN_DP.dp)
            .height(OverlayTokens.NAV_HEIGHT_DP.dp)
            .background(FishColors.Surface, RoundedCornerShape(com.fishbot.design.FishTokens.RADIUS_NAV.dp))
            .border(
                OverlayTokens.NAV_BORDER_DP.dp,
                FishColors.Line,
                RoundedCornerShape(com.fishbot.design.FishTokens.RADIUS_NAV.dp),
            )
            .padding(OverlayTokens.NAV_BORDER_DP.dp + OverlayTokens.NAV_PADDING_DP.dp)
            .onSizeChanged { widthPx = it.width }
            .pointerInput(selectedIndex, widthPx, motion) {
                awaitEachGesture {
                    if (widthPx <= 0) return@awaitEachGesture
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val x0 = down.position.x
                    val startIndex = (x0 / tabW).toInt().coerceIn(0, tabs.lastIndex)
                    var dragged = false
                    var hoverIndex = startIndex
                    var ended = false
                    if (startIndex != activeIndex) {
                        dimIndex = startIndex
                        animateIndex(startIndex)
                    }
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!dragged && abs(change.position.x - x0) >= slop) {
                            dragged = true
                        }
                        if (dragged) {
                            animateCenter(change.position.x)
                            val idx = (change.position.x / tabW).toInt()
                                .coerceIn(0, tabs.lastIndex)
                            if (idx != hoverIndex) {
                                hoverIndex = idx
                                view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
                            }
                            dimIndex = idx
                        }
                        change.consume()
                        if (!change.pressed) {
                            if (event.changes.any { it.pressed }) continue
                            ended = true
                            val inside = change.position.x in 0f..widthPx.toFloat()
                            if (!inside) {
                                dimIndex = -1
                                animateIndex(activeIndex)
                            } else if (dragged) {
                                val idx = (change.position.x / tabW).toInt()
                                    .coerceIn(0, tabs.lastIndex)
                                dimIndex = -1
                                targetIndex = idx
                                if (idx == activeIndex) {
                                    animateIndex(activeIndex)
                                } else {
                                    animateIndex(idx)
                                    onSelect(tabs[idx])
                                }
                            } else {
                                dimIndex = -1
                                if (startIndex == activeIndex) {
                                    animateIndex(activeIndex)
                                } else {
                                    animateIndex(startIndex)
                                    onSelect(tabs[startIndex])
                                }
                            }
                            break
                        }
                    }
                    if (!ended) {
                        dimIndex = -1
                        animateIndex(activeIndex)
                    }
                }
            },
    ) {
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize()) {
                if (!edgesReady || tabW <= 0f) return@Canvas
                val color = androidx.compose.ui.graphics.lerp(
                    Color(0x1AFFFFFF),
                    Color(0x29FFFFFF),
                    indicatorColor,
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left.value, 0f),
                    size = Size((right.value - left.value).coerceAtLeast(0f), size.height),
                    cornerRadius = CornerRadius(size.height / 2f),
                )
            }
            Row(Modifier.fillMaxSize()) {
                tabs.forEachIndexed { index, tab ->
                    val isSelected = index == selectedIndex
                    val dim by animateFloatAsState(
                        if (dimIndex == index) OverlayTokens.NAV_DIM_ALPHA else 1f,
                        tween(120),
                        label = "nav-dim-$index",
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(OverlayTokens.NAV_TAB_HEIGHT_DP.dp)
                            .alpha(dim)
                            .semantics {
                                role = Role.Tab
                                selected = isSelected
                                contentDescription = tab.label
                                stateDescription = if (isSelected) "Dipilih" else "Tidak dipilih"
                                onClick(label = tab.label) {
                                    onSelect(tab)
                                    true
                                }
                            },
                    ) {
                        Icon(
                            painter = painterResource(tab.icon),
                            contentDescription = null,
                            tint = if (isSelected) FishColors.Text else FishColors.TextDim,
                            modifier = Modifier.size(OverlayTokens.NAV_ICON_DP.dp),
                        )
                        Text(
                            text = tab.label,
                            fontSize = if (scale > 1.3f) {
                                OverlayTokens.NAV_LABEL_BIG_FONT_SP.sp
                            } else {
                                OverlayTokens.NAV_LABEL_SP.sp
                            },
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isSelected) FishColors.Text else FishColors.TextDim,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Radius navbar 22 dp dari token bersama. */

/**
 * Shared Loading/Error/Empty/Content gate for screens without their own state
 * machine. Skips the gate entirely once content is ready.
 */
@Composable
fun ScreenGate(
    loaded: Boolean,
    error: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    empty: Boolean = false,
    emptyMessage: String = "Belum ada data.",
    emptyTitle: String = "Masih kosong",
    content: @Composable () -> Unit,
) {
    when {
        !loaded -> Column(
            modifier = modifier.padding(FishDims.Edge),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SkeletonCard(height = 120)
            SkeletonCard(height = 84)
            SkeletonCard(height = 84)
        }

        error != null -> Column(modifier.padding(FishDims.Edge)) {
            StateCard(
                error = true,
                icon = R.drawable.ic_warn,
                title = "Terjadi masalah",
                message = error,
                actionLabel = "Coba lagi",
                onAction = onRetry,
            )
        }

        empty -> Column(modifier.padding(FishDims.Edge)) {
            StateCard(
                error = false,
                icon = R.drawable.ic_fish,
                title = emptyTitle,
                message = emptyMessage,
                actionLabel = "Muat ulang",
                onAction = onRetry,
            )
        }

        else -> content()
    }
}
