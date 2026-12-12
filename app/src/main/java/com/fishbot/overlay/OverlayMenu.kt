package com.fishbot.overlay

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fishbot.R
import com.fishbot.control.AutoFeatures
import kotlinx.coroutines.launch

private val EaseOutQuint = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private enum class MenuPage(
    val title: String,
    val subtitle: String,
    val icon: Int,
) {
    KONTROL("Kontrol", "Jalankan bot, capture, dan deteksi HUD", R.drawable.ic_nav_home),
    FITUR("Fitur", "Atur fitur dan durasi tahan lempar", R.drawable.ic_nav_fitur),
    PENGATURAN("Pengaturan", "UI, tema, dan ukuran pil", R.drawable.ic_settings),
    INFO("Info", "Versi dan penutupan overlay", R.drawable.ic_nav_tentang),
}

@Composable
fun OverlayMenu(
    ui: OverlayUi,
    phase: MenuPhase,
    onOpenFinished: () -> Unit,
    onCloseFinished: () -> Unit,
    onClose: () -> Unit,
    onToggleBot: () -> Unit,
    onToggleCapture: () -> Unit,
    onHudDetect: () -> Unit,
    onBagDetect: () -> Unit,
    onFeature: (String, Boolean) -> Unit,
    onDelay: (Int) -> Unit,
    onTheme: (OverlayThemeName) -> Unit,
    onAnimations: (Boolean) -> Unit,
    onVibration: (Boolean) -> Unit,
    onBlur: (Int) -> Unit,
    onPillSize: (PillSize) -> Unit,
    onShowTimer: (Boolean) -> Unit,
    onShowStats: (Boolean) -> Unit,
    onShowBot: (Boolean) -> Unit,
    onFadeIdle: (Boolean) -> Unit,
    onCloseOverlay: () -> Unit,
) {
    val motion = LocalOverlayMotion.current
    val palette = LocalOverlayPalette.current
    val progress = remember { Animatable(0f) }
    var page by remember { mutableStateOf(MenuPage.KONTROL) }
    var settingsTab by remember { mutableIntStateOf(0) }
    var showCloseDialog by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()

    LaunchedEffect(phase, page, settingsTab) { scroll.scrollTo(0) }

    LaunchedEffect(phase) {
        if (!motion) {
            when (phase) {
                MenuPhase.Opening -> {
                    progress.snapTo(1f)
                    onOpenFinished()
                }
                MenuPhase.Closing -> {
                    progress.snapTo(0f)
                    onCloseFinished()
                }
                else -> Unit
            }
            return@LaunchedEffect
        }
        when (phase) {
            MenuPhase.Opening -> progress.animateTo(
                1f,
                tween(OverlayTokens.DURATION_BASE_MS, easing = EaseOutQuint),
            ).also { onOpenFinished() }
            MenuPhase.Closing -> progress.animateTo(
                0f,
                tween(OverlayTokens.DURATION_BASE_MS, easing = EaseOutQuint),
            ).also { onCloseFinished() }
            MenuPhase.Open -> if (progress.value < 1f) progress.snapTo(1f)
            MenuPhase.Closed -> Unit
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val panelWidth = OverlayMetrics.panelWidthDp(maxWidth.value).dp
        val panelHeight = OverlayMetrics.panelHeightDp(maxHeight.value).dp

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value }
                .background(OverlayTheme.Scrim.copy(alpha = OverlayTokens.SCRIM_ALPHA))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose,
                ),
        )
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .width(panelWidth)
                    .height(panelHeight)
                    .graphicsLayer {
                        val scale = OverlayTokens.MENU_OPEN_SCALE +
                            (1f - OverlayTokens.MENU_OPEN_SCALE) * progress.value
                        scaleX = scale
                        scaleY = scale
                        alpha = progress.value
                        transformOrigin = TransformOrigin.Center
                    }
                    .shadow(8.dp, RoundedCornerShape(OverlayTokens.PANEL_RADIUS_DP.dp))
                    .clip(RoundedCornerShape(OverlayTokens.PANEL_RADIUS_DP.dp))
                    .background(palette.surface, RoundedCornerShape(OverlayTokens.PANEL_RADIUS_DP.dp))
                    .border(
                        OverlayTokens.PANEL_BORDER_DP.dp,
                        palette.outline,
                        RoundedCornerShape(OverlayTokens.PANEL_RADIUS_DP.dp),
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(OverlayTokens.PANEL_PADDING_DP.dp),
            ) {
                Row(Modifier.fillMaxSize()) {
                    NavRail(
                        page = page,
                        version = ui.versionName,
                        onPage = { page = it },
                    )
                    Spacer(Modifier.width(OverlayTokens.PANEL_GAP_DP.dp))
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        MenuHeader(
                            page = page,
                            onClose = onClose,
                        )
                        if (page == MenuPage.PENGATURAN) {
                            SegmentedControl(
                                options = listOf("UI", "Tema", "Pil"),
                                selectedIndex = settingsTab,
                                onSelect = { settingsTab = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp),
                            )
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(scroll),
                        ) {
                            when (page) {
                                MenuPage.KONTROL -> ControlPage(
                                    ui = ui,
                                    onToggleBot = onToggleBot,
                                    onToggleCapture = onToggleCapture,
                                    onHudDetect = onHudDetect,
                                    onBagDetect = onBagDetect,
                                )
                                MenuPage.FITUR -> FeaturePage(
                                    ui = ui,
                                    onFeature = onFeature,
                                    onDelay = onDelay,
                                )
                                MenuPage.PENGATURAN -> SettingsPage(
                                    ui = ui,
                                    sub = settingsTab,
                                    onAnimations = onAnimations,
                                    onVibration = onVibration,
                                    onBlur = onBlur,
                                    onTheme = onTheme,
                                    onPillSize = onPillSize,
                                    onShowTimer = onShowTimer,
                                    onShowStats = onShowStats,
                                    onShowBot = onShowBot,
                                    onFadeIdle = onFadeIdle,
                                )
                                MenuPage.INFO -> InfoPage(
                                    version = ui.versionName,
                                    onCloseOverlay = { showCloseDialog = true },
                                )
                            }
                        }
                    }
                }
            }
        }
        if (showCloseDialog) {
            FishDialog(
                onDismiss = { showCloseDialog = false },
                onConfirm = {
                    showCloseDialog = false
                    onCloseOverlay()
                },
            )
        }
    }
}

