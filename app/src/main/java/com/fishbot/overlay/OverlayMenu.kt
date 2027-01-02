package com.fishbot.overlay

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fishbot.R
import com.fishbot.control.BigBiteTuning
import com.fishbot.control.FishingMode
import com.fishbot.design.FishTokens
import com.fishbot.design.PanelColor
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val EaseOutQuint = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private enum class MenuPage(
    val title: String,
    val subtitle: String,
    val icon: Int,
) {
    KONTROL("Kontrol", "Jalankan bot, capture, dan deteksi HUD", R.drawable.ic_nav_home),
    FITUR("Fitur", "Delay, mode, dan big bite", R.drawable.ic_nav_fitur),
    PENGATURAN("Pengaturan", "Panel dan pil", R.drawable.ic_settings),
    INFO("Info", "Versi dan penutupan overlay", R.drawable.ic_nav_tentang),
    RIWAYAT("Riwayat", "Sesi capture sebelumnya", R.drawable.ic_nav_riwayat),
}

/** Indeks pencarian: nama pengaturan dan tujuan halaman/tab-nya. */
private data class SearchEntry(
    val label: String,
    val page: MenuPage,
    val tab: Int? = null,
)

private val SearchIndex = listOf(
    SearchEntry("Bot", MenuPage.KONTROL),
    SearchEntry("Capture", MenuPage.KONTROL),
    SearchEntry("HUD game", MenuPage.KONTROL),
    SearchEntry("HUD tas", MenuPage.KONTROL),
    SearchEntry("Backend", MenuPage.KONTROL),
    SearchEntry("Delay lemparan", MenuPage.FITUR),
    SearchEntry("Mode", MenuPage.FITUR),
    SearchEntry("Big bite auto tap", MenuPage.FITUR),
    SearchEntry("Getar big bite", MenuPage.FITUR),
    SearchEntry("Lama getar", MenuPage.FITUR),
    SearchEntry("Hitung mundur", MenuPage.FITUR),
    SearchEntry("Target ikan", MenuPage.FITUR),
    SearchEntry("Getar dan bunyi", MenuPage.FITUR),
    SearchEntry("Animasi", MenuPage.PENGATURAN, 0),
    SearchEntry("Getar", MenuPage.PENGATURAN, 0),
    SearchEntry("Liquid glass", MenuPage.PENGATURAN, 0),
    SearchEntry("Blur latar", MenuPage.PENGATURAN, 0),
    SearchEntry("Skala UI", MenuPage.PENGATURAN, 0),
    SearchEntry("Kunci ukuran", MenuPage.PENGATURAN, 0),
    SearchEntry("Warna panel", MenuPage.PENGATURAN, 0),
    SearchEntry("Lebar panel", MenuPage.PENGATURAN, 0),
    SearchEntry("Tinggi panel", MenuPage.PENGATURAN, 0),
    SearchEntry("Transparansi panel", MenuPage.PENGATURAN, 0),
    SearchEntry("Sudut panel", MenuPage.PENGATURAN, 0),
    SearchEntry("Tema", MenuPage.PENGATURAN, 1),
    SearchEntry("Ukuran pil", MenuPage.PENGATURAN, 1),
    SearchEntry("Tampil di pil", MenuPage.PENGATURAN, 1),
    SearchEntry("Editor lanjutan", MenuPage.PENGATURAN, 1),
    SearchEntry("Urutan isi pil", MenuPage.PENGATURAN, 1),
    SearchEntry("Format timer", MenuPage.PENGATURAN, 1),
    SearchEntry("Statistik pil", MenuPage.PENGATURAN, 1),
    SearchEntry("Pudar saat diam", MenuPage.PENGATURAN, 1),
    SearchEntry("Versi", MenuPage.INFO),
    SearchEntry("Riwayat sesi", MenuPage.RIWAYAT),
    SearchEntry("Tutup overlay", MenuPage.INFO),
)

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
    onTheme: (OverlayThemeName) -> Unit,
    onAnimations: (Boolean) -> Unit,
    onVibration: (Boolean) -> Unit,
    onLiquidGlass: (Boolean) -> Unit,
    onBlur: (Int) -> Unit,
    onPillSize: (PillSize) -> Unit,
    onShowTimer: (Boolean) -> Unit,
    onShowStats: (Boolean) -> Unit,
    onShowBot: (Boolean) -> Unit,
    onFadeIdle: (Boolean) -> Unit,
    onPanel: (PanelState) -> Unit,
    onDelay: (Int) -> Unit,
    onMode: (FishingMode) -> Unit,
    onBigBiteAutoTap: (Boolean) -> Unit,
    onBigBiteVibrate: (Boolean) -> Unit,
    onBigBiteVibrateMs: (Int) -> Unit,
    onPillConfig: (PillConfig) -> Unit,
    onOpenEditor: () -> Unit,
    onClearHistory: () -> Unit,
    onCloseOverlay: () -> Unit,
) {
    val motion = LocalOverlayMotion.current
    val progress = remember { Animatable(0f) }
    var page by remember { mutableStateOf(MenuPage.KONTROL) }
    var settingsTab by remember { mutableIntStateOf(0) }
    var showCloseDialog by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var panel by remember { mutableStateOf(ui.panel) }
    var resizing by remember { mutableStateOf(false) }
    var modeMenuOpen by remember { mutableStateOf(false) }
    var modeMenuAnchor by remember { mutableStateOf<Rect?>(null) }
    val modeMenuProgress = remember { Animatable(0f) }
    val scroll = rememberScrollState()
    val baseDensity = LocalDensity.current
    val contentScale = OverlayMetrics.uiScaleFactor(panel.uiScale)
    val contentDensity = remember(baseDensity, contentScale) {
        Density(
            density = baseDensity.density * contentScale,
            fontScale = baseDensity.fontScale,
        )
    }

    LaunchedEffect(ui.panel) {
        if (ui.panel != panel) panel = ui.panel
    }
    LaunchedEffect(phase, page, settingsTab, query) {
        if (query.isBlank()) scroll.scrollTo(0)
    }
    LaunchedEffect(page, query) {
        modeMenuOpen = false
    }
    LaunchedEffect(modeMenuOpen, motion) {
        if (modeMenuOpen) {
            modeMenuProgress.animateTo(
                1f,
                tween(
                    if (motion) OverlayTokens.DURATION_BASE_MS else 0,
                    easing = EaseOutQuint,
                ),
            )
        } else if (modeMenuProgress.value > 0f) {
            modeMenuProgress.animateTo(
                0f,
                tween(if (motion) OverlayTokens.DURATION_CLOSE_MS else 0),
            )
        }
    }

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
                tween(OverlayTokens.MENU_OPEN_DURATION_MS, easing = EaseOutQuint),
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
        val screenWidthDp = maxWidth.value
        val screenHeightDp = maxHeight.value
        val panelWidth = OverlayMetrics.panelWidthDp(screenWidthDp, panel.widthDp.toFloat()).dp
        val panelHeight = OverlayMetrics.panelHeightDp(screenHeightDp, panel.heightDp.toFloat()).dp
        val sidebarWidthPx = with(baseDensity) {
            OverlayMetrics.sidebarWidthDp(panelWidth.value).dp.toPx()
        }
        val sidebarWidth = with(contentDensity) { sidebarWidthPx.toDp() }
        val shape = RoundedCornerShape(panel.radiusDp.dp)

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { this.alpha = progress.value }
                .background(FishTokens.Scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose,
                ),
        )
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            // Panel memakai warna panel; dialog di luar provider ini tetap ikut tema aktif.
            CompositionLocalProvider(
                LocalOverlayPalette provides OverlayTheme.panelPalette(panel.color),
            ) {
                val menuPalette = LocalOverlayPalette.current
                // Overlay panel memakai surface solid. Liquid glass tetap hidup di UI utama.
                val panelSurface = Modifier
                    .clip(shape)
                    .background(menuPalette.surface, shape)
                    .border(OverlayTokens.PANEL_BORDER_DP.dp, menuPalette.outline, shape)
                Box(
                    Modifier
                        .width(panelWidth)
                        .height(panelHeight)
                        .graphicsLayer {
                            scaleX = 1f
                            scaleY = 0.62f + 0.38f * progress.value
                            this.alpha = progress.value
                            transformOrigin = TransformOrigin.Center
                        }
                        .shadow(if (resizing) 0.dp else 10.dp, shape)
                        .then(panelSurface)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    CompositionLocalProvider(LocalDensity provides contentDensity) {
                        Column(Modifier.fillMaxSize()) {
                            MenuTopBar(
                                version = ui.versionName,
                                onClose = onClose,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                            Row(
                                Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        translationX = -(1f - progress.value) * size.width * 0.10f
                                        alpha = progress.value
                                    },
                            ) {
                                NavRail(
                                    page = page,
                                    version = ui.versionName,
                                    width = sidebarWidth,
                                    query = query,
                                    onQuery = { query = it },
                                    onClearSearch = { query = "" },
                                    onPage = {
                                        query = ""
                                        page = it
                                    },
                                )
                                Box(
                                    Modifier
                                        .width(OverlayTokens.PANEL_BORDER_DP.dp)
                                        .fillMaxHeight()
                                        .background(LocalOverlayPalette.current.outline),
                                )
                                Column(Modifier.weight(1f).fillMaxHeight()) {
                                    ContentHeader(
                                    title = if (query.isNotBlank()) "Pencarian" else page.title,
                                    subtitle = if (query.isNotBlank()) {
                                        "${filterEntries(query).size} hasil"
                                    } else {
                                        page.subtitle
                                    },
                                    )
                                if (page == MenuPage.PENGATURAN && query.isBlank()) {
                                    PanelSubTabs(
                                        options = listOf("Panel", "Pil"),
                                        selectedIndex = settingsTab,
                                        onSelect = { settingsTab = it },
                                    )
                                }
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .verticalScroll(scroll)
                                        .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 36.dp),
                                ) {
                                    if (query.isNotBlank()) {
                                        SearchResults(
                                            entries = filterEntries(query),
                                            onOpen = { entry ->
                                                page = entry.page
                                                entry.tab?.let { settingsTab = it }
                                                query = ""
                                            },
                                        )
                                    } else {
                                        when (page) {
                                            MenuPage.KONTROL -> ControlPage(
                                                ui = ui,
                                                onToggleBot = onToggleBot,
                                                onToggleCapture = onToggleCapture,
                                                onHudDetect = onHudDetect,
                                                onBagDetect = onBagDetect,
                                            )
                                            MenuPage.FITUR -> FeaturePage(
                                                delayMs = ui.delayMs,
                                                mode = ui.features.mode,
                                                bigBiteAutoTap = ui.features.bigBiteAutoTap,
                                                bigBiteVibrate = ui.features.bigBiteVibrate,
                                                bigBiteVibrateMs = ui.features.bigBiteVibrateMs,
                                                pillConfig = ui.pillConfig,
                                                fishCount = ui.fishCount,
                                                modeMenuOpen = modeMenuOpen,
                                                onModeAnchor = { modeMenuAnchor = it },
                                                onModeMenuOpen = { modeMenuOpen = it },
                                                onDelayCommit = onDelay,
                                                onMode = onMode,
                                                onBigBiteAutoTap = onBigBiteAutoTap,
                                                onBigBiteVibrate = onBigBiteVibrate,
                                                onBigBiteVibrateMs = onBigBiteVibrateMs,
                                                onPillConfig = onPillConfig,
                                            )
                                            MenuPage.PENGATURAN -> SettingsPage(
                                                ui = ui,
                                                panel = panel,
                                                sub = settingsTab,
                                                screenWidthDp = screenWidthDp,
                                                screenHeightDp = screenHeightDp,
                                                onPanelLive = { panel = it },
                                                onPanelCommit = {
                                                    panel = it
                                                    onPanel(it)
                                                },
                                                onAnimations = onAnimations,
                                                onVibration = onVibration,
                                                onLiquidGlass = onLiquidGlass,
                                                onBlur = onBlur,
                                                onTheme = onTheme,
                                                onPillSize = onPillSize,
                                                onShowTimer = onShowTimer,
                                                onShowStats = onShowStats,
                                                onShowBot = onShowBot,
                                                onFadeIdle = onFadeIdle,
                                                onOpenEditor = onOpenEditor,
                                            )
                                            MenuPage.INFO -> InfoPage(
                                                version = ui.versionName,
                                                onCloseOverlay = { showCloseDialog = true },
                                            )
                                            MenuPage.RIWAYAT -> HistoryPage(
                                                entries = ui.captureHistory,
                                                onClear = onClearHistory,
                                            )
                                        }
                                    }
                                }
                                }
                            }
                        }
                    }
                    if (!panel.locked) {
                        ResizeHandle(
                            panel = panel,
                            onLive = { panel = it },
                            onCommit = {
                                panel = it
                                onPanel(it)
                            },
                            onResizing = { resizing = it },
                            modifier = Modifier.align(Alignment.BottomEnd),
                        )
                    }
                }
            }
        }
        if (modeMenuOpen || modeMenuProgress.value > 0f) {
            val anchor = modeMenuAnchor
            if (anchor != null) {
                CompositionLocalProvider(
                    LocalOverlayPalette provides OverlayTheme.panelPalette(panel.color),
                ) {
                    Box(Modifier.fillMaxSize()) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { modeMenuOpen = false },
                                ),
                        )
                        ModeDropdownMenu(
                            anchor = anchor,
                            mode = ui.features.mode,
                            radiusDp = panel.radiusDp,
                            screenWidthDp = screenWidthDp,
                            screenHeightDp = screenHeightDp,
                            scale = contentScale,
                            liquidGlass = false,
                            progress = { modeMenuProgress.value },
                            onSelect = {
                                onMode(it)
                                modeMenuOpen = false
                            },
                        )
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

private fun filterEntries(query: String): List<SearchEntry> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return emptyList()
    return SearchIndex.filter { it.label.lowercase().contains(q) }
}

