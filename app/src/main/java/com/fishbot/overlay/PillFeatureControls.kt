package com.fishbot.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fishbot.control.BigBiteTuning

/** Pengaturan otomatis pil di halaman Fitur: hitung mundur dan target ikan. */
@Composable
internal fun PillAutoControls(
    config: PillConfig,
    fishCount: Int,
    onChange: (PillConfig) -> Unit,
) {
    val palette = LocalOverlayPalette.current
    Text(
        "OTOMATIS",
        color = palette.onSurface2,
        fontSize = OverlayTokens.SECTION_CAPTION_SP.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp),
    )
    SettingRow(
        label = "Hitung mundur",
        detail = "Bot berhenti saat waktu habis",
    ) {
        FishSwitch(
            checked = config.countdownEnabled,
            onCheckedChange = { onChange(config.copy(countdownEnabled = it)) },
            description = "Hitung mundur",
        )
    }
    PillSliderCard(
        label = "Durasi hitung mundur",
        value = config.countdownMinutes,
        min = 5,
        max = 240,
        step = 5,
        display = "${config.countdownMinutes} mnt",
        enabled = config.countdownEnabled,
        onChange = { onChange(config.copy(countdownMinutes = it)) },
    )
    SettingRow(
        label = "Target ikan",
        detail = "Bot berhenti saat target tercapai",
    ) {
        FishSwitch(
            checked = config.targetEnabled,
            onCheckedChange = { onChange(config.copy(targetEnabled = it)) },
            description = "Target ikan",
        )
    }
    PillSliderCard(
        label = "Jumlah ikan target",
        value = config.targetFish,
        min = 10,
        max = 500,
        step = 10,
        display = "${config.targetFish} ikan",
        enabled = config.targetEnabled,
        onChange = { onChange(config.copy(targetFish = it)) },
    )
    PillFormatting.targetWarning(fishCount, config)?.let { warning ->
        Text(
            warning,
            color = OverlayTheme.Error,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
    Text(
        "Saat target aktif, chip ikan tampil sebagai 24/100.",
        color = palette.onSurface2,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

/** Getar dan bunyi per kejadian; menyalakan salah satu langsung memberi contoh. */
@Composable
internal fun PillAlertControls(
    config: PillConfig,
    bigBiteVibrate: Boolean,
    bigBiteVibrateMs: Int,
    onBigBiteVibrate: (Boolean) -> Unit,
    onChange: (PillConfig) -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val context = LocalContext.current
    Text(
        "GETAR DAN BUNYI",
        color = palette.onSurface2,
        fontSize = OverlayTokens.SECTION_CAPTION_SP.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp),
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp))
            .background(palette.surface2, RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp))
            .border(
                OverlayTokens.TILE_BORDER_DP.dp,
                palette.outline,
                RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp),
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Tes getar",
            color = palette.onSurface,
            fontSize = OverlayTokens.SETTING_LABEL_SP.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.weight(1f),
        )
        FishButton(
            label = "Getar sekarang",
            variant = FishButtonVariant.SECONDARY,
            compact = true,
            onClick = { PillAlerts.vibrateTest(context) },
        )
    }
    PillEvent.entries.forEach { event ->
        val alert = config.event(event)
        val shape = RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(palette.surface2, shape)
                .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                event.label,
                color = palette.onSurface,
                fontSize = OverlayTokens.SETTING_LABEL_SP.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ToggleChip(
                    label = "Getar",
                    checked = if (event == PillEvent.BIG_BITE) bigBiteVibrate else alert.vibrate,
                    onCheckedChange = { value ->
                        if (event == PillEvent.BIG_BITE) {
                            // Alias dari saklar "Getar big bite": satu sumber kebenaran.
                            onBigBiteVibrate(value)
                            if (value && PillAlertRuntime.vibrationEnabled) {
                                PillAlerts.vibrateDuration(
                                    context,
                                    BigBiteTuning.snapVibrateMs(bigBiteVibrateMs).toLong(),
                                    "preview_big_bite",
                                )
                            }
                        } else {
                            val next = alert.copy(vibrate = value)
                            onChange(config.withEvent(event, next))
                            if (value) PillAlerts.preview(context, event, next.copy(sound = false))
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                ToggleChip(
                    label = "Bunyi",
                    checked = alert.sound,
                    onCheckedChange = { value ->
                        val next = alert.copy(sound = value)
                        onChange(config.withEvent(event, next))
                        if (value) PillAlerts.preview(context, event, next.copy(vibrate = false))
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
    Text(
        "Pola getar dan nada berbeda untuk tiap kejadian. Lama getar big bite diatur di bagian Big Bite.",
        color = palette.onSurface2,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun PillSliderCard(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    step: Int,
    display: String,
    enabled: Boolean,
    onChange: (Int) -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val shape = RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.surface2, shape)
            .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                color = if (enabled) palette.onSurface else palette.onSurface2,
                fontSize = OverlayTokens.SETTING_LABEL_SP.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f),
            )
            ValueChip(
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

