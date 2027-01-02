package com.fishbot.overlay

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fishbot.design.FishTokens
import kotlin.math.roundToInt

enum class FishButtonVariant { PRIMARY, DANGER, INFO, SECONDARY }

@Composable
fun Modifier.overlayPress(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
): Modifier {
    val motion = LocalOverlayMotion.current
    val pressed by interactionSource.collectIsPressedAsState()
    val active = enabled && pressed
    val scale by animateFloatAsState(
        targetValue = if (active) OverlayTokens.PRESS_SCALE else 1f,
        animationSpec = tween(if (motion) OverlayTokens.DURATION_FAST_MS else 0),
        label = "overlay-press-scale",
    )
    val down by animateFloatAsState(
        targetValue = if (active) OverlayTokens.PRESS_DOWN_DP.toFloat() else 0f,
        animationSpec = tween(if (motion) OverlayTokens.DURATION_FAST_MS else 0),
        label = "overlay-press-down",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
        translationY = down.dp.toPx()
    }
}

@Composable
fun Modifier.overlayFocusRing(shape: Shape, color: Color = FishTokens.Accent): Modifier {
    var focused by remember { mutableStateOf(false) }
    return onFocusChanged { focused = it.isFocused }
        .drawWithContent {
            drawContent()
            if (focused) {
                val stroke = OverlayTokens.FOCUS_BORDER_DP.dp.toPx()
                drawRect(
                    color = color,
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(stroke),
                )
            }
        }
}

@Composable
fun FishButton(
    label: String,
    variant: FishButtonVariant,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    compact: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val shape = RoundedCornerShape(OverlayTokens.BUTTON_RADIUS_DP.dp)
    val interaction = remember { MutableInteractionSource() }
    val background: Brush = when (variant) {
        FishButtonVariant.PRIMARY -> Brush.verticalGradient(
            listOf(FishTokens.Accent, FishTokens.AccentDeep),
        )
        FishButtonVariant.DANGER -> OverlayTheme.DangerBrush
        FishButtonVariant.INFO -> SolidColor(palette.outline)
        FishButtonVariant.SECONDARY -> SolidColor(palette.outline)
    }
    val content = when (variant) {
        FishButtonVariant.PRIMARY -> FishTokens.OnAccent
        FishButtonVariant.DANGER -> OverlayTheme.OnAction
        FishButtonVariant.INFO, FishButtonVariant.SECONDARY -> palette.onSurface
    }
    // Tombol berwarna penuh tidak perlu garis; tombol netral memakai garis 1 dp.
    val borderColor = when (variant) {
        FishButtonVariant.PRIMARY, FishButtonVariant.DANGER -> Color.Transparent
        FishButtonVariant.INFO, FishButtonVariant.SECONDARY -> palette.outline
    }
    Row(
        modifier = modifier
            .heightIn(min = if (compact) OverlayTokens.BUTTON_SMALL_MIN_DP.dp else OverlayTokens.BUTTON_MIN_DP.dp)
            .graphicsLayer { alpha = if (enabled) 1f else OverlayTokens.DISABLED_ALPHA }
            .overlayPress(interaction, enabled)
            .overlayFocusRing(shape)
            .clip(shape)
            .background(background, shape)
            .border(OverlayTokens.BUTTON_BORDER_DP.dp, borderColor, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = if (compact) 10.dp else 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            color = content,
            fontSize = if (compact) 13.sp else 14.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
        )
    }
}