@Composable
private fun NavRail(
    page: MenuPage,
    version: String,
    width: androidx.compose.ui.unit.Dp,
    query: String,
    onQuery: (String) -> Unit,
    onClearSearch: () -> Unit,
    onPage: (MenuPage) -> Unit,
) {
    val palette = LocalOverlayPalette.current
    Column(
        Modifier
            .width(width)
            .fillMaxHeight()
            .background(Color.White.copy(alpha = 0.03f)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
        ) {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(FishTokens.ChipBg)
                    .border(OverlayTokens.PANEL_BORDER_DP.dp, palette.outline, RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_fishbot_symbol),
                    contentDescription = null,
                    tint = palette.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    "FishBot",
                    color = palette.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                )
                Text(
                    "Auto mancing",
                    color = palette.onSurface2,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
        SearchField(
            query = query,
            onQuery = onQuery,
            onClear = onClearSearch,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        Text(
            "BOT",
            color = palette.onSurface2,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 2.dp),
        )
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            listOf(MenuPage.KONTROL, MenuPage.FITUR, MenuPage.RIWAYAT).forEach { item ->
                NavItem(item, item == page) { onPage(item) }
            }
            Text(
                "APLIKASI",
                color = palette.onSurface2,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
            )
            listOf(MenuPage.PENGATURAN, MenuPage.INFO).forEach { item ->
                NavItem(item, item == page) { onPage(item) }
            }
        }
        Text(
            "FishBot v$version",
            color = palette.onSurface2,
            fontSize = OverlayTokens.PANEL_VERSION_SP.sp,
            modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 4.dp, bottom = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MenuTopBar(version: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalOverlayPalette.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(palette.onSurface)
                .padding(6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_fishbot_symbol),
                contentDescription = null,
                tint = palette.surface,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text("FishBot", color = palette.onSurface, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        Text(" · Root", color = palette.onSurface2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text("v$version", color = palette.onSurface2, fontSize = 11.sp, modifier = Modifier.padding(start = 8.dp))
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .size(44.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClose,
                )
                .semantics { contentDescription = "Tutup overlay" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = null,
                tint = palette.onSurface,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun ContentHeader(title: String, subtitle: String) {
    val palette = LocalOverlayPalette.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 4.dp),
    ) {
        Text(title, color = palette.onSurface, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Text(subtitle, color = palette.onSurface2, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SearchField(
    query: String,
    onQuery: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOverlayPalette.current
    val shape = RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(OverlayTokens.PANEL_SEARCH_HEIGHT_DP.dp)
            .clip(shape)
            .background(palette.surface)
            .border(OverlayTokens.PANEL_BORDER_DP.dp, palette.outline, shape)
            .padding(start = 10.dp, end = 4.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = null,
            tint = palette.onSurface2,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    "Cari pengaturan",
                    color = palette.onSurface2,
                    fontSize = 13.sp,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = palette.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
                cursorBrush = SolidColor(palette.onSurface),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Cari pengaturan" },
            )
        }
        if (query.isNotEmpty()) {
            Box(
                Modifier
                    .size(32.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onClear,
                    )
                    .semantics { contentDescription = "Hapus pencarian" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = null,
                    tint = palette.onSurface2,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun SearchResults(entries: List<SearchEntry>, onOpen: (SearchEntry) -> Unit) {
    val palette = LocalOverlayPalette.current
    if (entries.isEmpty()) {
        Text(
            "Tidak ada hasil.",
            color = palette.onSurface2,
            fontSize = 13.sp,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        entries.forEach { entry ->
            val shape = RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = OverlayTokens.SETTING_ROW_MIN_DP.dp)
                    .clip(shape)
                    .background(palette.surface2)
                    .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = { onOpen(entry) },
                    )
                    .padding(start = 12.dp, end = 10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        entry.label,
                        color = palette.onSurface,
                        fontSize = OverlayTokens.SETTING_LABEL_SP.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        entry.page.title,
                        color = palette.onSurface2,
                        fontSize = OverlayTokens.SETTING_DETAIL_SP.sp,
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.ic_chevron),
                    contentDescription = null,
                    tint = palette.onSurface2,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { rotationZ = -90f },
                )
            }
        }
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
            .background(
                if (selected) Color.White.copy(alpha = 0.1f) else Color.Transparent,
                shape,
            )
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
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(page.icon),
            contentDescription = null,
            tint = if (selected) palette.onSurface else palette.onSurface2,
            modifier = Modifier.size(OverlayTokens.NAV_ICON_DP.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = page.title,
            color = if (selected) palette.onSurface else palette.onSurface2,
            fontSize = OverlayTokens.NAV_LABEL_SP.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun MenuHeader(title: String, subtitle: String, onClose: () -> Unit) {
    val palette = LocalOverlayPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = palette.onSurface,
                fontSize = OverlayTokens.HEADER_TITLE_SP.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
            Text(
                subtitle,
                color = palette.onSurface2,
                fontSize = OverlayTokens.HEADER_SUB_SP.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            Modifier
                .size(48.dp)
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
    Box(
        Modifier
            .fillMaxWidth()
            .height(OverlayTokens.PANEL_BORDER_DP.dp)
            .background(palette.outline),
    )
}

/** Sub-tab Pengaturan: dua tab sama lebar, mengisi header dari kiri ke kanan. */
@Composable
private fun PanelSubTabs(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val palette = LocalOverlayPalette.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEachIndexed { index, label ->
                PanelSubTab(
                    label = label,
                    selected = index == selectedIndex,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelect(index) },
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(OverlayTokens.PANEL_BORDER_DP.dp)
                .background(palette.outline),
        )
    }
}

/** Satu tab dengan lebar bagian yang sama; garis bawah digambar, bukan view anak. */
@Composable
private fun PanelSubTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val interaction = remember { MutableInteractionSource() }
    val underline = if (selected) FishTokens.Accent else Color.Transparent
    Box(
        modifier
            .heightIn(min = OverlayTokens.NAV_ITEM_MIN_DP.dp)
            .overlayPress(interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .drawBehind {
                val line = 2.dp.toPx()
                drawRect(
                    color = underline,
                    topLeft = Offset(0f, size.height - line),
                    size = Size(size.width, line),
                )
            }
            .padding(horizontal = 12.dp)
            .semantics {
                contentDescription = label
                this.selected = selected
                stateDescription = if (selected) "Dipilih" else "Tidak dipilih"
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) palette.onSurface else palette.onSurface2,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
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
    val card = RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(
                Modifier
                    .weight(1f)
                    .clip(card)
                    .background(palette.surface2, card)
                    .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, card)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Ringkasan sesi", color = palette.onSurface, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    StatusValue("Bot", if (ui.bagFull) "Tas penuh" else if (ui.botRunning) "Jalan" else "Mati", palette)
                    StatusValue("Capture", if (ui.captureRunning) "Aktif" else "Mati", palette)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    StatValue("Ikan", ui.fishCount.toString(), palette)
                    StatValue("Lemparan", ui.casts.toString(), palette)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    StatValue("Big bite", ui.bigBiteCount.toString(), palette)
                    StatValue("Waktu", PillFormatting.formatTime(ui.elapsedMs / 1000L, PillTimerFormat.HOUR_MIN_SEC), palette)
                }
            }
            Column(
                Modifier
                    .weight(1f)
                    .clip(card)
                    .background(palette.surface2, card)
                    .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, card)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Aksi", color = palette.onSurface, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                FishButton(
                    label = if (ui.captureRunning) "Stop capture" else "Capture",
                    variant = if (ui.captureRunning) FishButtonVariant.DANGER else FishButtonVariant.PRIMARY,
                    icon = R.drawable.ic_capture,
                    compact = false,
                    onClick = onToggleCapture,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (ui.captureRunning) {
                    FishButton(
                        label = if (ui.botRunning) "Hentikan" else "Mulai",
                        variant = if (ui.botRunning) FishButtonVariant.DANGER else FishButtonVariant.SECONDARY,
                        icon = if (ui.botRunning) R.drawable.ic_stop else R.drawable.ic_play,
                        compact = false,
                        onClick = onToggleBot,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    ui.backend ?: "Backend belum aktif",
                    color = palette.onSurface2,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DetectionCard("Deteksi HUD", "Posisi tombol lempar", onHudDetect, Modifier.weight(1f))
            DetectionCard("Deteksi tas", "Posisi tombol tas", onBagDetect, Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatValue(label: String, value: String, palette: OverlayPalette) {
    Column(Modifier.widthIn(min = 64.dp)) {
        Text(value, color = palette.onSurface, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Text(label, color = palette.onSurface2, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun StatusValue(label: String, value: String, palette: OverlayPalette) {
    Column {
        Text(label, color = palette.onSurface2, fontSize = 11.sp)
        Text(value, color = palette.onSurface, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun DetectionCard(
    label: String,
    detail: String,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val palette = LocalOverlayPalette.current
    val shape = RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp)
    Column(
        modifier
            .clip(shape)
            .background(palette.surface2, shape)
            .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label, color = palette.onSurface, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
        Text(detail, color = palette.onSurface2, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        FishButton(
            label = "Deteksi",
            variant = FishButtonVariant.INFO,
            icon = R.drawable.ic_target,
            compact = true,
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Halaman Fitur: delay lemparan, mode bot, dan big bite. */
@Composable
private fun FeaturePage(
    delayMs: Int,
    mode: FishingMode,
    bigBiteAutoTap: Boolean,
    bigBiteVibrate: Boolean,
    bigBiteVibrateMs: Int,
    pillConfig: PillConfig,
    fishCount: Int,
    modeMenuOpen: Boolean,
    onModeAnchor: (Rect) -> Unit,
    onModeMenuOpen: (Boolean) -> Unit,
    onDelayCommit: (Int) -> Unit,
    onMode: (FishingMode) -> Unit,
    onBigBiteAutoTap: (Boolean) -> Unit,
    onBigBiteVibrate: (Boolean) -> Unit,
    onBigBiteVibrateMs: (Int) -> Unit,
    onPillConfig: (PillConfig) -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val shape = RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp)
    val card = Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(palette.surface2, shape)
        .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)
        .padding(horizontal = 12.dp, vertical = 8.dp)

    // Nilai slider disimpan lokal: drag hanya menggambar ulang chip + isi slider,
    // layanan baru menerima satu nilai saat jari dilepas. State object dibaca
    // langsung di onCommit supaya nilai terakhir tidak tertinggal satu frame.
    val delayState = remember { mutableIntStateOf(delayMs) }
    LaunchedEffect(delayMs) {
        if (delayMs != delayState.intValue) delayState.intValue = delayMs
    }
    val vibrateState = remember { mutableIntStateOf(bigBiteVibrateMs) }
    LaunchedEffect(bigBiteVibrateMs) {
        if (bigBiteVibrateMs != vibrateState.intValue) vibrateState.intValue = bigBiteVibrateMs
    }

    fun commitDelay(next: Int) {
        val value = ((next.toFloat() / OverlayTokens.DELAY_STEP_MS).roundToInt() *
            OverlayTokens.DELAY_STEP_MS).coerceIn(
            OverlayTokens.DELAY_MIN_MS,
            OverlayTokens.DELAY_MAX_MS,
        )
        if (value != delayState.intValue) delayState.intValue = value
        onDelayCommit(value)
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(card) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Delay lemparan",
                    color = palette.onSurface,
                    fontSize = OverlayTokens.SETTING_LABEL_SP.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                ValueChip(formatDelay(delayState.intValue))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepButton(
                    icon = R.drawable.ic_minus,
                    description = "Kurangi delay ${OverlayTokens.DELAY_STEP_MS} ms",
                    enabled = delayState.intValue > OverlayTokens.DELAY_MIN_MS,
                ) { commitDelay(delayState.intValue - OverlayTokens.DELAY_STEP_MS) }
                FishSlider(
                    value = delayState.intValue,
                    onValueChange = { if (it != delayState.intValue) delayState.intValue = it },
                    onCommit = { onDelayCommit(delayState.intValue) },
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 2.dp),
                    min = OverlayTokens.DELAY_MIN_MS,
                    max = OverlayTokens.DELAY_MAX_MS,
                    step = OverlayTokens.DELAY_STEP_MS,
                    description = "Delay lemparan",
                )
                StepButton(
                    icon = R.drawable.ic_plus,
                    description = "Tambah delay ${OverlayTokens.DELAY_STEP_MS} ms",
                    enabled = delayState.intValue < OverlayTokens.DELAY_MAX_MS,
                ) { commitDelay(delayState.intValue + OverlayTokens.DELAY_STEP_MS) }
            }
            Text(
                "Jeda sebelum lemparan berikutnya. Default ${OverlayTokens.DEFAULT_DELAY_MS} ms.",
                color = palette.onSurface2,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            )
        }

        ModeSettingRow(
            mode = mode,
            expanded = modeMenuOpen,
            onOpen = { anchor ->
                onModeAnchor(anchor)
                onModeMenuOpen(true)
            },
        )

        Text(
            "BIG BITE",
            color = palette.onSurface2,
            fontSize = OverlayTokens.SECTION_CAPTION_SP.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp),
        )
        SettingRow(
            label = "Big bite auto tap",
            detail = "Tap otomatis saat big bite muncul",
        ) {
            FishSwitch(
                checked = bigBiteAutoTap,
                onCheckedChange = onBigBiteAutoTap,
                description = "Big bite auto tap",
            )
        }
        SettingRow(
            label = "Getar big bite",
            detail = "Getarkan HP saat big bite muncul",
        ) {
            FishSwitch(
                checked = bigBiteVibrate,
                onCheckedChange = onBigBiteVibrate,
                description = "Getar big bite",
            )
        }
        Column(card) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Lama getar",
                    color = if (bigBiteVibrate) palette.onSurface else palette.onSurface2,
                    fontSize = OverlayTokens.SETTING_LABEL_SP.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                ValueChip(
                    text = formatVibrateDuration(vibrateState.intValue),
                    modifier = Modifier.graphicsLayer {
                        alpha = if (bigBiteVibrate) 1f else OverlayTokens.DISABLED_ALPHA
                    },
                )
            }
            Spacer(Modifier.height(OverlayTokens.SLIDER_LABEL_GAP_DP.dp))
            FishSlider(
                value = vibrateState.intValue,
                onValueChange = {
                    if (it != vibrateState.intValue) vibrateState.intValue = it
                },
                onCommit = { onBigBiteVibrateMs(vibrateState.intValue) },
                enabled = bigBiteVibrate,
                min = BigBiteTuning.VIBRATE_MIN_MS,
                max = BigBiteTuning.VIBRATE_MAX_MS,
                step = BigBiteTuning.VIBRATE_STEP_MS,
                description = "Lama getar",
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Lama HP bergetar saat big bite muncul. Default 2 detik.",
                color = palette.onSurface2,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            )
        }
        PillAutoControls(
            config = pillConfig,
            fishCount = fishCount,
            onChange = onPillConfig,
        )
        PillAlertControls(config = pillConfig, onChange = onPillConfig)
    }
}

/** Satu baris Mode; mengetuk membuka menu expand dari sisi kanan baris. */
@Composable
private fun ModeSettingRow(
    mode: FishingMode,
    expanded: Boolean,
    onOpen: (Rect) -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val shape = RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp)
    val interaction = remember { MutableInteractionSource() }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val background = if (expanded) {
        lerp(palette.surface2, Color.White, 0.08f)
    } else {
        palette.surface2
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = OverlayTokens.SETTING_ROW_MIN_DP.dp)
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .overlayPress(interaction)
            .overlayFocusRing(shape)
            .clip(shape)
            .background(background, shape)
            .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = { onOpen(bounds) },
            )
            .semantics {
                contentDescription = "Mode"
                stateDescription = mode.label
            }
            .padding(start = 12.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "Mode",
                color = palette.onSurface,
                fontSize = OverlayTokens.SETTING_LABEL_SP.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                mode.detail,
                color = palette.onSurface2,
                fontSize = OverlayTokens.SETTING_DETAIL_SP.sp,
                maxLines = 2,
            )
        }
        Spacer(Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.graphicsLayer { alpha = if (expanded) 0.35f else 1f },
        ) {
            Text(
                mode.label,
                color = palette.onSurface2,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                painter = painterResource(R.drawable.ic_updown),
                contentDescription = null,
                tint = palette.onSurface2,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** Menu Mode di atas panel (tidak terpotong clip panel), bisa di-scroll. */
@Composable
private fun ModeDropdownMenu(
    anchor: Rect,
    mode: FishingMode,
    radiusDp: Int,
    screenWidthDp: Float,
    screenHeightDp: Float,
    scale: Float,
    liquidGlass: Boolean,
    progress: () -> Float,
    onSelect: (FishingMode) -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val density = LocalDensity.current
    val contentDensity = remember(density, scale) {
        Density(density = density.density * scale, fontScale = density.fontScale)
    }
    val shape = RoundedCornerShape(radiusDp.dp)
    val scroll = rememberScrollState()
    var measuredHeightPx by remember { mutableStateOf(0) }
    val margin = with(density) { OverlayTokens.MODE_MENU_SCREEN_MARGIN_DP.dp.toPx() }
    val gap = with(density) { OverlayTokens.MODE_MENU_GAP_DP.dp.toPx() }
    val rowOffset = with(density) { 6.dp.toPx() }
    val screenW = with(density) { screenWidthDp.dp.toPx() }
    val screenH = with(density) { screenHeightDp.dp.toPx() }
    val widthPx = (with(density) { OverlayTokens.MODE_MENU_WIDTH_DP.dp.toPx() } * scale)
        .coerceAtMost((screenW - margin * 2f).coerceAtLeast(0f))
    val maxHeight = (screenH - margin * 2f).coerceAtLeast(0f)
    val x = (anchor.right - widthPx - rowOffset)
        .coerceIn(margin, (screenW - widthPx - margin).coerceAtLeast(margin))
    val desiredY = anchor.top + gap
    val y = if (measuredHeightPx > 0) {
        val maxY = (screenH - measuredHeightPx - margin).coerceAtLeast(margin)
        desiredY.coerceIn(margin, maxY)
    } else {
        desiredY.coerceIn(margin, (screenH - margin).coerceAtLeast(margin))
    }
    val value = progress()
    val surface = Modifier
        .clip(shape)
        .background(palette.surface2, shape)
        .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)

    Box(
        Modifier
            .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .width(with(density) { widthPx.toDp() })
            .heightIn(max = with(density) { maxHeight.toDp() })
            .graphicsLayer {
                val scale = OverlayTokens.MODE_MENU_OPEN_SCALE +
                    (1f - OverlayTokens.MODE_MENU_OPEN_SCALE) * value
                scaleX = scale
                scaleY = scale
                alpha = value
                transformOrigin = TransformOrigin(1f, 0f)
            }
            .onGloballyPositioned { measuredHeightPx = it.size.height }
            .shadow(4.dp, shape)
            .then(surface)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .verticalScroll(scroll)
            .padding(OverlayTokens.MODE_MENU_PADDING_DP.dp),
    ) {
        CompositionLocalProvider(LocalDensity provides contentDensity) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                FishingMode.entries.forEach { option ->
                    val selected = option == mode
                    val itemShape = RoundedCornerShape(OverlayTokens.MODE_MENU_ITEM_RADIUS_DP.dp)
                    val interaction = remember(option) { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = OverlayTokens.MODE_MENU_ITEM_MIN_DP.dp)
                            .clip(itemShape)
                            .background(
                                if (selected) {
                                    Color.White.copy(alpha = OverlayTokens.MODE_MENU_ACTIVE_ALPHA)
                                } else {
                                    Color.Transparent
                                },
                                itemShape,
                            )
                            .selectable(
                                selected = selected,
                                interactionSource = interaction,
                                indication = null,
                                role = Role.RadioButton,
                                onClick = { onSelect(option) },
                            )
                            .semantics {
                                contentDescription = option.label
                                stateDescription = if (selected) "Dipilih" else "Tidak dipilih"
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            option.label,
                            color = if (selected) palette.onSurface else palette.onSurface2,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
                            maxLines = 1,
                        )
                        if (selected) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                tint = palette.onSurface,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPage(
    ui: OverlayUi,
    panel: PanelState,
    sub: Int,
    screenWidthDp: Float,
    screenHeightDp: Float,
    onPanelLive: (PanelState) -> Unit,
    onPanelCommit: (PanelState) -> Unit,
    onAnimations: (Boolean) -> Unit,
    onVibration: (Boolean) -> Unit,
    onLiquidGlass: (Boolean) -> Unit,
    onBlur: (Int) -> Unit,
    onTheme: (OverlayThemeName) -> Unit,
    onPillSize: (PillSize) -> Unit,
    onShowTimer: (Boolean) -> Unit,
    onShowStats: (Boolean) -> Unit,
    onShowBot: (Boolean) -> Unit,
    onFadeIdle: (Boolean) -> Unit,
    onOpenEditor: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (sub) {
            0 -> PanelSettings(
                ui = ui,
                panel = panel,
                screenWidthDp = screenWidthDp,
                screenHeightDp = screenHeightDp,
                onLive = onPanelLive,
                onCommit = onPanelCommit,
                onAnimations = onAnimations,
                onVibration = onVibration,
                onLiquidGlass = onLiquidGlass,
                onBlur = onBlur,
            )
            else -> PillSettings(
                settings = ui.settings,
                config = ui.pillConfig,
                onTheme = onTheme,
                onPillSize = onPillSize,
                onShowTimer = onShowTimer,
                onShowStats = onShowStats,
                onShowBot = onShowBot,
                onFadeIdle = onFadeIdle,
                onOpenEditor = onOpenEditor,
            )
        }
    }
}

@Composable
private fun SettingsCaption(text: String) {
    val palette = LocalOverlayPalette.current
    Text(
        text,
        color = palette.onSurface2,
        fontSize = OverlayTokens.SECTION_CAPTION_SP.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp),
    )
}

@Composable
private fun BlurSetting(ui: OverlayUi, onBlur: (Int) -> Unit) {
    val palette = LocalOverlayPalette.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp))
            .background(palette.surface2)
            .border(
                OverlayTokens.TILE_BORDER_DP.dp,
                palette.outline,
                RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp),
            )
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
                fontSize = OverlayTokens.SETTING_LABEL_SP.sp,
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
        "Tema mengatur pil dan dialog. Warna panel diatur di tab Panel.",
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
                if (selected) FishTokens.Accent else preview.outline,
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
                    .background(FishTokens.Accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = "Dipilih",
                    tint = FishTokens.OnAccent,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun PillSettings(
    settings: OverlaySettings,
    config: PillConfig,
    onTheme: (OverlayThemeName) -> Unit,
    onPillSize: (PillSize) -> Unit,
    onShowTimer: (Boolean) -> Unit,
    onShowStats: (Boolean) -> Unit,
    onShowBot: (Boolean) -> Unit,
    onFadeIdle: (Boolean) -> Unit,
    onOpenEditor: () -> Unit,
) {
    val palette = LocalOverlayPalette.current
    // Label di atas, segmen selebar isinya di bawah: baris sempit tidak memotong teks.
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp))
            .background(palette.surface2)
            .border(
                OverlayTokens.TILE_BORDER_DP.dp,
                palette.outline,
                RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp),
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            "Ukuran pil",
            color = palette.onSurface,
            fontSize = OverlayTokens.SETTING_LABEL_SP.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Spacer(Modifier.height(4.dp))
        SegmentedControl(
            options = PillSize.entries.map { it.name.lowercase().replaceFirstChar(Char::uppercase) },
            selectedIndex = settings.pillSize.ordinal,
            onSelect = { onPillSize(PillSize.entries[it]) },
        )
    }
    Text(
        "Tema pil dan dialog",
        color = palette.onSurface2,
        fontSize = 12.sp,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp),
    )
    ThemeSettings(settings.theme, onTheme)
    Text(
        "Tampil di pil",
        color = palette.onSurface2,
        fontSize = 12.sp,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ToggleChip("Timer", config.showTimer, onShowTimer)
        ToggleChip("Statistik", config.showStats, onShowStats)
    }
    ToggleChip("Tombol bot", config.showBot, onShowBot)
    EditorEntryRow(onClick = onOpenEditor)
    SettingRow("Pudar saat diam", "Memudar setelah 3 detik") {
        FishSwitch(settings.fadeIdle, onFadeIdle, description = "Pudar saat diam")
    }
}

@Composable
private fun EditorEntryRow(onClick: () -> Unit) {
    val palette = LocalOverlayPalette.current
    val shape = RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp)
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OverlayTokens.SETTING_ROW_MIN_DP.dp)
            .clip(shape)
            .background(palette.surface2, shape)
            .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = "Editor lanjutan" }
            .padding(start = 12.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "Editor lanjutan",
                color = palette.onSurface,
                fontSize = OverlayTokens.SETTING_LABEL_SP.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                "Isi, urutan, format timer, dan statistik pil",
                color = palette.onSurface2,
                fontSize = OverlayTokens.SETTING_DETAIL_SP.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_chevron),
            contentDescription = null,
            tint = palette.onSurface2,
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer { rotationZ = -90f },
        )
    }
}

@Composable
private fun HistoryPage(
    entries: List<CaptureHistoryEntry>,
    onClear: () -> Unit,
) {
    val palette = LocalOverlayPalette.current
    val shape = RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp)
    val totalFish = entries.sumOf { it.fish }
    val totalBigBite = entries.sumOf { it.bigBite }
    val totalDuration = entries.sumOf { it.durationSec }
    val averageFish = if (entries.isEmpty()) 0 else totalFish / entries.size
    val chart = entries.asReversed().take(7).reversed()
    val maxChart = chart.maxOfOrNull { it.fish }?.coerceAtLeast(1) ?: 1
    val card = Modifier
        .clip(shape)
        .background(palette.surface2, shape)
        .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HistoryMetricCard("Ikan", totalFish.toString(), Modifier.weight(1f))
            HistoryMetricCard("Sesi", entries.size.toString(), Modifier.weight(1f))
            HistoryMetricCard("Big bite", totalBigBite.toString(), Modifier.weight(1f))
            HistoryMetricCard("Rata-rata", averageFish.toString(), Modifier.weight(1f))
        }

        Row(card.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Tangkapan per sesi", color = palette.onSurface, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().height(92.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    if (chart.isEmpty()) {
                        Text("Belum ada data sesi", color = palette.onSurface2, fontSize = 11.sp)
                    } else {
                        chart.forEach { entry ->
                            Column(
                                Modifier.weight(1f).fillMaxHeight(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                Text(entry.fish.toString(), color = palette.onSurface2, fontSize = 9.sp, maxLines = 1)
                                Box(
                                    Modifier
                                        .fillMaxWidth(0.72f)
                                        .height((56f * entry.fish / maxChart).coerceAtLeast(6f).dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(palette.onSurface),
                                )
                                Text(formatHistoryDate(entry.endedAt).substringBefore(','), color = palette.onSurface2, fontSize = 9.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${PillFormatting.formatTime(totalDuration, PillTimerFormat.WORDS)}", color = palette.onSurface, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                Text("total waktu", color = palette.onSurface2, fontSize = 10.sp)
            }
        }

        BoxWithConstraints(card.fillMaxWidth().padding(12.dp)) {
            val weeks = (maxWidth.value / 16f).toInt().coerceIn(4, 24)
            val dayCount = weeks * 7
            val ageDays = entries.groupingBy { entry ->
                ((System.currentTimeMillis() - entry.endedAt) / 86_400_000L).toInt().coerceAtLeast(0)
            }.eachCount()
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Aktivitas", color = palette.onSurface, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(dayCount) { index ->
                        val age = dayCount - 1 - index
                        val count = ageDays[age] ?: 0
                        val level = count.coerceIn(0, 4)
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    when (level) {
                                        0 -> palette.surface
                                        1 -> palette.outline.copy(alpha = 0.6f)
                                        2 -> palette.onSurface2.copy(alpha = 0.45f)
                                        3 -> palette.onSurface2.copy(alpha = 0.7f)
                                        else -> palette.onSurface
                                    },
                                ),
                        )
                    }
                }
                Text("${entries.size} sesi tersimpan dalam ${weeks} minggu terakhir", color = palette.onSurface2, fontSize = 10.sp)
            }
        }

        Row(
            card.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Sesi", color = palette.onSurface, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                Text(if (entries.isEmpty()) "Belum ada sesi" else "${entries.size} sesi terakhir", color = palette.onSurface2, fontSize = 10.sp)
            }
            ClearHistoryButton(onClick = onClear)
        }
        if (entries.isEmpty()) {
            Text(
                "Sesi dicatat saat capture dihentikan. Mulai capture, nyalakan bot, lalu hentikan capture.",
                color = palette.onSurface2,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        } else {
            entries.take(8).forEach { entry ->
                Row(
                    card.fillMaxWidth().padding(start = 12.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(formatHistoryDate(entry.endedAt), color = palette.onSurface, fontSize = OverlayTokens.SETTING_LABEL_SP.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        Text(
                            "${PillFormatting.formatTime(entry.durationSec, PillTimerFormat.WORDS)} · ${entry.casts} lempar · ${entry.bigBite} big bite",
                            color = palette.onSurface2,
                            fontSize = OverlayTokens.SETTING_DETAIL_SP.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    ValueChip("${entry.fish} ikan")
                }
            }
        }
    }
}

@Composable
private fun HistoryMetricCard(label: String, value: String, modifier: Modifier) {
    val palette = LocalOverlayPalette.current
    val shape = RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp)
    Column(
        modifier.clip(shape).background(palette.surface2, shape).border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(value, color = palette.onSurface, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Text(label, color = palette.onSurface2, fontSize = 10.sp, maxLines = 1)
    }
}

private fun formatHistoryDate(timestampMs: Long): String =
    SimpleDateFormat("d MMM, HH.mm", Locale("id", "ID")).format(Date(timestampMs))

@Composable
private fun ClearHistoryButton(onClick: () -> Unit) {
    val palette = LocalOverlayPalette.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(OverlayTokens.BUTTON_RADIUS_DP.dp)
    Box(
        Modifier
            .heightIn(min = OverlayTokens.TOUCH_TARGET_DP.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = "Hapus riwayat" }
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "Hapus",
            color = palette.onSurface,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier
                .clip(shape)
                .background(palette.surface, shape)
                .border(OverlayTokens.TILE_BORDER_DP.dp, palette.outline, shape)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun PanelSettings(
    ui: OverlayUi,
    panel: PanelState,
    screenWidthDp: Float,
    screenHeightDp: Float,
    onLive: (PanelState) -> Unit,
    onCommit: (PanelState) -> Unit,
    onAnimations: (Boolean) -> Unit,
    onVibration: (Boolean) -> Unit,
    onLiquidGlass: (Boolean) -> Unit,
    onBlur: (Int) -> Unit,
) {
    val palette = LocalOverlayPalette.current
    // Layar sempit bisa lebih kecil dari batas minimum; slider tetap butuh rentang sah.
    val maxWidth = OverlayMetrics.panelWidthDp(screenWidthDp, Float.MAX_VALUE)
        .coerceAtLeast(OverlayTokens.PANEL_WIDTH_MIN_DP.toFloat())
    val maxHeight = OverlayMetrics.panelHeightDp(screenHeightDp, Float.MAX_VALUE)
        .coerceAtLeast(OverlayTokens.PANEL_HEIGHT_MIN_DP.toFloat())
    SettingsCaption("TAMPILAN")
    PanelSlider(
        label = "Skala UI",
        value = panel.uiScale.coerceIn(OverlayTokens.UI_SCALE_MIN, OverlayTokens.UI_SCALE_MAX),
        min = OverlayTokens.UI_SCALE_MIN,
        max = OverlayTokens.UI_SCALE_MAX,
        step = OverlayTokens.UI_SCALE_STEP,
        suffix = "%",
        onChange = { onLive(panel.copy(uiScale = it)) },
        onCommit = { onCommit(panel) },
    )
    Text(
        "Warna panel",
        color = palette.onSurface2,
        fontSize = 12.sp,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 2.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PanelColor.entries.forEach { color ->
            PanelColorCard(
                color = color,
                selected = panel.color == color,
                modifier = Modifier.weight(1f),
                onClick = { onCommit(panel.copy(color = color)) },
            )
        }
    }
    PanelSlider(
        label = "Transparansi",
        value = panel.transparency,
        min = OverlayTokens.PANEL_TRANSPARENCY_MIN,
        max = OverlayTokens.PANEL_TRANSPARENCY_MAX,
        step = 2,
        suffix = "%",
        onChange = { onLive(panel.copy(transparency = it)) },
        onCommit = { onCommit(panel) },
    )
    BlurSetting(ui, onBlur)
    PanelSlider(
        label = "Sudut",
        value = panel.radiusDp,
        min = OverlayTokens.PANEL_RADIUS_MIN_DP,
        max = OverlayTokens.PANEL_RADIUS_MAX_DP,
        step = 2,
        suffix = " dp",
        onChange = { onLive(panel.copy(radiusDp = it)) },
        onCommit = { onCommit(panel) },
    )
    SettingsCaption("UKURAN PANEL")
    PanelSlider(
        label = "Lebar",
        value = panel.widthDp.coerceIn(OverlayTokens.PANEL_WIDTH_MIN_DP, maxWidth.roundToInt()),
        min = OverlayTokens.PANEL_WIDTH_MIN_DP,
        max = maxWidth.roundToInt(),
        step = 10,
        suffix = " dp",
        enabled = !panel.locked,
        onChange = { onLive(panel.copy(widthDp = it)) },
        onCommit = { onCommit(panel) },
    )
    PanelSlider(
        label = "Tinggi",
        value = panel.heightDp.coerceIn(OverlayTokens.PANEL_HEIGHT_MIN_DP, maxHeight.roundToInt()),
        min = OverlayTokens.PANEL_HEIGHT_MIN_DP,
        max = maxHeight.roundToInt(),
        step = 10,
        suffix = " dp",
        enabled = !panel.locked,
        onChange = { onLive(panel.copy(heightDp = it)) },
        onCommit = { onCommit(panel) },
    )
    SettingRow("Kunci ukuran", "Cegah ukuran panel berubah tidak sengaja") {
        FishSwitch(
            checked = panel.locked,
            onCheckedChange = { onCommit(panel.copy(locked = it)) },
            description = "Kunci ukuran",
        )
    }
    Text(
        "Seret sudut kanan bawah panel untuk mengubah ukuran dengan bebas.",
        color = palette.onSurface2,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
    SettingsCaption("INTERAKSI")
    SettingRow("Animasi", "Gerak saat buka dan tutup") {
        FishSwitch(ui.settings.animations, onAnimations, description = "Animasi")
    }
    SettingRow("Getar", "Umpan getar saat menempel dan menekan") {
        FishSwitch(ui.settings.vibration, onVibration, description = "Getar")
    }
    SettingRow("Atur ulang panel", "Kembali ke ukuran dan warna awal") {
        FishButton(
            label = "Reset",
            variant = FishButtonVariant.SECONDARY,
            compact = true,
            onClick = {
                val next = panel.copy(
                    color = PanelColor.KREM,
                    transparency = OverlayTokens.PANEL_TRANSPARENCY_DEFAULT,
                    radiusDp = OverlayTokens.PANEL_RADIUS_DP,
                ).let {
                    if (panel.locked) it else it.copy(
                        widthDp = OverlayTokens.PANEL_WIDTH_DP,
                        heightDp = OverlayTokens.PANEL_HEIGHT_DP,
                    )
                }
                onCommit(next)
            },
        )
    }
}

@Composable
private fun PanelSlider(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    step: Int,
    suffix: String,
    enabled: Boolean = true,
    onChange: (Int) -> Unit,
    onCommit: () -> Unit,
) {
    val palette = LocalOverlayPalette.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp))
            .background(palette.surface2)
            .border(
                OverlayTokens.TILE_BORDER_DP.dp,
                palette.outline,
                RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp),
            )
            .padding(horizontal = 12.dp, vertical = 2.dp),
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
            )
            ValueChip("$value$suffix")
        }
        FishSlider(
            value = value,
            onValueChange = onChange,
            onCommit = onCommit,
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
private fun PanelColorCard(
    color: PanelColor,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(OverlayTokens.TILE_RADIUS_DP.dp)
    Box(
        modifier = modifier
            .heightIn(min = 60.dp)
            .clip(shape)
            .background(color.surface, shape)
            .border(
                OverlayTokens.TILE_BORDER_DP.dp,
                if (selected) FishTokens.Accent else color.line,
                shape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics {
                contentDescription = "Warna ${color.label}"
                stateDescription = if (selected) "Dipilih" else "Tidak dipilih"
            }
            .padding(6.dp),
    ) {
        Column(Modifier.align(Alignment.BottomStart)) {
            Box(
                Modifier
                    .fillMaxWidth(0.9f)
                    .height(6.dp)
                    .background(color.row, RoundedCornerShape(3.dp)),
            )
            Spacer(Modifier.height(3.dp))
            Box(
                Modifier
                    .fillMaxWidth(0.55f)
                    .height(6.dp)
                    .background(color.row, RoundedCornerShape(3.dp)),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                color.label,
                color = FishTokens.Text,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
        }
        if (selected) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(OverlayTokens.THEME_CARD_CHECK_DP.dp)
                    .background(FishTokens.Accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = "Dipilih",
                    tint = FishTokens.OnAccent,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

/** Handle 40 dp: lebar/tinggi = 2 x jarak jari ke pusat panel. */
@Composable
private fun ResizeHandle(
    panel: PanelState,
    onLive: (PanelState) -> Unit,
    onCommit: (PanelState) -> Unit,
    onResizing: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOverlayPalette.current
    val density = LocalDensity.current
    val view = LocalView.current
    val currentPanel by rememberUpdatedState(panel)
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier = modifier
            .size(OverlayTokens.PANEL_HANDLE_DP.dp)
            .onGloballyPositioned { origin = it.localToWindow(Offset.Zero) }
            .pointerInput(panel.locked) {
                if (panel.locked) return@pointerInput
                val maxWidth = OverlayMetrics.panelWidthDp(
                    with(density) { view.width.toDp().value },
                    Float.MAX_VALUE,
                ).roundToInt().coerceAtLeast(OverlayTokens.PANEL_WIDTH_MIN_DP)
                val maxHeight = OverlayMetrics.panelHeightDp(
                    with(density) { view.height.toDp().value },
                    Float.MAX_VALUE,
                ).roundToInt().coerceAtLeast(OverlayTokens.PANEL_HEIGHT_MIN_DP)
                var latest = currentPanel
                detectDragGestures(
                    onDragStart = {
                        latest = currentPanel
                        onResizing(true)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val x = origin.x + change.position.x
                        val y = origin.y + change.position.y
                        val width = (2f * abs(x - view.width / 2f)).toDpValue(density)
                        val height = (2f * abs(y - view.height / 2f)).toDpValue(density)
                        latest = latest.copy(
                            widthDp = width.coerceIn(OverlayTokens.PANEL_WIDTH_MIN_DP, maxWidth),
                            heightDp = height.coerceIn(
                                OverlayTokens.PANEL_HEIGHT_MIN_DP,
                                maxHeight,
                            ),
                        )
                        onLive(latest)
                    },
                    onDragEnd = {
                        onResizing(false)
                        onCommit(latest)
                    },
                    onDragCancel = { onResizing(false) },
                )
            }
            .semantics { contentDescription = "Ubah ukuran panel" },
        contentAlignment = Alignment.BottomEnd,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_resize),
            contentDescription = null,
            tint = palette.onSurface2,
            modifier = Modifier
                .padding(8.dp)
                .size(16.dp),
        )
    }
}

private fun Float.toDpValue(density: androidx.compose.ui.unit.Density): Int =
    with(density) { this@toDpValue.toDp().value.roundToInt() }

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
            .background(FishTokens.Scrim)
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
                .shadow(10.dp, RoundedCornerShape(OverlayTokens.PANEL_RADIUS_DP.dp))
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
