package com.fishbot.overlay

import android.os.SystemClock
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fishbot.R
import kotlin.math.min
import kotlin.math.roundToInt

private val EditorEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val EditorCardShape = RoundedCornerShape(14.dp)
private val EditorButtonShape = RoundedCornerShape(18.dp)
private val PreviewToolbarButtonShape = RoundedCornerShape(
    OverlayTokens.PREVIEW_TOOLBAR_BUTTON_RADIUS_DP.dp,
)
private val PreviewToolbarHeight = (
    OverlayTokens.PREVIEW_TOOLBAR_BUTTON_HEIGHT_DP +
        2 * OverlayTokens.PREVIEW_TOOLBAR_PADDING_DP
    ).dp
private val PreviewToolbarTouchInset = (
    (OverlayTokens.TOUCH_TARGET_DP -
        OverlayTokens.PREVIEW_TOOLBAR_BUTTON_HEIGHT_DP -
        2 * OverlayTokens.PREVIEW_TOOLBAR_PADDING_DP) / 2
    ).dp

private fun Modifier.editorE2Shadow(shape: Shape): Modifier = shadow(
    elevation = OverlayTokens.SHADOW_E2_ELEVATION_DP.dp,
    shape = shape,
    clip = false,
    ambientColor = OverlayTheme.ShadowE2,
    spotColor = OverlayTheme.ShadowE2,
)

private enum class EditorTab(val label: String, val icon: Int) {
    ISI("Isi", R.drawable.ic_grid4),
    TIMER("Timer", R.drawable.ic_hist),
    STATISTIK("Statistik", R.drawable.ic_fish),
    BENTUK("Bentuk", R.drawable.ic_pill),
    TAMPILAN("Tampilan", R.drawable.ic_sun),
}

private enum class PreviewMode(val label: String) {
    OFF("Mati"),
    RUN("Jalan"),
    ERROR("Error"),
    FULL("Tas penuh"),
}

@Composable
fun PillEditor(
    initial: PillConfig,
    pillSize: PillSize,
    presets: List<PillPreset>,
    blurActive: Boolean = true,
    onConfigChange: (PillConfig) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalOverlayPalette.current
    var history by remember { mutableStateOf(PillEditHistory(initial.normalized())) }
    var tab by remember { mutableStateOf(EditorTab.ISI) }
    var previewMode by remember { mutableStateOf(PreviewMode.RUN) }

    fun applyChange(next: PillConfig, coalesce: Boolean) {
        val normalized = next.normalized()
        val now = SystemClock.uptimeMillis()
        val updated = history.change(normalized, coalesce, now)
        if (updated != history) {
            history = updated
            onConfigChange(updated.current)
        }
    }

    fun undo() {
        val updated = history.undo(SystemClock.uptimeMillis())
        if (updated != history) {
            history = updated
            onConfigChange(updated.current)
        }
    }

    fun redo() {
        val updated = history.redo(SystemClock.uptimeMillis())
        if (updated != history) {
            history = updated
            onConfigChange(updated.current)
        }
    }

    fun resetEditor() {
        applyChange(PillConfig(), coalesce = false)
    }

    val body: @Composable (Modifier) -> Unit = { modifier ->
        EditorContent(
            modifier = modifier,
            config = history.current,
            canUndo = history.canUndo,
            canRedo = history.canRedo,
            pillSize = pillSize,
            tab = tab,
            previewMode = previewMode,
            presets = presets,
            onTab = { tab = it },
            onPreviewMode = { previewMode = it },
            onChange = { next, coalesce -> applyChange(next, coalesce) },
            onUndo = { undo() },
            onRedo = { redo() },
            onReset = { resetEditor() },
            onPreset = { preset ->
                applyChange(preset.applyTo(history.current), coalesce = false)
            },
            onClose = onClose,
        )
    }

    val consume = remember { MutableInteractionSource() }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .editorBackdrop(blurActive, palette)
            .clickable(
                interactionSource = consume,
                indication = null,
                onClick = {},
            ),
    ) {
        val portrait = maxWidth < maxHeight
        if (!portrait) {
            body(Modifier.fillMaxSize())
        } else {
            val landscapeWidth = maxHeight
            val landscapeHeight = maxWidth
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                body(
                    Modifier
                        .requiredSize(landscapeWidth, landscapeHeight)
                        .graphicsLayer { rotationZ = 90f },
                )
            }
        }
    }
}

