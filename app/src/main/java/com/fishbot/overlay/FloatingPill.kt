package com.fishbot.overlay

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fishbot.R

/**
 * Semua data yang dibutuhkan pil untuk menggambar dirinya. Dipakai pil asli
 * (lewat [FloatingPill]) dan pratinjau editor supaya keduanya identik.
 */
data class PillRenderState(
    val running: Boolean = false,
    val bagFull: Boolean = false,
    val errorText: String? = null,
    val stageLabel: String = "Menunggu",
    val activeMs: Long = 0L,
    val remainingMs: Long? = null,
    val fish: Int = 0,
    val casts: Int = 0,
    val bigBite: Int = 0,
    val menuOpen: Boolean = false,
    val config: PillConfig = PillConfig(),
    val size: PillSize = PillSize.SEDANG,
    val liquidGlass: Boolean = true,
)

@Composable
fun FloatingPill(
    ui: OverlayUi,
    onToggleBot: () -> Unit,
    onOpenMenu: () -> Unit,
) {
    val config = ui.pillConfig
    val activeMs = if (config.timerMode == PillTimerMode.PER_SESSION) {
        ui.elapsedMs
    } else {
        ui.onOffElapsedMs
    }
    PillView(
        state = PillRenderState(
            running = ui.botRunning,
            bagFull = ui.bagFull,
            errorText = ui.errorText,
            stageLabel = ui.stageLabel,
            activeMs = activeMs,
            remainingMs = ui.countdownRemainingMs,
            fish = ui.fishCount,
            casts = ui.casts,
            bigBite = ui.bigBiteCount,
            menuOpen = ui.menuOpen,
            config = config,
            size = ui.settings.pillSize,
            liquidGlass = ui.liquidGlassActive,
        ),
        onToggleBot = onToggleBot,
        onOpenMenu = onOpenMenu,
    )
}