@Composable
private fun NavRail(page: MenuPage, version: String, onPage: (MenuPage) -> Unit) {
    val palette = LocalOverlayPalette.current
    Column(
        Modifier
            .width(OverlayTokens.NAV_WIDTH_DP.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(OverlayTokens.NAV_RADIUS_DP.dp))
            .background(palette.surface2, RoundedCornerShape(OverlayTokens.NAV_RADIUS_DP.dp))
            .padding(8.dp),
    ) {
        Column {
            Image(
                painter = painterResource(R.drawable.ic_fishbot_horizontal),
                contentDescription = "FishBot",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(OverlayTokens.BRAND_ICON_DP.dp),
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart,
            )
            Text(
                "Auto mancing",
                color = palette.onSurface2,
                fontSize = OverlayTokens.BRAND_SUB_SP.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            MenuPage.entries.forEach { item ->
                NavItem(item, item == page) { onPage(item) }
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            "FishBot v$version",
            color = palette.onSurface2,
            fontSize = OverlayTokens.PANEL_VERSION_SP.sp,
            modifier = Modifier.padding(start = 4.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun NavItem(page: MenuPage, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalOverlayPalette.current
    val shape = RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp)
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OverlayTokens.NAV_ITEM_MIN_DP.dp)
            .overlayPress(interaction)
            .overlayFocusRing(shape)
            .clip(shape)
            .background(if (selected) OverlayTheme.PrimaryBrush else SolidColor(Color.Transparent), shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics {
                contentDescription = page.title
                this.selected = selected
                stateDescription = if (selected) "Dipilih" else "Tidak dipilih"
            }
            .padding(horizontal = OverlayTokens.NAV_ITEM_PADDING_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(page.icon),
            contentDescription = null,
            tint = if (selected) OverlayTheme.OnAction else palette.onSurface,
            modifier = Modifier.size(OverlayTokens.NAV_ICON_DP.dp),
        )
        Spacer(Modifier.width(OverlayTokens.NAV_ICON_GAP_DP.dp))
        Text(
            text = page.title,
            color = if (selected) OverlayTheme.OnAction else palette.onSurface,
            fontSize = OverlayTokens.NAV_LABEL_SP.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun MenuHeader(page: MenuPage, onClose: () -> Unit) {
    val palette = LocalOverlayPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                page.title,
                color = palette.onSurface,
                fontSize = OverlayTokens.HEADER_TITLE_SP.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
            Text(
                page.subtitle,
                color = palette.onSurface2,
                fontSize = OverlayTokens.HEADER_SUB_SP.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            Modifier
                .size(OverlayTokens.TOUCH_TARGET_DP.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClose,
                )
                .semantics { contentDescription = "Tutup menu" },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(OverlayTokens.CLOSE_VISUAL_DP.dp)
                    .background(palette.surface2, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = null,
                    tint = palette.onSurface,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun ControlPage(
    ui: OverlayUi,
    onToggleBot: () -> Unit,
    onToggleCapture: () -> Unit,
    onHudDetect: () -> Unit,
    onBagDetect: () -> Unit,
) {
    val palette = LocalOverlayPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SettingRow(
            label = "Bot",
            detail = when {
                ui.bagFull -> OverlayTokens.BAG_FULL_LABEL
                ui.botRunning -> "Jalan"
                else -> "Mati"
            },
            detailColor = if (ui.bagFull) OverlayTheme.DangerLight else null,
        ) {
            FishButton(
                label = if (ui.botRunning) "Hentikan" else "Mulai",
                variant = if (ui.botRunning) FishButtonVariant.DANGER else FishButtonVariant.PRIMARY,
                icon = if (ui.botRunning) R.drawable.ic_stop else R.drawable.ic_play,
                compact = true,
                onClick = onToggleBot,
            )
        }
        SettingRow("Capture", if (ui.captureRunning) "Aktif" else "Mati") {
            FishButton(
                label = if (ui.captureRunning) "Stop" else "Mulai",
                variant = if (ui.captureRunning) FishButtonVariant.DANGER else FishButtonVariant.SECONDARY,
                icon = R.drawable.ic_capture,
                compact = true,
                onClick = onToggleCapture,
            )
        }
        SettingRow(
            label = "HUD game",
            detail = "Posisi tombol lempar",
        ) {
            FishButton(
                label = "Deteksi",
                variant = FishButtonVariant.INFO,
                icon = R.drawable.ic_target,
                compact = true,
                onClick = onHudDetect,
            )
        }
        SettingRow(
            label = "HUD tas",
            detail = "Posisi tombol tas",
        ) {
            FishButton(
                label = "Deteksi",
                variant = FishButtonVariant.INFO,
                icon = R.drawable.ic_target,
                compact = true,
                onClick = onBagDetect,
            )
        }
        SettingRow(
            label = "Backend",
            detail = ui.backend ?: "Belum aktif",
        ) { Spacer(Modifier.width(1.dp)) }
        if (ui.botRunning || ui.bagFull) {
            Text(
                "Statistik sesi: ${ui.fishCount} ikan",
                color = palette.onSurface2,
                fontSize = 11.sp,
            )
        }
    }
}

private data class FeatureSpec(
    val key: String,
    val label: String,
    val icon: Int,
    val enabled: Boolean,
    val needsMinigame: Boolean = false,
)

@Composable
private fun FeaturePage(
    ui: OverlayUi,
    onFeature: (String, Boolean) -> Unit,
    onDelay: (Int) -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val scope = rememberCoroutineScope()
    val bossShake = remember { Animatable(0f) }
    val f: AutoFeatures = ui.features
    val items = listOf(
        FeatureSpec("lempar", "Lempar", R.drawable.ic_lempar, f.lempar),
        FeatureSpec("minigame", "Minigame", R.drawable.ic_minigame, f.minigame),
        FeatureSpec("boss", "Boss", R.drawable.ic_boss, f.boss, needsMinigame = true),
        FeatureSpec("tutup", "Tutup hasil", R.drawable.ic_tutup, f.tutup),
        FeatureSpec("anti", "Anti-stuck", R.drawable.ic_stuck, f.antiStuck),
        FeatureSpec("bag", "Tas penuh", R.drawable.ic_tas, f.bagPenuh),
        FeatureSpec("debug", "Debug", R.drawable.ic_debug, f.debug),
        FeatureSpec("garis", "Garis", R.drawable.ic_garis, f.garis),
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(OverlayTokens.FEATURE_GRID_GAP_DP.dp)) {
            items.chunked(OverlayTokens.FEATURE_COLUMNS).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(OverlayTokens.FEATURE_GRID_GAP_DP.dp)) {
                    row.forEach { item ->
                        val disabled = item.needsMinigame && !f.minigame
                        FishTile(
                            label = item.label,
                            icon = item.icon,
                            enabled = item.enabled,
                            disabled = disabled,
                            onClick = {
                                if (disabled) {
                                    scope.launch {
                                        val d = OverlayTokens.DIALOG_SHAKE_DP.dp.value
                                        bossShake.animateTo(-d, tween(60))
                                        bossShake.animateTo(d, tween(60))
                                        bossShake.animateTo(0f, tween(60))
                                    }
                                } else {
                                    onFeature(item.key, !item.enabled)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .graphicsLayer {
                                    if (disabled) translationX = bossShake.value
                                },
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Durasi tahan lempar",
                color = palette.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            ValueChip(formatDelay(ui.delayMs))
        }
        Spacer(Modifier.height(OverlayTokens.SLIDER_LABEL_GAP_DP.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepButton(R.drawable.ic_minus, "Kurangi 25 ms", ui.delayMs > OverlayTokens.DELAY_MIN_MS) {
                onDelay(ui.delayMs - OverlayTokens.DELAY_STEP_MS)
            }
            FishSlider(
                value = ui.delayMs,
                onValueChange = onDelay,
                modifier = Modifier.weight(1f),
                description = "Durasi tahan lempar",
            )
            StepButton(R.drawable.ic_plus, "Tambah 25 ms", ui.delayMs < OverlayTokens.DELAY_MAX_MS) {
                onDelay(ui.delayMs + OverlayTokens.DELAY_STEP_MS)
            }
        }
    }
}

@Composable
private fun SettingsPage(
    ui: OverlayUi,
    sub: Int,
    onAnimations: (Boolean) -> Unit,
    onVibration: (Boolean) -> Unit,
    onBlur: (Int) -> Unit,
    onTheme: (OverlayThemeName) -> Unit,
    onPillSize: (PillSize) -> Unit,
    onShowTimer: (Boolean) -> Unit,
    onShowStats: (Boolean) -> Unit,
    onShowBot: (Boolean) -> Unit,
    onFadeIdle: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (sub) {
            0 -> UiSettings(ui, onAnimations, onVibration, onBlur)
            1 -> ThemeSettings(ui.settings.theme, onTheme)
            2 -> PillSettings(ui.settings, onPillSize, onShowTimer, onShowStats, onShowBot, onFadeIdle)
        }
    }
}

@Composable
private fun UiSettings(
    ui: OverlayUi,
    onAnimations: (Boolean) -> Unit,
    onVibration: (Boolean) -> Unit,
    onBlur: (Int) -> Unit,
) {
    val palette = LocalOverlayPalette.current
    SettingRow("Animasi", "Gerak saat buka dan tutup") {
        FishSwitch(ui.settings.animations, onAnimations, description = "Animasi")
    }
    SettingRow("Getar", "Umpan getar saat menempel dan menekan") {
        FishSwitch(ui.settings.vibration, onVibration, description = "Getar")
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp))
            .background(palette.surface2, RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp))
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Blur latar",
                color = palette.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            ValueChip("${ui.settings.blurDp} dp")
        }
        Spacer(Modifier.height(OverlayTokens.SLIDER_LABEL_GAP_DP.dp))
        FishSlider(
            value = ui.settings.blurDp,
            onValueChange = onBlur,
            enabled = ui.blurSupported,
            min = OverlayTokens.BLUR_MIN_DP,
            max = OverlayTokens.BLUR_MAX_DP,
            step = OverlayTokens.BLUR_STEP_DP,
            description = "Blur latar",
            modifier = Modifier.fillMaxWidth(),
        )
        val note = ui.blurNote
        if (note != null) {
            Text(
                note,
                color = palette.onSurface2,
                fontSize = 11.sp,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
    }
}

@Composable
private fun ThemeSettings(selected: OverlayThemeName, onTheme: (OverlayThemeName) -> Unit) {
    val palette = LocalOverlayPalette.current
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OverlayThemeName.entries.forEach { name ->
            ThemeCard(name, name == selected, Modifier.weight(1f)) { onTheme(name) }
        }
    }
    Text(
        "Tema hanya mengubah permukaan dan teks. Warna hijau, merah, dan biru tetap agar arti aksi tidak berubah.",
        color = palette.onSurface2,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun ThemeCard(
    name: OverlayThemeName,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val preview = OverlayTheme.palette(name)
    val shape = RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp)
    Box(
        modifier = modifier
            .heightIn(min = OverlayTokens.THEME_CARD_HEIGHT_DP.dp)
            .clip(shape)
            .background(preview.surface, shape)
            .border(
                OverlayTokens.TILE_BORDER_DP.dp,
                if (selected) OverlayTheme.PrimaryLight else preview.outline,
                shape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                contentDescription = "Tema ${name.label}"
                stateDescription = if (selected) "Dipilih" else "Tidak dipilih"
            }
            .padding(8.dp),
    ) {
        Column(Modifier.align(Alignment.BottomStart)) {
            Box(
                Modifier
                    .fillMaxWidth(0.9f)
                    .height(OverlayTokens.THEME_CARD_BAR_DP.dp)
                    .background(preview.surface2, RoundedCornerShape(4.dp)),
            )
            Spacer(Modifier.height(4.dp))
            Box(
                Modifier
                    .fillMaxWidth(0.6f)
                    .height(OverlayTokens.THEME_CARD_BAR_DP.dp)
                    .background(preview.surface2, RoundedCornerShape(4.dp)),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                name.label,
                color = preview.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
        }
        if (selected) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(OverlayTokens.THEME_CARD_CHECK_DP.dp)
                    .background(OverlayTheme.PrimaryLight, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = "Dipilih",
                    tint = OverlayTheme.OnAction,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun PillSettings(
    settings: OverlaySettings,
    onPillSize: (PillSize) -> Unit,
    onShowTimer: (Boolean) -> Unit,
    onShowStats: (Boolean) -> Unit,
    onShowBot: (Boolean) -> Unit,
    onFadeIdle: (Boolean) -> Unit,
) {
    val palette = LocalOverlayPalette.current
    SettingRow("Ukuran pil", null) {
        SegmentedControl(
            options = PillSize.entries.map { it.name.lowercase().replaceFirstChar(Char::uppercase) },
            selectedIndex = settings.pillSize.ordinal,
            onSelect = { onPillSize(PillSize.entries[it]) },
            modifier = Modifier.width(132.dp),
        )
    }
    Text(
        "Tampil di pil",
        color = palette.onSurface2,
        fontSize = 12.sp,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ToggleChip("Timer", settings.showTimer, onShowTimer, Modifier.weight(1f))
        ToggleChip("Statistik", settings.showStats, onShowStats, Modifier.weight(1f))
    }
    ToggleChip("Tombol bot", settings.showBotButton, onShowBot, Modifier.fillMaxWidth())
    SettingRow("Pudar saat diam", "Memudar setelah 3 detik") {
        FishSwitch(settings.fadeIdle, onFadeIdle, description = "Pudar saat diam")
    }
}

@Composable
private fun InfoPage(version: String, onCloseOverlay: () -> Unit) {
    val palette = LocalOverlayPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SettingRow("Versi", "$version (release)") { Spacer(Modifier.width(1.dp)) }
        SettingRow("Tutup overlay", "Menghentikan overlay dan bot") {
            FishButton(
                label = "Tutup",
                variant = FishButtonVariant.DANGER,
                icon = R.drawable.ic_power,
                compact = true,
                onClick = onCloseOverlay,
            )
        }
        Text(
            "Tema dan pengaturan tersimpan otomatis.",
            color = palette.onSurface2,
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun FishDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val palette = LocalOverlayPalette.current
    val scope = rememberCoroutineScope()
    val shake = remember { Animatable(0f) }
    fun wobble() {
        scope.launch {
            val d = OverlayTokens.DIALOG_SHAKE_DP.dp.value
            shake.animateTo(-d, tween(60))
            shake.animateTo(d, tween(60))
            shake.animateTo(0f, tween(60))
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(OverlayTheme.Scrim.copy(alpha = OverlayTokens.DIALOG_SCRIM_ALPHA))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { wobble() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = OverlayTokens.DIALOG_MAX_WIDTH_DP.dp)
                .graphicsLayer { translationX = shake.value }
                .shadow(8.dp, RoundedCornerShape(OverlayTokens.PANEL_RADIUS_DP.dp))
                .clip(RoundedCornerShape(OverlayTokens.PANEL_RADIUS_DP.dp))
                .background(palette.surface, RoundedCornerShape(OverlayTokens.PANEL_RADIUS_DP.dp))
                .border(
                    OverlayTokens.PANEL_BORDER_DP.dp,
                    palette.outline,
                    RoundedCornerShape(OverlayTokens.PANEL_RADIUS_DP.dp),
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(16.dp),
        ) {
            Text(
                "Tutup overlay?",
                color = palette.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Overlay dan bot akan dihentikan. Yakin ingin menutup?",
                color = palette.onSurface2,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FishButton(
                    label = "Batal",
                    variant = FishButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                    onClick = onDismiss,
                )
                FishButton(
                    label = "Tutup",
                    variant = FishButtonVariant.DANGER,
                    modifier = Modifier.weight(1f),
                    onClick = onConfirm,
                )
            }
        }
    }
}