/**
 * Latar editor: saat blur-behind aktif cukup scrim surface tipis di atas window
 * transparan; saat tidak tersedia, gradien air ditutup scrim lebih tebal.
 */
private fun Modifier.editorBackdrop(
    blurActive: Boolean,
    palette: OverlayPalette,
): Modifier = if (blurActive) {
    background(palette.surface.copy(alpha = OverlayTokens.EDITOR_SCRIM_BLUR_ALPHA))
} else {
    background(OverlayTheme.EditorWaterBrush)
        .background(palette.surface.copy(alpha = OverlayTokens.EDITOR_FALLBACK_SCRIM_ALPHA))
}

@Composable
private fun EditorContent(
    modifier: Modifier,
    config: PillConfig,
    canUndo: Boolean,
    canRedo: Boolean,
    pillSize: PillSize,
    tab: EditorTab,
    previewMode: PreviewMode,
    presets: List<PillPreset>,
    onTab: (EditorTab) -> Unit,
    onPreviewMode: (PreviewMode) -> Unit,
    onChange: (PillConfig, Boolean) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onReset: () -> Unit,
    onPreset: (PillPreset) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val consumeInteraction = remember { MutableInteractionSource() }
    BoxWithConstraints(
        modifier
            .clickable(
                interactionSource = consumeInteraction,
                indication = null,
                onClick = {},
            ),
    ) {
        val leftWidth = (maxWidth * 0.20f).coerceIn(120.dp, 200.dp)
        val rightWidth = (maxWidth * 0.38f).coerceIn(230.dp, 360.dp)
        Column(
            Modifier
                .fillMaxSize()
                .padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            EditorHeader(
                canUndo = canUndo,
                canRedo = canRedo,
                onBack = onClose,
                onUndo = onUndo,
                onRedo = onRedo,
                onReset = onReset,
            )
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .heightIn(min = 160.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                EditorTabList(
                    selected = tab,
                    onSelect = onTab,
                    modifier = Modifier
                        .width(leftWidth)
                        .fillMaxHeight(),
                )
                EditorPreview(
                    config = config,
                    pillSize = pillSize,
                    mode = previewMode,
                    onMode = onPreviewMode,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                EditorSettings(
                    config = config,
                    tab = tab,
                    onChange = onChange,
                    modifier = Modifier
                        .width(rightWidth)
                        .fillMaxHeight(),
                )
            }
            EditorPresetStrip(
                presets = presets,
                onPreset = onPreset,
            )
        }
    }
}

@Composable
private fun EditorHeader(
    canUndo: Boolean,
    canRedo: Boolean,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onReset: () -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val shape = EditorCardShape
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.surface, shape)
            .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EditorIconButton(
            icon = R.drawable.ic_arrow_left,
            description = "Kembali",
            enabled = true,
            onClick = onBack,
        )
        Text(
            "Editor pil",
            color = palette.onSurface,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(start = 4.dp),
        )
        Spacer(Modifier.weight(1f))
        EditorIconButton(
            icon = R.drawable.ic_undo,
            description = "Urungkan",
            enabled = canUndo,
            onClick = onUndo,
        )
        EditorIconButton(
            icon = R.drawable.ic_redo,
            description = "Ulangi",
            enabled = canRedo,
            onClick = onRedo,
        )
        EditorIconButton(
            icon = R.drawable.ic_reset,
            description = "Atur ulang editor",
            enabled = true,
            onClick = onReset,
        )
    }
}