@Composable
fun FishSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    description: String? = null,
) {
    val palette = LocalOverlayPalette.current
    val motion = LocalOverlayMotion.current
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(if (motion) OverlayTokens.DURATION_BASE_MS else 0),
        label = "switch-value",
    )
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = modifier
            .size(OverlayTokens.SWITCH_TOUCH_WIDTH_DP.dp, OverlayTokens.SWITCH_TOUCH_HEIGHT_DP.dp)
            .graphicsLayer { alpha = if (enabled) 1f else OverlayTokens.DISABLED_ALPHA }
            .toggleable(
                value = checked,
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .semantics {
                description?.let { contentDescription = it }
                stateDescription = if (checked) "Aktif" else "Mati"
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .width(OverlayTokens.SWITCH_TRACK_WIDTH_DP.dp)
                .height(OverlayTokens.SWITCH_TRACK_HEIGHT_DP.dp)
                .clip(RoundedCornerShape(OverlayTokens.SWITCH_TRACK_HEIGHT_DP.dp / 2))
                .fauxGlass(
                    shape = RoundedCornerShape(OverlayTokens.SWITCH_TRACK_HEIGHT_DP.dp / 2),
                    base = lerp(
                        OverlayTheme.controlSurface(palette, pressed && enabled),
                        FishTokens.Accent,
                        progress,
                    ),
                    surfaceAlpha = 0.9f,
                    borderColor = palette.outline,
                    borderWidth = 1.dp,
                ),
        )
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset(
                    x = (
                        OverlayMetrics.switchTrackLeftPx(
                            OverlayTokens.SWITCH_TOUCH_WIDTH_DP.toFloat(),
                            OverlayTokens.SWITCH_TRACK_WIDTH_DP.toFloat(),
                        ) +
                            OverlayTokens.SWITCH_INSET_DP +
                            OverlayTokens.SWITCH_TRAVEL_DP * progress
                        ).dp,
                )
                .size(OverlayTokens.SWITCH_KNOB_DP.dp)
                .shadow(1.dp, CircleShape)
                .fauxGlass(
                    shape = CircleShape,
                    base = lerp(Color.White, FishTokens.KnobOn, progress),
                    surfaceAlpha = 0.98f,
                    borderColor = palette.outline,
                    borderWidth = 1.dp,
                ),
        )
    }
}

@Composable
fun FishTile(
    label: String,
    icon: Int,
    enabled: Boolean,
    disabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOverlayPalette.current
    val shape = RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp)
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .heightIn(min = OverlayTokens.FEATURE_TILE_MIN_DP.dp)
            .graphicsLayer { alpha = if (disabled) OverlayTokens.DISABLED_ALPHA else 1f }
            .overlayPress(interaction, !disabled)
            .overlayFocusRing(shape)
            .clip(shape)
            .background(
                if (enabled) {
                    Brush.verticalGradient(listOf(FishTokens.Accent, FishTokens.AccentDeep))
                } else {
                    SolidColor(palette.surface2)
                },
                shape,
            )
            .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                contentDescription = label
                stateDescription = when {
                    disabled -> "Nonaktif karena minigame mati"
                    enabled -> "Aktif"
                    else -> "Mati"
                }
            }
            .padding(OverlayTokens.SPACE_1_DP.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = if (enabled) FishTokens.OnAccent else palette.onSurface2,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                color = if (enabled) FishTokens.OnAccent else palette.onSurface2,
                fontSize = OverlayTokens.FEATURE_TEXT_SP.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
        }
        if (enabled) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(OverlayTokens.SPACE_1_DP.dp)
                    .size(OverlayTokens.FEATURE_DOT_DP.dp)
                    .background(FishTokens.OnAccent, CircleShape),
            )
        }
    }
}

@Composable
fun ToggleChip(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOverlayPalette.current
    val shape = RoundedCornerShape(OverlayTokens.CHIP_RADIUS_DP.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier = modifier
            .heightIn(min = OverlayTokens.CHIP_MIN_DP.dp)
            .overlayPress(interaction)
            .overlayFocusRing(shape)
            .clip(shape)
            .background(
                if (checked) {
                    Brush.verticalGradient(listOf(FishTokens.Accent, FishTokens.AccentDeep))
                } else {
                    SolidColor(OverlayTheme.controlSurface(palette, pressed))
                },
                shape,
            )
            .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Checkbox,
                onClick = { onCheckedChange(!checked) },
            )
            .semantics {
                contentDescription = label
                stateDescription = if (checked) "Aktif" else "Mati"
            }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (checked) {
            Icon(
                painter = painterResource(com.fishbot.R.drawable.ic_check),
                contentDescription = null,
                tint = FishTokens.OnAccent,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = label,
            color = if (checked) FishTokens.OnAccent else palette.onSurface,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
        )
    }
}

