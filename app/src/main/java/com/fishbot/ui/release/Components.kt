package com.fishbot.ui.release

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import com.fishbot.R
import com.fishbot.design.FishTokens
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Kartu dasar launcher: #18181C, garis 1px #2B2B31, radius 12. */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassSurface(
                shape = FishShapes.Card,
                tint = FishTokens.GlassTintCard,
                fallback = FishColors.Surface,
                borderColor = FishColors.Line,
            )
            .padding(12.dp),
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
    fillWidth: Boolean = true,
    loading: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = FishShapes.Button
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
    val borderColor = when (variant) {
        FishButtonVariant.Primary -> Color(0x24FFFFFF)
        FishButtonVariant.Secondary -> FishColors.Line
        FishButtonVariant.Danger -> Color(0x24FFFFFF)
    }
    val base = modifier
        .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
        .height(FishDims.TouchTarget)
        .fishPress(enabled, interaction)
        .clip(shape)
    val surface = if (variant == FishButtonVariant.Secondary) {
        base.glassSurface(
            shape = shape,
            tint = FishTokens.GlassTintButton,
            fallback = FishColors.Secondary,
            borderColor = FishColors.Line,
            blurDp = 4f,
            lensRefractionDp = 6f,
            lensAmountDp = 12f,
        )
    } else {
        base
            .background(brush)
            .border(FishDims.Border, borderColor, shape)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = surface
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .alpha(if (enabled) 1f else 0.55f)
            .padding(horizontal = 12.dp),
    ) {
        if (loading) {
            androidx.compose.material3.CircularProgressIndicator(
                color = contentColor,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = contentColor,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

enum class FishChipTone { Neutral, Warn }

/** Chip kecil bergaris, teks tabular. */
@Composable
fun AppChip(
    text: String,
    modifier: Modifier = Modifier,
    tone: FishChipTone = FishChipTone.Neutral,
    @DrawableRes icon: Int? = null,
    onClick: (() -> Unit)? = null,
) {
    if (onClick != null) {
        // Area sentuh minimal 44dp; ukuran pil tetap ringkas.
        Box(
            modifier = modifier
                .heightIn(min = 44.dp)
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            AppChipVisual(text = text, tone = tone, icon = icon)
        }
    } else {
        AppChipVisual(text = text, tone = tone, icon = icon, modifier = modifier)
    }
}

@Composable
private fun AppChipVisual(
    text: String,
    tone: FishChipTone,
    icon: Int?,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(percent = 50)
    val contentColor = if (tone == FishChipTone.Warn) FishColors.Warn else FishColors.Text
    val borderColor = if (tone == FishChipTone.Warn) FishColors.WarnBorder else FishColors.Line
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .heightIn(min = 26.dp)
            .clip(shape)
            .background(FishColors.Bg)
            .border(FishDims.Border, borderColor, shape)
            .padding(horizontal = 12.dp, vertical = 2.dp),
    ) {
        if (icon != null) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = text,
            color = contentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
fun AppTag(
    text: String,
    modifier: Modifier = Modifier,
    warn: Boolean = false,
    dim: Boolean = false,
) {
    val shape = RoundedCornerShape(percent = 50)
    val contentColor = when {
        warn -> FishColors.Warn
        dim -> FishColors.TextDim
        else -> FishColors.Text
    }
    val borderColor = if (warn) FishColors.WarnBorder else FishColors.Line
    Text(
        text = text,
        color = contentColor,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = modifier
            .clip(shape)
            .background(FishColors.Bg)
            .border(FishDims.Border, borderColor, shape)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/** Segmented control: trek gelap, item aktif perak. */
@Composable
fun AppSegmented(
    items: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .fillMaxWidth()
            .glassSurface(
                shape = FishShapes.Card,
                tint = FishTokens.GlassTintTrack,
                fallback = FishColors.Bg,
                borderColor = FishColors.Line,
                blurDp = 4f,
                lensRefractionDp = 8f,
                lensAmountDp = 16f,
            )
            .padding(3.dp),
    ) {
        items.forEachIndexed { index, label ->
            val on = index == selected
            val interaction = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .then(
                        if (on) {
                            Modifier.background(FishColors.AccentBrush)
                        } else {
                            Modifier
                        },
                    )
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(index) },
                    )
                    .semantics {
                        this.selected = on
                        contentDescription = label
                    },
            ) {
                Text(
                    text = label,
                    color = if (on) FishColors.OnAccent else FishColors.TextDim,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

/** Toggle 44x26 di dalam area sentuh 52x48. */
@Composable
fun AppToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val track by animateColorAsState(
        targetValue = if (checked) FishColors.AccentDeep else FishColors.Track,
        animationSpec = tween(220),
        label = "toggle-track",
    )
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 18.dp else 0.dp,
        animationSpec = tween(220),
        label = "toggle-knob",
    )
    val knobColor by animateColorAsState(
        targetValue = if (checked) FishColors.KnobOn else Color.White,
        animationSpec = tween(220),
        label = "toggle-knob-color",
    )
    Box(
        modifier = modifier
            .size(width = 52.dp, height = 48.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .semantics { stateDescription = if (checked) "Aktif" else "Mati" }
            .alpha(if (enabled) 1f else 0.5f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .width(44.dp)
                .height(26.dp)
                .glassSurface(
                    shape = RoundedCornerShape(percent = 50),
                    tint = track.copy(alpha = 0.82f),
                    fallback = track,
                    borderColor = FishColors.Line,
                    borderWidth = 0.dp,
                    blurDp = 4f,
                    lensRefractionDp = 3f,
                    lensAmountDp = 6f,
                    highlightAlpha = 0.35f,
                ),
        )
        Box(
            Modifier
                .offset(x = (-13).dp + knobOffset)
                .size(20.dp)
                .glassSurface(
                    shape = CircleShape,
                    tint = knobColor.copy(alpha = 0.92f),
                    fallback = knobColor,
                    borderColor = FishColors.Line,
                    borderWidth = 0.dp,
                    blurDp = 3f,
                    lensRefractionDp = 2f,
                    lensAmountDp = 4f,
                    highlightAlpha = 0.5f,
                ),
        )
    }
}

/** Baris daftar: ikon kiri, judul + subjudul, trailing. */
@Composable
fun AppRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    @DrawableRes leadingIcon: Int? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val interaction = remember { MutableInteractionSource() }
    val base = modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
        .clip(FishShapes.Card)
        .background(FishColors.Surface)
        .border(FishDims.Border, FishColors.Line, FishShapes.Card)
    val clickable = if (onClick != null) {
        base.clickable(
            interactionSource = interaction,
            indication = null,
            role = Role.Button,
            onClick = onClick,
        )
    } else {
        base
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = clickable.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                painter = painterResource(leadingIcon),
                contentDescription = null,
                tint = FishColors.TextDim,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = FishColors.Text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = FishColors.TextDim,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

/** Baris kunci-nilai untuk kartu detail. */
@Composable
fun KvRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = FishColors.Text,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp, horizontal = 4.dp),
    ) {
        Text(label, color = FishColors.TextDim, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(10.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 2,
        )
    }
}

@Composable
fun SectionCaption(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        color = FishColors.TextDim,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.8.sp,
        modifier = modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp),
    )
}

/** Header layar: judul, subjudul, aksi kanan opsional. */
@Composable
fun AppHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    logo: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
        ) {
            if (logo) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x14FFFFFF))
                        .border(FishDims.Border, FishColors.Line, RoundedCornerShape(12.dp)),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_fish),
                        contentDescription = null,
                        tint = FishColors.Text,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = FishColors.Text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 20.sp,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        color = FishColors.TextDim,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            trailing()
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
                    colors = listOf(FishColors.Surface, Color(0xFF232329), FishColors.Surface),
                    start = Offset(if (motion) shift else 0f, 0f),
                    end = Offset(if (motion) shift + 400f else 400f, 0f),
                ),
            ),
    )
}