@Composable
private fun rememberPressScale(
    interaction: MutableInteractionSource,
    pressedScale: Float,
): Float {
    val motion = LocalOverlayMotion.current
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = tween(
            durationMillis = if (motion) OverlayTokens.DURATION_FAST_MS else 0,
            easing = EditorEase,
        ),
        label = "editor-press-scale",
    )
    return scale
}

@Composable
private fun EditorIconButton(
    icon: Int,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    visualSize: Dp = 32.dp,
    raised: Boolean = false,
) {
    val palette = LocalOverlayPalette.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, OverlayTokens.PRESS_SCALE)
    val pressed by interaction.collectIsPressedAsState()
    val activePress = pressed && enabled
    val background = when {
        raised -> OverlayTheme.controlSurface(palette, activePress)
        activePress -> OverlayTheme.controlSurface(palette, pressed = true)
        else -> palette.surface2
    }
    Box(
        Modifier
            .size(OverlayTokens.TOUCH_TARGET_DP.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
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
                .size(visualSize)
                .clip(CircleShape)
                .background(background, CircleShape)
                .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, CircleShape),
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

@Composable
private fun EditorTabList(
    selected: EditorTab,
    onSelect: (EditorTab) -> Unit,
    modifier: Modifier,
) {
    val palette = LocalOverlayPalette.current
    val motion = LocalOverlayMotion.current
    val shape = EditorCardShape
    val scroll = rememberScrollState()
    val canScrollMore by remember { derivedStateOf { scroll.canScrollForward } }
    val fadeAlpha by animateFloatAsState(
        targetValue = if (canScrollMore) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (motion) OverlayTokens.DURATION_BASE_MS else 0,
            easing = EditorEase,
        ),
        label = "tab-list-fade",
    )
    Box(
        modifier
            .clip(shape)
            .background(palette.surface, shape)
            .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(OverlayTokens.SPACE_1_DP.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            EditorTab.entries.forEach { entry ->
                val active = entry == selected
                val interaction = remember(entry) { MutableInteractionSource() }
                val scale = rememberPressScale(interaction, 0.97f)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(OverlayTokens.TOUCH_TARGET_DP.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(EditorButtonShape)
                        .background(
                            if (active) palette.accent else palette.surface2,
                            EditorButtonShape,
                        )
                        .border(
                            OverlayTokens.TILE_BORDER_DP.dp,
                            palette.outline,
                            EditorButtonShape,
                        )
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Tab,
                            onClick = { onSelect(entry) },
                        )
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(entry.icon),
                        contentDescription = null,
                        tint = if (active) palette.onAccent else palette.onSurface2,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        entry.label,
                        color = if (active) palette.onAccent else palette.onSurface2,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                    )
                }
            }
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(16.dp)
                .graphicsLayer { alpha = fadeAlpha }
                .background(
                    Brush.verticalGradient(
                        listOf(palette.surface.copy(alpha = 0f), palette.surface),
                    ),
                ),
        )
    }
}

@Composable
private fun EditorPreview(
    config: PillConfig,
    pillSize: PillSize,
    mode: PreviewMode,
    onMode: (PreviewMode) -> Unit,
    modifier: Modifier,
) {
    val live = mode != PreviewMode.OFF
    val previewState = PillRenderState(
        running = mode == PreviewMode.RUN,
        bagFull = mode == PreviewMode.FULL,
        errorText = if (mode == PreviewMode.ERROR) "Capture terputus" else null,
        stageLabel = "Menunggu",
        activeMs = if (live) 3_725_000L else 0L,
        fish = 24,
        casts = 31,
        bigBite = 3,
        menuOpen = false,
        config = config,
        size = pillSize,
    )
    BoxWithConstraints(modifier) {
        val previewAreaHeight = (
            maxHeight - PreviewToolbarHeight - OverlayTokens.PREVIEW_TOOLBAR_AREA_GAP_DP.dp
            ).coerceAtLeast(1.dp)
        AutoScaledPill(
            previewState = previewState,
            modifier = Modifier
                .fillMaxWidth()
                .height(previewAreaHeight)
                .padding(horizontal = 8.dp),
        )
        PreviewModeBar(
            mode = mode,
            onMode = onMode,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    start = 4.dp,
                    end = 4.dp,
                    bottom = (
                        OverlayTokens.PREVIEW_TOOLBAR_BOTTOM_DP -
                            PreviewToolbarTouchInset.value.roundToInt()
                        ).coerceAtLeast(0).dp,
                ),
        )
    }
}