@Composable
fun PillView(
    state: PillRenderState,
    onToggleBot: () -> Unit,
    onOpenMenu: () -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val pill = state.size
    val config = state.config
    val outerHeight = pill.heightDp
    val motion = LocalOverlayMotion.current
    val errorText = PillStyles.shortError(state.errorText)
    val status = PillStyles.of(state.bagFull, errorText != null, state.running)
    val style = PillStyles.style(status, palette)
    val full = status == PillStatus.FULL
    val running = state.running && !full && errorText == null
    val live = state.running || full || errorText != null
    val hasError = errorText != null

    val pulse = if (running && motion) {
        val transition = rememberInfiniteTransition(label = "pill-pulse")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                tween(900, easing = LinearEasing),
                RepeatMode.Reverse,
            ),
            label = "pill-pulse-value",
        ).value
    } else {
        0f
    }
    val bagPhase = if (full && motion) {
        val transition = rememberInfiniteTransition(label = "bag-blink")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                tween(OverlayTokens.BAG_BLINK_MS, easing = LinearEasing),
                RepeatMode.Restart,
            ),
            label = "bag-phase",
        ).value
    } else {
        0f
    }
    val blinkAlpha = if (full) BagBlink.alpha(bagPhase, motion) else 1f
    val ringAlpha = if (full) BagBlink.ringAlpha(bagPhase, motion) else 0f
    val ringExpandDp = if (full) BagBlink.ringExpandDp(bagPhase, motion) else 0f

    val pillRadiusDp = (outerHeight / 2f) * (config.pillRadius.coerceIn(0, 100) / 100f)
    val buttonRadiusDp = (pill.buttonDp / 2f) * (config.buttonRadius.coerceIn(0, 100) / 100f)
    val shape = RoundedCornerShape(pillRadiusDp.dp)
    val buttonShape = RoundedCornerShape(buttonRadiusDp.dp)
    val glassSurfaceAlpha = PillFormatting.glassSurfaceAlpha(config.blurDp)
    val background: Brush = OverlayTheme.DangerBrush
    val borderColor = if (full) style.border else palette.outline
    val borderWidthDp = config.borderDp ?: OverlayTokens.PILL_BORDER_DP
    val contentColor = if (full) Color.White else palette.onSurface
    val secondaryColor = if (full) Color.White else palette.onSurface2
    val chipBackground = if (full) {
        Color.White.copy(alpha = OverlayTokens.BAG_CHIP_WHITE_ALPHA)
    } else {
        palette.surface2
    }
    val stageText = when {
        full -> OverlayTokens.BAG_FULL_LABEL
        hasError -> errorText ?: "Capture terputus"
        else -> PillFormatting.stageText(state.running, state.stageLabel)
    }
    val showInfo = config.showTimer || (live && (config.showStage || full || hasError))
    val showStageText = full || hasError || (state.running && config.showStage)
    val chips = if (live && config.showStats) config.selectedChips() else emptyList()
    val activeSeconds = PillFormatting.activeSeconds(state.activeMs)
    val fontScale = config.fontScale.coerceIn(70, 140) / 100f
    val shadowValue = config.shadow
    val hasShadow = shadowValue == null || shadowValue > 0
    val shadowElevationDp = if (shadowValue == null) {
        OverlayTokens.PILL_SHADOW_DP.toFloat()
    } else {
        OverlayTokens.PILL_SHADOW_DP.toFloat() * shadowValue / 100f
    }
    val shadowOffsetDp = if (shadowValue == null) {
        OverlayTokens.PILL_SHADOW_OFFSET_DP.toFloat()
    } else {
        9f * shadowValue / 100f
    }
    val shadowAlpha = if (shadowValue == null) {
        OverlayTokens.PILL_SHADOW_ALPHA
    } else {
        0.35f * shadowValue / 100f
    }
    val shadowColor = Color.Black.copy(alpha = shadowAlpha)
    val opacity = config.opacity.coerceIn(30, 100) / 100f
    val vertical = config.vertical
    val verticalInfoWidth = (outerHeight - 8).coerceAtLeast(24).dp
    val timerFontSp = pill.timerSp * fontScale * (if (vertical) 0.78f else 1f)
    val stageFontSp = pill.stageSp * fontScale * (if (vertical) 0.85f else 1f)
    val chipFontSp = (pill.stageSp + 0.5f) * fontScale

    // Padding transparan memberi ruang untuk cincin status dan cincin tas penuh.
    Box(
        Modifier
            .graphicsLayer { alpha = blinkAlpha * opacity }
            .padding(OverlayTokens.PILL_OUTER_PAD_DP.dp)
            .drawBehind {
                if (full) {
                    if (ringAlpha <= 0f) return@drawBehind
                    val expand = ringExpandDp.dp.toPx()
                    drawRoundRect(
                        color = OverlayTheme.DangerLight.copy(alpha = ringAlpha),
                        topLeft = Offset(-expand, -expand),
                        size = Size(size.width + 2 * expand, size.height + 2 * expand),
                        cornerRadius = CornerRadius(
                            pillRadiusDp.dp.toPx() + expand,
                        ),
                        style = Stroke(width = OverlayTokens.BAG_RING_STROKE_DP.dp.toPx()),
                    )
                } else if (style.ringAlpha > 0f) {
                    val stroke = OverlayTokens.PILL_RING_DP.dp.toPx()
                    val half = stroke / 2f
                    drawRoundRect(
                        color = style.ring.copy(alpha = style.ringAlpha),
                        topLeft = Offset(-half, -half),
                        size = Size(size.width + stroke, size.height + stroke),
                        cornerRadius = CornerRadius(pillRadiusDp.dp.toPx() + half),
                        style = Stroke(width = stroke),
                    )
                }
            },
    ) {
        Box {
            if (hasShadow) {
                Box(
                    Modifier
                        .matchParentSize()
                        .offset(y = shadowOffsetDp.dp)
                        .shadow(
                            elevation = shadowElevationDp.dp,
                            shape = shape,
                            clip = false,
                            ambientColor = shadowColor,
                            spotColor = shadowColor,
                        ),
                )
            }
            val sizeModifier = if (vertical) {
                Modifier.widthIn(min = outerHeight.dp)
            } else {
                Modifier.height(outerHeight.dp)
            }
            val surfaceModifier = if (full) {
                Modifier
                    .clip(shape)
                    .background(background, shape)
                    .then(
                        if (borderWidthDp > 0) {
                            Modifier.border(borderWidthDp.dp, borderColor, shape)
                        } else {
                            Modifier
                        },
                    )
            } else if (state.liquidGlass) {
                // Kaca faux: semi-opak + gradien + grain + border highlight,
                // tanpa blur API apa pun.
                Modifier.fauxGlass(
                    shape = shape,
                    base = palette.surface,
                    surfaceAlpha = glassSurfaceAlpha,
                    borderColor = palette.outline.copy(alpha = OverlayTokens.GLASS_BORDER_ALPHA),
                    borderWidth = borderWidthDp.dp,
                )
            } else {
                Modifier
                    .clip(shape)
                    .background(palette.surface, shape)
                    .then(
                        if (borderWidthDp > 0) {
                            Modifier.border(borderWidthDp.dp, borderColor, shape)
                        } else {
                            Modifier
                        },
                    )
            }
            val containerModifier = sizeModifier
                .then(surfaceModifier)
                .semantics { contentDescription = "Kontrol FishBot" }
            Box(
                containerModifier,
                contentAlignment = Alignment.Center,
            ) {
                if (full) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .drawBehind {
                                val highlightPx = OverlayTokens.GLASS_HIGHLIGHT_DP.dp.toPx()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color.White.copy(
                                                alpha = OverlayTokens.GLASS_HIGHLIGHT_ALPHA,
                                            ),
                                            Color.Transparent,
                                        ),
                                        startY = 0f,
                                        endY = highlightPx,
                                    ),
                                    size = Size(size.width, highlightPx),
                                )
                            },
                    )
                }
                val contentModifier = if (vertical) {
                    Modifier.padding(OverlayTokens.PILL_PADDING_DP.dp)
                } else {
                    Modifier
                        .height(outerHeight.dp)
                        .padding(OverlayTokens.PILL_PADDING_DP.dp)
                }
                val contentFor: @Composable (PillSlot) -> Unit = { slot ->
                    when (slot) {
                        PillSlot.BOT -> {
                            if (config.showBot) {
                                val playBackground: Brush = when {
                                    full -> SolidColor(
                                        Color.White.copy(alpha = OverlayTokens.BAG_CHIP_WHITE_ALPHA),
                                    )
                                    running -> Brush.verticalGradient(
                                        listOf(palette.accent, palette.accentDeep),
                                    )
                                    else -> SolidColor(palette.surface2)
                                }
                                val playTint = when {
                                    full -> Color.White
                                    running -> palette.onAccent
                                    else -> palette.onSurface
                                }
                                PillButton(
                                    visualSize = pill.buttonDp,
                                    description = if (state.running) "Hentikan bot" else "Jalankan bot",
                                    onClick = onToggleBot,
                                ) {
                                    Box(
                                        Modifier
                                            .size(pill.buttonDp.dp)
                                            .drawBehind {
                                                if (running && pulse > 0f) {
                                                    val ring =
                                                        OverlayTokens.PILL_PULSE_RING_DP.dp.toPx() * pulse
                                                    if (ring > 0f) {
                                                        val radius =
                                                            minOf(size.width, size.height) / 2f
                                                        drawCircle(
                                                            color = palette.accent.copy(
                                                                alpha =
                                                                    OverlayTokens.PILL_PULSE_RING_ALPHA,
                                                            ),
                                                            radius = radius + ring / 2f,
                                                            style = Stroke(width = ring),
                                                        )
                                                    }
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            Modifier
                                                .size(pill.buttonDp.dp)
                                                .clip(buttonShape)
                                                .background(playBackground, buttonShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                painter = painterResource(
                                                    if (state.running) {
                                                        R.drawable.ic_stop
                                                    } else {
                                                        R.drawable.ic_play
                                                    },
                                                ),
                                                contentDescription = null,
                                                tint = playTint,
                                                modifier = Modifier.size(OverlayTokens.PILL_ICON_DP.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        PillSlot.INFO -> {
                            if (showInfo) {
                                Column(
                                    modifier = if (vertical) {
                                        Modifier.widthIn(min = verticalInfoWidth)
                                    } else {
                                        Modifier
                                    },
                                    horizontalAlignment = if (vertical) {
                                        Alignment.CenterHorizontally
                                    } else {
                                        Alignment.Start
                                    },
                                ) {
                                    if (config.showTimer) {
                                        Text(
                                            text = PillFormatting.timerText(
                                                state.activeMs,
                                                config,
                                                state.remainingMs,
                                            ),
                                            style = TextStyle(
                                                color = contentColor,
                                                fontSize = timerFontSp.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                    if (showStageText) {
                                        AnimatedLabel(
                                            text = stageText,
                                            color = secondaryColor,
                                            fontSizeSp = stageFontSp,
                                            fontWeight = FontWeight.Bold,
                                            motion = motion,
                                            maxLines = if (vertical) 4 else 1,
                                            textAlign = if (vertical) {
                                                TextAlign.Center
                                            } else {
                                                TextAlign.Start
                                            },
                                            modifier = if (vertical) {
                                                Modifier.width(verticalInfoWidth)
                                            } else {
                                                Modifier
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        PillSlot.STAT -> {
                            if (chips.isNotEmpty()) {
                                if (vertical) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(
                                            OverlayTokens.PILL_STAT_GAP_DP.dp,
                                        ),
                                    ) {
                                        chips.forEach { chip ->
                                            PillStatChip(
                                                icon = chip.icon,
                                                text = PillFormatting.chipValue(
                                                    chip = chip,
                                                    fish = state.fish,
                                                    casts = state.casts,
                                                    bigBite = state.bigBite,
                                                    activeSeconds = activeSeconds,
                                                    config = config,
                                                ),
                                                heightDp = pill.chipDp,
                                                fontSizeSp = chipFontSp,
                                                contentColor = contentColor,
                                                background = chipBackground,
                                                motion = motion,
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(
                                            OverlayTokens.PILL_STAT_GAP_DP.dp,
                                        ),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        chips.forEach { chip ->
                                            PillStatChip(
                                                icon = chip.icon,
                                                text = PillFormatting.chipValue(
                                                    chip = chip,
                                                    fish = state.fish,
                                                    casts = state.casts,
                                                    bigBite = state.bigBite,
                                                    activeSeconds = activeSeconds,
                                                    config = config,
                                                ),
                                                heightDp = pill.chipDp,
                                                fontSizeSp = chipFontSp,
                                                contentColor = contentColor,
                                                background = chipBackground,
                                                motion = motion,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        PillSlot.MENU -> {
                            val menuBackground = when {
                                full -> Color.White.copy(alpha = OverlayTokens.BAG_CHIP_WHITE_ALPHA)
                                state.menuOpen -> palette.accent
                                else -> palette.surface2
                            }
                            val menuTint = when {
                                full -> Color.White
                                state.menuOpen -> palette.onAccent
                                else -> palette.onSurface
                            }
                            PillButton(
                                visualSize = pill.buttonDp,
                                description = "Buka menu",
                                onClick = onOpenMenu,
                            ) {
                                Box(
                                    Modifier
                                        .size(pill.buttonDp.dp)
                                        .clip(buttonShape)
                                        .background(menuBackground, buttonShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_menu),
                                        contentDescription = null,
                                        tint = menuTint,
                                        modifier = Modifier.size(OverlayTokens.PILL_ICON_DP.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (vertical) {
                    Column(
                        modifier = contentModifier,
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(
                            OverlayTokens.PILL_STAT_GAP_DP.dp,
                        ),
                    ) {
                        config.order.forEach { item -> contentFor(item) }
                    }
                } else {
                    Row(
                        modifier = contentModifier,
                        horizontalArrangement = Arrangement.spacedBy(
                            OverlayTokens.PILL_SECTION_GAP_DP.dp,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        config.order.forEach { item -> contentFor(item) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PillButton(
    visualSize: Int,
    description: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(Modifier.size(visualSize.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .requiredSize(maxOf(visualSize, OverlayTokens.PILL_TOUCH_DP).dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

@Composable
private fun PillStatChip(
    icon: Int,
    text: String,
    heightDp: Int,
    fontSizeSp: Float,
    contentColor: Color,
    background: Color,
    motion: Boolean,
) {
    Row(
        Modifier
            .height(heightDp.dp)
            .clip(RoundedCornerShape(OverlayTokens.PILL_CHIP_RADIUS_DP.dp))
            .background(background, RoundedCornerShape(OverlayTokens.PILL_CHIP_RADIUS_DP.dp))
            .padding(horizontal = OverlayTokens.PILL_CHIP_PADDING_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(OverlayTokens.PILL_STAT_ICON_DP.dp),
        )
        Spacer(Modifier.width(OverlayTokens.PILL_STAT_GAP_DP.dp))
        AnimatedLabel(
            text = text,
            color = contentColor,
            fontSizeSp = fontSizeSp,
            fontWeight = FontWeight.ExtraBold,
            motion = motion,
        )
    }
}