/** Empty state bergaris putus-putus. */
@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(FishShapes.Card),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 1.dp.toPx()
            drawRoundRect(
                color = FishColors.Line,
                cornerRadius = CornerRadius(12.dp.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = stroke,
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(5.dp.toPx(), 5.dp.toPx()),
                    ),
                ),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 34.dp),
        ) {
            Text(
                text = title,
                color = FishColors.Text,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = message,
                color = FishColors.TextDim,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** Blur 12 dp di belakang dialog; butuh Android 12+ dan liquid glass aktif. */
@Composable
private fun DialogBlurBehind(enabled: Boolean) {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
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
    danger: Boolean = true,
) {
    val motion = rememberMotionEnabled()
    val glass = LocalGlass.current?.active == true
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
        DialogBlurBehind(enabled = glass)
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
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            val dialogSurface = if (glass) {
                Modifier
                    .background(FishTokens.GlassTintDialog)
                    .border(FishDims.Border, FishTokens.GlassBorder, FishShapes.Dialog)
            } else {
                Modifier
                    .background(FishColors.Surface)
                    .border(FishDims.Border, FishColors.Line, FishShapes.Dialog)
            }
            Column(
                modifier = Modifier
                    .width(320.dp)
                    .graphicsLayer { translationX = offset.value }
                    .clip(FishShapes.Dialog)
                    .then(dialogSurface)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(16.dp),
            ) {
                Text(
                    text = title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = FishColors.Text,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = message,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = FishColors.TextDim,
                    lineHeight = 19.sp,
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FishButton(
                        text = "Batal",
                        onClick = onDismiss,
                        variant = FishButtonVariant.Secondary,
                        modifier = Modifier.weight(1f),
                    )
                    FishButton(
                        text = confirmLabel,
                        onClick = onConfirm,
                        variant = if (danger) FishButtonVariant.Danger else FishButtonVariant.Primary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** Dialog informasi satu tombol, gaya sama dengan [ConfirmDialog]. */
@Composable
fun AppInfoDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    confirmLabel: String = "Mengerti",
) {
    val glass = LocalGlass.current?.active == true
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = true,
            dismissOnBackPress = true,
        ),
    ) {
        DialogBlurBehind(enabled = glass)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(FishColors.Scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            val dialogSurface = if (glass) {
                Modifier
                    .background(FishTokens.GlassTintDialog)
                    .border(FishDims.Border, FishTokens.GlassBorder, FishShapes.Dialog)
            } else {
                Modifier
                    .background(FishColors.Surface)
                    .border(FishDims.Border, FishColors.Line, FishShapes.Dialog)
            }
            Column(
                modifier = Modifier
                    .width(320.dp)
                    .clip(FishShapes.Dialog)
                    .then(dialogSurface)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(16.dp),
            ) {
                Text(
                    text = title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = FishColors.Text,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = message,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = FishColors.TextDim,
                    lineHeight = 19.sp,
                )
                Spacer(Modifier.height(14.dp))
                FishButton(
                    text = confirmLabel,
                    onClick = onDismiss,
                    variant = FishButtonVariant.Primary,
                )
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
                .glassSurface(
                    shape = RoundedCornerShape(percent = 50),
                    tint = FishTokens.GlassTintToast,
                    fallback = Color(0xFF26262C),
                    borderColor = FishColors.Line,
                    blurDp = 4f,
                    lensRefractionDp = 4f,
                    lensAmountDp = 8f,
                )
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

enum class FishTab(val route: String, val label: String, @DrawableRes val icon: Int) {
    Home("home", "Home", R.drawable.ic_nav_home),
    Statistik("statistik", "Statistik", R.drawable.ic_chart),
    Riwayat("riwayat", "Riwayat", R.drawable.ic_nav_riwayat),
    Tentang("tentang", "Tentang", R.drawable.ic_nav_tentang),
}

/** Navigasi bawah 4 tab; item aktif berlatar putih 10%. */
@Composable
fun BottomNav(
    currentRoute: String,
    onSelect: (FishTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = FishTab.entries
    val selectedIndex = tabs.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
    val scope = rememberCoroutineScope()
    val indicator = remember { Animatable(selectedIndex.toFloat()) }
    val press = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(selectedIndex, dragging) {
        if (!dragging) {
            indicator.animateTo(
                selectedIndex.toFloat(),
                spring(0.75f, 350f, 0.001f),
            )
        }
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .glassSurface(
                shape = RoundedCornerShape(percent = 50),
                tint = FishTokens.GlassTintNav,
                fallback = FishColors.Surface,
                borderColor = FishColors.Line,
                blurDp = 4f,
                lensRefractionDp = 16f,
                lensAmountDp = 32f,
                highlightAlpha = 0.85f,
                sheenAlpha = 0.12f,
                useNavBackdrop = true,
            )
            .padding(6.dp),
    ) {
        val slot = maxWidth / tabs.size
        val slotPx = constraints.maxWidth.toFloat() / tabs.size
        // Kapsul mini yang menggeser mengikuti tab terpilih atau jari.
        Box(
            modifier = Modifier
                .offset { IntOffset((slotPx * indicator.value).roundToInt(), 0) }
                .width(slot)
                .fillMaxHeight()
                .glassSurface(
                    shape = FishShapes.Pill,
                    tint = Color(0x2EFFFFFF),
                    fallback = Color(0x1AFFFFFF),
                    borderColor = Color.Transparent,
                    borderWidth = 0.dp,
                    blurDp = 4f,
                    lensRefractionDp = 8f,
                    lensAmountDp = 16f,
                    highlightAlpha = 0.7f,
                    sheenAlpha = 0.1f,
                    useNavBackdrop = true,
                    shadowRadiusDp = 0f,
                    layerBlock = {
                        val progress = press.value
                        if (size.width > 0) {
                            val maxScale = (size.width + 16.dp.toPx()) / size.width
                            val scale = 1f + (maxScale - 1f) * progress
                            scaleX = scale
                            scaleY = scale
                        }
                    },
                ),
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(tabs.size) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        dragging = true
                        scope.launch {
                            press.animateTo(1f, spring(0.5f, 300f, 0.001f))
                        }
                        val localSlot = size.width.toFloat() / tabs.size
                        scope.launch {
                            indicator.snapTo(
                                ((down.position.x / localSlot) - 0.5f)
                                    .coerceIn(0f, (tabs.size - 1).toFloat()),
                            )
                        }
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            scope.launch {
                                indicator.snapTo(
                                    ((change.position.x / localSlot) - 0.5f)
                                        .coerceIn(0f, (tabs.size - 1).toFloat()),
                                )
                            }
                        }
                        val target = indicator.value.roundToInt().coerceIn(0, tabs.size - 1)
                        dragging = false
                        scope.launch {
                            indicator.animateTo(target.toFloat(), spring(0.75f, 350f, 0.001f))
                            press.animateTo(0f, spring(0.5f, 300f, 0.001f))
                        }
                        onSelect(tabs[target])
                    }
                },
        ) {
            tabs.forEachIndexed { index, tab ->
                val on = index == selectedIndex
                val interaction = remember { MutableInteractionSource() }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Tab,
                            onClick = { onSelect(tab) },
                        )
                        .semantics {
                            role = Role.Tab
                            selected = on
                            contentDescription = tab.label
                            stateDescription = if (on) "Dipilih" else "Tidak dipilih"
                        },
                ) {
                    Icon(
                        painter = painterResource(tab.icon),
                        contentDescription = null,
                        tint = if (on) FishColors.Text else FishColors.TextDim,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = tab.label,
                        color = if (on) FishColors.Text else FishColors.TextDim,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Animasi masuk layar: fade + naik 6dp, hormati reduced motion. */
@Composable
fun ScreenIn(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val motion = rememberMotionEnabled()
    val alpha = remember { Animatable(if (motion) 0f else 1f) }
    val offset = remember { Animatable(if (motion) 6f else 0f) }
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

/** Kartu angka ringkas untuk grid 2 kolom. */
@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .glassSurface(
                shape = FishShapes.Tile,
                tint = FishTokens.GlassTintTile,
                fallback = FishColors.Surface,
                borderColor = FishColors.Line,
                blurDp = 4f,
                lensRefractionDp = 8f,
                lensAmountDp = 16f,
            )
            .padding(12.dp),
    ) {
        Text(label, color = FishColors.TextDim, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(value, color = FishColors.Text, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** J:MM:SS untuk durasi sesi. */
fun formatClock(seconds: Long): String {
    val total = seconds.coerceAtLeast(0L)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return "%02d:%02d:%02d".format(h, m, s)
}

/** "1j 12m" untuk daftar riwayat. */
fun formatDurationShort(seconds: Long): String {
    val total = seconds.coerceAtLeast(0L)
    val h = total / 3600
    val m = (total % 3600) / 60
    return when {
        h > 0 -> "${h}j ${m}m"
        m > 0 -> "${m}m"
        else -> "${total}s"
    }
}