@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOverlayPalette.current
    val container = RoundedCornerShape(OverlayTokens.SEG_CONTAINER_RADIUS_DP.dp)
    Row(
        modifier = modifier
            .clip(container)
            .background(palette.surface2, container)
            .padding(OverlayTokens.SEG_PADDING_DP.dp),
        horizontalArrangement = Arrangement.spacedBy(OverlayTokens.SPACE_1_DP.dp),
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val shape = RoundedCornerShape(OverlayTokens.SEG_ITEM_RADIUS_DP.dp)
            val interaction = remember(label) { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            // Segmen selebar isinya; tidak dibagi rata supaya teks tidak terpotong.
            Box(
                modifier = Modifier
                    .heightIn(min = OverlayTokens.SEG_ITEM_MIN_DP.dp)
                    .overlayPress(interaction)
                    .overlayFocusRing(shape)
                    .clip(shape)
                    .background(
                        if (selected) {
                            Brush.verticalGradient(listOf(FishTokens.Accent, FishTokens.AccentDeep))
                        } else {
                            SolidColor(OverlayTheme.controlSurface(palette, pressed))
                        },
                        shape,
                    )
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(index) },
                    )
                    .semantics {
                        contentDescription = label
                        this.selected = selected
                        stateDescription = if (selected) "Dipilih" else "Tidak dipilih"
                    }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (selected) FishTokens.OnAccent else palette.onSurface,
                    fontSize = OverlayTokens.SEG_LABEL_SP.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun FishSlider(
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    min: Int = OverlayTokens.DELAY_MIN_MS,
    max: Int = OverlayTokens.DELAY_MAX_MS,
    step: Int = OverlayTokens.DELAY_STEP_MS,
    description: String = "Nilai",
    onCommit: (() -> Unit)? = null,
) {
    val palette = LocalOverlayPalette.current
    val density = LocalDensity.current
    val thumbPx = with(density) { OverlayTokens.SLIDER_THUMB_DP.dp.toPx() }
    val interaction = remember { MutableInteractionSource() }
    // Lambda disimpan lewat rememberUpdatedState supaya pointerInput tidak memegang nilai lama.
    val latestChange by rememberUpdatedState(onValueChange)
    val latestCommit by rememberUpdatedState(onCommit)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(OverlayTokens.SLIDER_HEIGHT_DP.dp)
            .graphicsLayer { alpha = if (enabled) 1f else OverlayTokens.DISABLED_ALPHA }
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = value.toFloat(),
                    range = min.toFloat()..max.toFloat(),
                    steps = (((max - min) / step) - 1).coerceAtLeast(0),
                )
            }
            .pointerInput(min, max, step, enabled) {
                if (!enabled) return@pointerInput
                fun emit(x: Float) = latestChange(
                    OverlayMath.sliderValue(x, size.width.toFloat(), min, max, step, thumbPx),
                )
                detectDragGestures(
                    onDragStart = { emit(it.x) },
                    onDrag = { change, _ ->
                        change.consume()
                        emit(change.position.x)
                    },
                    onDragEnd = { latestCommit?.invoke() },
                    onDragCancel = { latestCommit?.invoke() },
                )
            }
            .pointerInput(min, max, step, enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    latestChange(
                        OverlayMath.sliderValue(offset.x, size.width.toFloat(), min, max, step, thumbPx),
                    )
                    latestCommit?.invoke()
                }
            },
    ) {
        val cy = size.height / 2f
        val trackPx = OverlayTokens.SLIDER_TRACK_DP.dp.toPx()
        val borderPx = OverlayTokens.SLIDER_BORDER_DP.dp.toPx()
        val ringPx = OverlayTokens.SLIDER_RING_DP.dp.toPx()
        val thumbCenter = OverlayMetrics.sliderThumbCenterPx(size.width, thumbPx, value, min, max)
        val trackRadius = CornerRadius(trackPx / 2f, trackPx / 2f)
        val trackLeft = thumbPx / 2f
        val trackRight = size.width - thumbPx / 2f

        drawRoundRect(
            brush = FauxGlass.borderBrush(palette.outline),
            topLeft = Offset(trackLeft - borderPx, cy - trackPx / 2f - borderPx),
            size = Size(trackRight - trackLeft + borderPx * 2f, trackPx + borderPx * 2f),
            cornerRadius = trackRadius,
        )
        drawRoundRect(
            brush = Brush.verticalGradient(
                listOf(
                    FauxGlass.topColor(OverlayTheme.controlSurface(palette), 0.92f),
                    FauxGlass.bottomColor(OverlayTheme.controlSurface(palette), 0.92f),
                ),
            ),
            topLeft = Offset(trackLeft, cy - trackPx / 2f),
            size = Size(trackRight - trackLeft, trackPx),
            cornerRadius = trackRadius,
        )
        drawRoundRect(
            color = FishTokens.Accent,
            topLeft = Offset(trackLeft, cy - trackPx / 2f),
            size = Size((thumbCenter - trackLeft).coerceAtLeast(0f), trackPx),
            cornerRadius = trackRadius,
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.98f), Color.White.copy(alpha = 0.78f)),
                center = Offset(thumbCenter - thumbPx * 0.18f, cy - thumbPx * 0.18f),
                radius = thumbPx * 0.72f,
            ),
            radius = thumbPx / 2f,
            center = Offset(thumbCenter, cy),
        )
        drawCircle(
            color = palette.outline,
            radius = thumbPx / 2f - ringPx / 2f,
            center = Offset(thumbCenter, cy),
            style = Stroke(ringPx),
        )
    }
}