@Composable
private fun AutoScaledPill(
    previewState: PillRenderState,
    modifier: Modifier = Modifier,
) {
    SubcomposeLayout(modifier.fillMaxSize()) { constraints ->
        val placeables = subcompose("preview-pill") {
            PillView(
                state = previewState,
                onToggleBot = {},
                onOpenMenu = {},
            )
        }
        val placeable = placeables.first().measure(Constraints())
        val maxW = constraints.maxWidth.coerceAtLeast(1)
        val maxH = constraints.maxHeight.coerceAtLeast(1)
        val pillW = placeable.width.coerceAtLeast(1)
        val pillH = placeable.height.coerceAtLeast(1)
        val scale = min(1f, min(maxW.toFloat() / pillW, maxH.toFloat() / pillH))
        val scaledW = (pillW * scale).roundToInt()
        val scaledH = (pillH * scale).roundToInt()
        layout(maxW, maxH) {
            placeable.placeWithLayer((maxW - scaledW) / 2, (maxH - scaledH) / 2) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }
}

@Composable
private fun PreviewModeBar(
    mode: PreviewMode,
    onMode: (PreviewMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOverlayPalette.current
    val container = EditorCardShape
    Box(
        modifier = modifier.height(OverlayTokens.TOUCH_TARGET_DP.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .matchParentSize()
                .padding(vertical = PreviewToolbarTouchInset)
                .editorE2Shadow(container)
                .clip(container)
                .background(palette.surface2, container)
                .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, container),
        )
        Row(
            Modifier
                .height(OverlayTokens.TOUCH_TARGET_DP.dp)
                .padding(horizontal = OverlayTokens.PREVIEW_TOOLBAR_PADDING_DP.dp),
            horizontalArrangement = Arrangement.spacedBy(OverlayTokens.SPACE_1_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PreviewMode.entries.forEach { item ->
                val active = item == mode
                val interaction = remember(item) { MutableInteractionSource() }
                val scale = rememberPressScale(interaction, OverlayTokens.PRESS_SCALE)
                Box(
                    Modifier
                        .height(OverlayTokens.TOUCH_TARGET_DP.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Tab,
                            onClick = { onMode(item) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .height(
                                OverlayTokens.PREVIEW_TOOLBAR_BUTTON_HEIGHT_DP.dp,
                            )
                            .clip(PreviewToolbarButtonShape)
                            .background(
                                if (active) {
                                    SolidColor(palette.accent)
                                } else {
                                    SolidColor(palette.surface2)
                                },
                                PreviewToolbarButtonShape,
                            )
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            item.label,
                            color = if (active) palette.onAccent else palette.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorSettings(
    config: PillConfig,
    tab: EditorTab,
    onChange: (PillConfig, Boolean) -> Unit,
    modifier: Modifier,
) {
    val palette = LocalOverlayPalette.current
    val shape = EditorCardShape
    Column(
        modifier
            .clip(shape)
            .background(palette.surface, shape)
            .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (tab) {
            EditorTab.ISI -> ContentSection(config, onChange)
            EditorTab.TIMER -> TimerSection(config, onChange)
            EditorTab.STATISTIK -> StatSection(config, onChange)
            EditorTab.BENTUK -> ShapeSection(config, onChange)
            EditorTab.TAMPILAN -> AppearanceSection(config, onChange)
        }
    }
}

@Composable
private fun ContentSection(
    config: PillConfig,
    onChange: (PillConfig, Boolean) -> Unit,
) {
    EditorCaption("Urutan dan isi")
    config.order.forEachIndexed { index, slot ->
        val title = when (slot) {
            PillSlot.BOT -> "Tombol bot"
            PillSlot.INFO -> "Timer dan tahap"
            PillSlot.STAT -> "Statistik"
            PillSlot.MENU -> "Tombol menu"
        }
        val detail = when (slot) {
            PillSlot.BOT -> "Mulai dan hentikan bot"
            PillSlot.INFO -> "Waktu dan status bot"
            PillSlot.STAT -> "Hitungan sesi capture"
            PillSlot.MENU -> "Selalu tampil"
        }
        OrderRow(
            title = title,
            detail = detail,
            canMoveUp = index > 0,
            canMoveDown = index < config.order.lastIndex,
            onMoveUp = { onChange(config.movedSlot(index, -1), false) },
            onMoveDown = { onChange(config.movedSlot(index, 1), false) },
            showSwitch = slot == PillSlot.BOT || slot == PillSlot.STAT,
            switchChecked = when (slot) {
                PillSlot.BOT -> config.showBot
                PillSlot.STAT -> config.showStats
                else -> false
            },
            onSwitch = { value ->
                when (slot) {
                    PillSlot.BOT -> onChange(config.copy(showBot = value), false)
                    PillSlot.STAT -> onChange(config.copy(showStats = value), false)
                    else -> Unit
                }
            },
        )
    }
    EditorNote("Tombol menu selalu tampil di pil. Atur urutan dengan tombol naik dan turun.")
}

@Composable
private fun OrderRow(
    title: String,
    detail: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    showSwitch: Boolean,
    switchChecked: Boolean,
    onSwitch: (Boolean) -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val shape = EditorCardShape
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.surface2, shape)
            .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column {
            Text(
                title,
                color = palette.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                detail,
                color = palette.onSurface2,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EditorIconButton(
                icon = R.drawable.ic_up,
                description = "Naikkan $title",
                enabled = canMoveUp,
                onClick = onMoveUp,
                visualSize = OverlayTokens.TOUCH_TARGET_DP.dp,
                raised = true,
            )
            EditorIconButton(
                icon = R.drawable.ic_dn,
                description = "Turunkan $title",
                enabled = canMoveDown,
                onClick = onMoveDown,
                visualSize = OverlayTokens.TOUCH_TARGET_DP.dp,
                raised = true,
            )
            Spacer(Modifier.weight(1f))
            if (showSwitch) {
                FishSwitch(
                    checked = switchChecked,
                    onCheckedChange = onSwitch,
                    description = title,
                )
            } else {
                Spacer(Modifier.width(OverlayTokens.SWITCH_TOUCH_WIDTH_DP.dp))
            }
        }
    }
}

@Composable
private fun TimerSection(
    config: PillConfig,
    onChange: (PillConfig, Boolean) -> Unit,
) {
    EditorCaption("Timer")
    EditorSwitchRow(
        label = "Tampilkan timer",
        detail = null,
    ) {
        FishSwitch(
            checked = config.showTimer,
            onCheckedChange = { onChange(config.copy(showTimer = it), false) },
            description = "Tampilkan timer",
        )
    }
    EditorSwitchRow(
        label = "Tampilkan tahap bot",
        detail = "Teks tahap di bawah timer",
    ) {
        FishSwitch(
            checked = config.showStage,
            onCheckedChange = { onChange(config.copy(showStage = it), false) },
            description = "Tampilkan tahap bot",
        )
    }
    EditorCaption("Hitung timer")
    EditorSegmented(
        options = listOf("Per on/off", "Per sesi"),
        selectedIndex = config.timerMode.ordinal,
        onSelect = { onChange(config.copy(timerMode = PillTimerMode.entries[it]), false) },
    )
    EditorNote(
        if (config.timerMode == PillTimerMode.PER_SESSION) {
            "Waktu jalan bot dijumlahkan selama sesi capture. Reset saat capture berhenti."
        } else {
            "Timer mulai dari 0 setiap bot dinyalakan."
        },
    )
    EditorCaption("Format timer")
    EditorSegmented(
        options = listOf("0:00:00", "00:00", "1j 05m 09d"),
        selectedIndex = config.timerFormat.ordinal,
        onSelect = { onChange(config.copy(timerFormat = PillTimerFormat.entries[it]), false) },
    )
}

@Composable
private fun StatSection(
    config: PillConfig,
    onChange: (PillConfig, Boolean) -> Unit,
) {
    EditorCaption("Chip statistik")
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        StatToggle(
            label = "Ikan",
            checked = config.statFish,
            onChange = { onChange(config.copy(statFish = it), false) },
            modifier = Modifier.weight(1f),
        )
        StatToggle(
            label = "Lemparan",
            checked = config.statCast,
            onChange = { onChange(config.copy(statCast = it), false) },
            modifier = Modifier.weight(1f),
        )
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        StatToggle(
            label = "Big bite",
            checked = config.statBigBite,
            onChange = { onChange(config.copy(statBigBite = it), false) },
            modifier = Modifier.weight(1f),
        )
        StatToggle(
            label = "Ikan/jam",
            checked = config.statRate,
            onChange = { onChange(config.copy(statRate = it), false) },
            modifier = Modifier.weight(1f),
        )
    }
    EditorNote("Chip statistik tampil saat bot jalan, error, atau tas penuh.")
}

@Composable
private fun StatToggle(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val palette = LocalOverlayPalette.current
    val shape = EditorButtonShape
    val interaction = remember(label) { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, OverlayTokens.PRESS_SCALE)
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier = modifier
            .heightIn(min = OverlayTokens.TOUCH_TARGET_DP.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                SolidColor(
                    if (checked) palette.accent else OverlayTheme.controlSurface(palette, pressed),
                ),
                shape,
            )
            .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Checkbox,
                onClick = { onChange(!checked) },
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
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = palette.onAccent,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            label,
            color = if (checked) palette.onAccent else palette.onSurface,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun EditorSwitchRow(
    label: String,
    detail: String?,
    control: @Composable () -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val shape = EditorCardShape
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(palette.surface2, shape)
            .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                color = palette.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            if (detail != null) {
                Text(
                    text = detail,
                    color = palette.onSurface2,
                    fontSize = 11.sp,
                    maxLines = 2,
                )
            }
        }
        control()
    }
}

@Composable
private fun EditorValueChip(text: String, modifier: Modifier = Modifier) {
    val palette = LocalOverlayPalette.current
    Text(
        text = text,
        color = palette.onSurface,
        fontSize = 12.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = modifier
            .background(OverlayTheme.controlSurface(palette), EditorCardShape)
            .border(OverlayTokens.PANEL_BORDER_DP.dp, palette.outline, EditorCardShape)
            .padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

@Composable
private fun ShapeSection(
    config: PillConfig,
    onChange: (PillConfig, Boolean) -> Unit,
) {
    EditorCaption("Bentuk pil")
    EditorSliderRow(
        label = "Lengkung pil",
        value = config.pillRadius,
        min = 0,
        max = 100,
        step = 5,
        display = "${config.pillRadius}%",
        onChange = { onChange(config.copy(pillRadius = it), true) },
    )
    EditorSliderRow(
        label = "Lengkung tombol",
        value = config.buttonRadius,
        min = 0,
        max = 100,
        step = 5,
        display = "${config.buttonRadius}%",
        onChange = { onChange(config.copy(buttonRadius = it), true) },
    )
    EditorNote("Lengkung 100% membuat pil dan tombol bulat penuh.")
}

@Composable
private fun AppearanceSection(
    config: PillConfig,
    onChange: (PillConfig, Boolean) -> Unit,
) {
    EditorCaption("Tampilan")
    EditorSliderRow(
        label = "Opacity pil",
        value = config.opacity,
        min = 30,
        max = 100,
        step = 5,
        display = "${config.opacity}%",
        onChange = { onChange(config.copy(opacity = it), true) },
    )
    EditorSliderRow(
        label = "Ukuran font pil",
        value = config.fontScale,
        min = 70,
        max = 140,
        step = 5,
        display = "${config.fontScale}%",
        onChange = { onChange(config.copy(fontScale = it), true) },
    )
    EditorNullableSliderRow(
        label = "Bayangan",
        value = config.shadow,
        defaultValue = 100,
        min = 0,
        max = 100,
        step = 5,
        unit = "%",
        onChange = { value -> onChange(config.copy(shadow = value), true) },
    )
    EditorNullableSliderRow(
        label = "Garis tepi",
        value = config.borderDp,
        defaultValue = 3,
        min = 0,
        max = 6,
        step = 1,
        unit = "dp",
        onChange = { value -> onChange(config.copy(borderDp = value), true) },
    )
    EditorSliderRow(
        label = "Blur kaca",
        value = config.blurDp,
        min = 0,
        max = 24,
        step = 1,
        display = "${config.blurDp} dp",
        onChange = { onChange(config.copy(blurDp = it), true) },
    )
    EditorSwitchRow(
        label = "Pil vertikal",
        detail = "Isi tersusun ke bawah",
    ) {
        FishSwitch(
            checked = config.vertical,
            onCheckedChange = { onChange(config.copy(vertical = it), false) },
            description = "Pil vertikal",
        )
    }
    EditorNote("Otomatis, getar, dan bunyi diatur di halaman Fitur.")
}

@Composable
private fun EditorCaption(text: String) {
    val palette = LocalOverlayPalette.current
    Text(
        text,
        color = palette.onSurface2,
        fontSize = 14.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
}

@Composable
private fun EditorNote(text: String) {
    val palette = LocalOverlayPalette.current
    Text(
        text,
        color = palette.onSurface2,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun EditorSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOverlayPalette.current
    val container = EditorCardShape
    val longLabels = options.any { it.length > 6 }
    Row(
        modifier
            .fillMaxWidth()
            .clip(container)
            .background(palette.surface2, container)
            .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, container)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val shape = EditorButtonShape
            val interaction = remember(label) { MutableInteractionSource() }
            val scale = rememberPressScale(interaction, OverlayTokens.PRESS_SCALE)
            val pressed by interaction.collectIsPressedAsState()
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = OverlayTokens.TOUCH_TARGET_DP.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(shape)
                    .background(
                        SolidColor(
                            if (selected) {
                                palette.accent
                            } else {
                                OverlayTheme.controlSurface(palette, pressed)
                            },
                        ),
                        shape,
                    )
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(index) },
                    )
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (selected) palette.onAccent else palette.onSurface,
                    fontSize = if (longLabels) 10.5.sp else 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun EditorSliderRow(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    step: Int,
    display: String,
    enabled: Boolean = true,
    onChange: (Int) -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val shape = EditorCardShape
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.surface2, shape)
            .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                color = if (enabled) palette.onSurface else palette.onSurface2,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f),
            )
            EditorValueChip(
                text = display,
                modifier = Modifier.graphicsLayer {
                    alpha = if (enabled) 1f else OverlayTokens.DISABLED_ALPHA
                },
            )
        }
        Spacer(Modifier.height(OverlayTokens.SLIDER_LABEL_GAP_DP.dp))
        FishSlider(
            value = value,
            onValueChange = onChange,
            enabled = enabled,
            min = min,
            max = max,
            step = step,
            description = label,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun EditorNullableSliderRow(
    label: String,
    value: Int?,
    defaultValue: Int,
    min: Int,
    max: Int,
    step: Int,
    unit: String,
    onChange: (Int?) -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val shape = EditorCardShape
    val shown = value ?: defaultValue
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.surface2, shape)
            .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                color = palette.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f),
            )
            if (value != null) {
                ThemeDefaultButton(onClick = { onChange(null) })
            }
            EditorValueChip(if (value == null) "Tema" else "$value$unit")
        }
        Spacer(Modifier.height(OverlayTokens.SLIDER_LABEL_GAP_DP.dp))
        FishSlider(
            value = shown,
            onValueChange = { onChange(it) },
            min = min,
            max = max,
            step = step,
            description = label,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            if (value == null) "Ikut tema" else "Aktif",
            color = palette.onSurface2,
            fontSize = 10.5.sp,
        )
    }
}

@Composable
private fun ThemeDefaultButton(onClick: () -> Unit) {
    val palette = LocalOverlayPalette.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, OverlayTokens.PRESS_SCALE)
    val pressed by interaction.collectIsPressedAsState()
    Box(
        Modifier
            .size(OverlayTokens.TOUCH_TARGET_DP.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = "Ikut tema" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "Tema",
            color = palette.onSurface,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier
                .clip(EditorButtonShape)
                .background(OverlayTheme.controlSurface(palette, pressed), EditorButtonShape)
                .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, EditorButtonShape)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun EditorPresetStrip(
    presets: List<PillPreset>,
    onPreset: (PillPreset) -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val motion = LocalOverlayMotion.current
    val shape = EditorCardShape
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp, max = 72.dp)
            .clip(shape)
            .background(palette.surface, shape)
            .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Preset",
            color = palette.onSurface2,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Spacer(Modifier.width(8.dp))
        if (presets.isEmpty()) {
            Text(
                "Preset belum tersedia",
                color = palette.onSurface2,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f),
            )
        } else {
            val listState = rememberLazyListState()
            val snapBehavior = rememberSnapFlingBehavior(listState)
            val canScrollBack by remember {
                derivedStateOf { listState.canScrollBackward }
            }
            val canScrollForward by remember {
                derivedStateOf { listState.canScrollForward }
            }
            val leftFade by animateFloatAsState(
                targetValue = if (canScrollBack) 1f else 0f,
                animationSpec = tween(
                    durationMillis = if (motion) OverlayTokens.DURATION_BASE_MS else 0,
                    easing = EditorEase,
                ),
                label = "preset-fade-left",
            )
            val rightFade by animateFloatAsState(
                targetValue = if (canScrollForward) 1f else 0f,
                animationSpec = tween(
                    durationMillis = if (motion) OverlayTokens.DURATION_BASE_MS else 0,
                    easing = EditorEase,
                ),
                label = "preset-fade-right",
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(48.dp),
            ) {
                LazyRow(
                    state = listState,
                    flingBehavior = snapBehavior,
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items(presets, key = { it.name }) { preset ->
                        PresetTile(preset = preset, onPreset = onPreset)
                    }
                }
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .width(24.dp)
                        .fillMaxHeight()
                        .graphicsLayer { alpha = leftFade }
                        .background(
                            Brush.horizontalGradient(
                                listOf(palette.surface, palette.surface.copy(alpha = 0f)),
                            ),
                        ),
                )
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .width(24.dp)
                        .fillMaxHeight()
                        .graphicsLayer { alpha = rightFade }
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    palette.surface.copy(alpha = 0f),
                                    palette.surface,
                                ),
                            ),
                        ),
                )
            }
        }
    }
}

@Composable
private fun PresetTile(
    preset: PillPreset,
    onPreset: (PillPreset) -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val itemShape = EditorButtonShape
    val interaction = remember(preset.name) { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.97f)
    Row(
        Modifier
            .heightIn(min = OverlayTokens.TOUCH_TARGET_DP.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(itemShape)
            .background(palette.surface2, itemShape)
            .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, itemShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = { onPreset(preset) },
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(preset.icon),
            contentDescription = null,
            tint = palette.onSurface,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            preset.name,
            color = palette.onSurface,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}
