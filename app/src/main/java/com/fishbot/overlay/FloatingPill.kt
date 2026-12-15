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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fishbot.R
import com.fishbot.control.formatSessionTime

@Composable
fun FloatingPill(
    ui: OverlayUi,
    onToggleBot: () -> Unit,
    onOpenMenu: () -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val pill = ui.settings.pillSize
    val outerHeight = pill.heightDp
    val motion = LocalOverlayMotion.current
    val errorText = PillStyles.shortError(ui.errorText)
    val status = PillStyles.of(ui.bagFull, errorText != null, ui.botRunning)
    val style = PillStyles.style(status, palette)
    val full = status == PillStatus.FULL
    val running = status == PillStatus.ON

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

    val shape = RoundedCornerShape(99.dp)
    val background = PillStyles.background(palette, status)
    val borderColor = style.border
    val contentColor = if (full) Color.White else palette.onSurface
    val secondaryColor = if (full) Color.White else palette.onSurface2
    val chipBackground = if (full) {
        Color.White.copy(alpha = OverlayTokens.BAG_CHIP_WHITE_ALPHA)
    } else {
        palette.surface2
    }
    val infoText = when {
        full -> OverlayTokens.BAG_FULL_LABEL
        errorText != null -> errorText
        else -> ui.stageLabel
    }
    val showInfo = full || errorText != null || ui.botRunning
    val shadowColor = Color.Black.copy(alpha = OverlayTokens.PILL_SHADOW_ALPHA)

    // Padding transparan memberi ruang untuk cincin status dan cincin tas penuh.
    Box(
        Modifier
            .graphicsLayer { alpha = blinkAlpha }
            .padding(OverlayTokens.PILL_OUTER_PAD_DP.dp)
            .drawBehind {
                if (full) {
                    if (ringAlpha <= 0f) return@drawBehind
                    val expand = ringExpandDp.dp.toPx()
                    drawRoundRect(
                        color = OverlayTheme.DangerLight.copy(alpha = ringAlpha),
                        topLeft = Offset(-expand, -expand),
                        size = Size(size.width + 2 * expand, size.height + 2 * expand),
                        cornerRadius = CornerRadius(size.height / 2f + expand),
                        style = Stroke(width = OverlayTokens.BAG_RING_STROKE_DP.dp.toPx()),
                    )
                } else if (style.ringAlpha > 0f) {
                    val stroke = OverlayTokens.PILL_RING_DP.dp.toPx()
                    val half = stroke / 2f
                    drawRoundRect(
                        color = style.ring.copy(alpha = style.ringAlpha),
                        topLeft = Offset(-half, -half),
                        size = Size(size.width + stroke, size.height + stroke),
                        cornerRadius = CornerRadius(size.height / 2f + half),
                        style = Stroke(width = stroke),
                    )
                }
            },
    ) {
        Box {
            // Bayangan lembut 30 dp hitam 50%, digeser 10 dp ke bawah.
            Box(
                Modifier
                    .matchParentSize()
                    .offset(y = OverlayTokens.PILL_SHADOW_OFFSET_DP.dp)
                    .shadow(
                        elevation = OverlayTokens.PILL_SHADOW_DP.dp,
                        shape = shape,
                        clip = false,
                        ambientColor = shadowColor,
                        spotColor = shadowColor,
                    ),
            )
            Box(
                Modifier
                    .height(outerHeight.dp)
                    .background(background, shape)
                    .border(OverlayTokens.PILL_BORDER_DP.dp, borderColor, shape)
                    .semantics { contentDescription = "Kontrol FishBot" },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    Modifier
                        .height(outerHeight.dp)
                        .padding(OverlayTokens.PILL_PADDING_DP.dp),
                    horizontalArrangement = Arrangement.spacedBy(OverlayTokens.PILL_SECTION_GAP_DP.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (ui.settings.showBotButton) {
                        val playBackground: Brush = when {
                            full -> SolidColor(Color.White.copy(alpha = OverlayTokens.BAG_CHIP_WHITE_ALPHA))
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
                            description = if (ui.botRunning) "Hentikan bot" else "Jalankan bot",
                            onClick = onToggleBot,
                        ) {
                            Box(
                                Modifier
                                    .size(pill.buttonDp.dp)
                                    .drawBehind {
                                        if (running && pulse > 0f) {
                                            val ring = OverlayTokens.PILL_PULSE_RING_DP.dp.toPx() * pulse
                                            if (ring > 0f) {
                                                val radius = minOf(size.width, size.height) / 2f
                                                drawCircle(
                                                    color = palette.accent.copy(
                                                        alpha = OverlayTokens.PILL_PULSE_RING_ALPHA,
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
                                        .clip(CircleShape)
                                        .background(playBackground, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            if (ui.botRunning) R.drawable.ic_stop else R.drawable.ic_play,
                                        ),
                                        contentDescription = null,
                                        tint = playTint,
                                        modifier = Modifier.size(OverlayTokens.PILL_ICON_DP.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (ui.settings.showTimer) {
                        Column {
                            Text(
                                text = formatSessionTime(ui.elapsedMs),
                                style = TextStyle(
                                    color = contentColor,
                                    fontSize = pill.timerSp.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                maxLines = 1,
                            )
                            if (showInfo) {
                                AnimatedLabel(
                                    text = infoText,
                                    color = secondaryColor,
                                    fontSizeSp = pill.stageSp,
                                    fontWeight = FontWeight.Bold,
                                    motion = motion,
                                )
                            }
                        }
                    }
                    if (ui.settings.showStats && (ui.botRunning || full)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(
                                OverlayTokens.PILL_STAT_GAP_DP.dp,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PillStatChip(
                                icon = R.drawable.ic_fish,
                                text = ui.fishCount.toString(),
                                heightDp = pill.chipDp,
                                fontSizeSp = pill.stageSp,
                                contentColor = contentColor,
                                background = chipBackground,
                                motion = motion,
                            )
                        }
                    }
                    val menuBackground = when {
                        full -> Color.White.copy(alpha = OverlayTokens.BAG_CHIP_WHITE_ALPHA)
                        ui.menuOpen -> palette.accent
                        else -> palette.surface2
                    }
                    val menuTint = when {
                        full -> Color.White
                        ui.menuOpen -> palette.onAccent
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
                                .clip(CircleShape)
                                .background(menuBackground, CircleShape),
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
            fontSizeSp = fontSizeSp + 0.5f,
            fontWeight = FontWeight.ExtraBold,
            motion = motion,
        )
    }
}