@Composable
fun SettingRow(
    label: String,
    detail: String?,
    modifier: Modifier = Modifier,
    detailColor: Color? = null,
    control: @Composable () -> Unit,
) {
    val palette = LocalOverlayPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = OverlayTokens.SETTING_ROW_MIN_DP.dp)
            .clip(RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp))
            .background(palette.surface2, RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp))
            .border(
                OverlayTokens.TILE_BORDER_DP.dp,
                palette.outline,
                RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp),
            )
            .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                color = palette.onSurface,
                fontSize = OverlayTokens.SETTING_LABEL_SP.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            if (detail != null) {
                Text(
                    text = detail,
                    color = detailColor ?: palette.onSurface2,
                    fontSize = OverlayTokens.SETTING_DETAIL_SP.sp,
                    maxLines = 2,
                )
            }
        }
        control()
    }
}

@Composable
fun ValueChip(text: String, modifier: Modifier = Modifier) {
    val palette = LocalOverlayPalette.current
    Text(
        text = text,
        color = palette.onSurface,
        fontSize = 12.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = modifier
            .background(palette.surface, RoundedCornerShape(99.dp))
            .border(OverlayTokens.PANEL_BORDER_DP.dp, palette.outline, RoundedCornerShape(99.dp))
            .padding(horizontal = 12.dp, vertical = 2.dp),
    )
}

@Composable
fun StepButton(icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
    val palette = LocalOverlayPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .size(OverlayTokens.TOUCH_TARGET_DP.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(OverlayTokens.SLIDER_STEP_BUTTON_DP.dp)
                .shadow(1.dp, CircleShape)
                .background(
                    OverlayTheme.controlSurface(palette, pressed && enabled),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = palette.onSurface.copy(
                    alpha = if (enabled) 1f else OverlayTokens.CONTROL_ICON_DISABLED_ALPHA,
                ),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

fun formatDelay(value: Int): String = "${value} ms"

fun formatVibrateDuration(ms: Int): String {
    val tenths = (ms / 100).coerceAtLeast(0)
    val whole = tenths / 10
    val fraction = tenths % 10
    return if (fraction == 0) "$whole detik" else "$whole,$fraction detik"
}

fun valueFraction(value: Int, min: Int, max: Int): Float =
    ((value - min).toFloat() / (max - min)).coerceIn(0f, 1f)

fun snapPercent(value: Int, min: Int, max: Int): Int =
    (valueFraction(value, min, max) * 100).roundToInt()
