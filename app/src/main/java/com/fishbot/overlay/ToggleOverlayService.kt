package com.fishbot.overlay

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Choreographer
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.fishbot.BuildConfig
import com.fishbot.R
import com.fishbot.capture.CaptureBus
import com.fishbot.capture.CaptureService
import com.fishbot.control.AutoFeatures
import com.fishbot.control.BigBiteTuning
import com.fishbot.control.BotSettings
import com.fishbot.control.FeaturePrefs
import com.fishbot.control.FeatureSettings
import com.fishbot.control.FishingMode
import com.fishbot.control.SessionClock
import com.fishbot.control.Session
import com.fishbot.glass.BatteryMonitor
import com.fishbot.glass.GlassBatteryPolicy
import com.fishbot.glass.GlassPrefs
import com.fishbot.input.BackendManager
import com.fishbot.ui.CaptureRequestActivity
import com.fishbot.ui.release.ReleasePrefs
import com.fishbot.ui.release.Roi
import com.fishbot.vision.BagDetector
import com.fishbot.vision.ButtonDetector
import com.fishbot.vision.Frame
import com.fishbot.vision.GameState
import com.fishbot.vision.NormPoint
import com.fishbot.vision.NormRect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.roundToInt

class ToggleOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val owner = OverlayOwner()
    private val overlayPrefs by lazy { OverlayPrefs(this) }
    private val featurePrefs by lazy { FeaturePrefs(this) }
    private val releasePrefs by lazy { ReleasePrefs(this) }
    private val panelPrefs by lazy { PanelPrefs(this) }
    private val glassPrefs by lazy { GlassPrefs(this) }
    private val batteryMonitor by lazy { BatteryMonitor(this) }
    private var glassUserEnabled = true
    private var glassActive = true
    private var glassNote: String? = null

    private val ui = kotlinx.coroutines.flow.MutableStateFlow(OverlayUi())
    private val phase = kotlinx.coroutines.flow.MutableStateFlow(MenuPhase.Closed)
    private val editorBlurActive = kotlinx.coroutines.flow.MutableStateFlow(false)
    private val editorBlurListener = object : java.util.function.Consumer<Boolean> {
        override fun accept(enabled: Boolean) {
            handler.post { updateEditorBlurAvailability(enabled) }
        }
    }
    private val menuBlurListener = object : java.util.function.Consumer<Boolean> {
        override fun accept(@Suppress("UNUSED_PARAMETER") enabled: Boolean) {
            handler.post { refreshUi() }
        }
    }
    private var settings = OverlaySettings()
    private var pillConfig = PillConfig()
    private var captureHistory: List<CaptureHistoryEntry> = emptyList()
    private var placement = PillPlacement()
    private var panelState = PanelState()
    private var onOffStartedAt = 0L
    private var onOffFrozenMs = 0L
    private var onOffWasRunning = false
    private val countdown = CountdownState()
    private var autoStopSeenFish = 0

    private var pillHost: PillTouchHost? = null
    private var pillView: ComposeView? = null
    private var pillParams: WindowManager.LayoutParams? = null
    private var menuView: ComposeView? = null
    private var menuParams: WindowManager.LayoutParams? = null
    private var panelBlurActive = false
    private var panelBlurRadius = -1
    private var menuBlurListenerRegistered = false
    private var editorView: ComposeView? = null
    private var editorParams: WindowManager.LayoutParams? = null
    private var editorTransitionAnimator: ValueAnimator? = null
    private var editorTransitionProgress = 0f
    private var editorClosing = false
    private var editorBlurListenerRegistered = false

    private var pillLayoutPosted = false
    private var pillRelayoutGeneration = 0
    private var lastPillLayoutKey: String? = null
    private var lastPillLoggedSize: Pair<Int, Int>? = null
    private var pillSnapAnimator: ValueAnimator? = null
    private var initialPositioned = false
    private var draggingPill = false
    private var dragStartX = 0
    private var dragStartY = 0
    private var lastDx = 0f
    private var lastDy = 0f

    private var fadeJob: Runnable? = null
    private var messageView: TextView? = null
    private var messageJob: Job? = null
    private var ringView: HudRingView? = null
    private var ringAnimator: ValueAnimator? = null

    private var detectingHud = false
    private var lastStage: GameState? = null
    private var lastFishCount: Int = -1
    private var lastBagFull = false
    private var wasCaptureRunning = false
    private var bigBitePassThrough = false

    private val ticker = object : Runnable {
        override fun run() {
            checkAutoStop(SystemClock.elapsedRealtime())
            refreshUi()
            handler.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        CaptureBus.overlayRunning.value = true
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        owner.start()
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        batteryMonitor.start()
        scope.launch {
            combine(glassPrefs.enabled, batteryMonitor.state) { user, battery ->
                Triple(
                    user,
                    GlassBatteryPolicy.isEffective(user, battery),
                    GlassBatteryPolicy.autoOffReason(battery),
                )
            }.collect { (user, active, note) ->
                glassUserEnabled = user
                glassActive = active
                glassNote = note
                refreshUi()
            }
        }
        scope.launch {
            val features = featurePrefs.load()
            FeatureSettings.apply(features)
            settings = overlayPrefs.loadSettings(defaultBlurDp())
            pillConfig = overlayPrefs.loadPillConfig(settings)
            PillAlertRuntime.config = pillConfig
            captureHistory = runCatching { overlayPrefs.loadCaptureHistory() }
                .getOrDefault(emptyList())
            CaptureHistoryBus.entries.value = captureHistory
            placement = overlayPrefs.loadPlacement(isPortrait())
            panelState = runCatching { panelPrefs.load() }.getOrDefault(PanelState())
            val savedDelay = runCatching { releasePrefs.delayMs() }
                .getOrDefault(OverlayTokens.DEFAULT_DELAY_MS)
            BotSettings.castDelay.value = savedDelay.coerceIn(
                OverlayTokens.DELAY_MIN_MS,
                OverlayTokens.DELAY_MAX_MS,
            ).toLong()
            refreshUi()
            showPill()
            handler.post(ticker)
        }
        scope.launch {
            CaptureBus.running.collect { running ->
                val captureNow = SystemClock.elapsedRealtime()
                if (wasCaptureRunning && !running && BotSettings.running &&
                    BotSettings.error == null
                ) {
                    BotSettings.error = "Capture terputus"
                }
                if (running) {
                    lastStage = null
                    BotSettings.error = null
                } else if (wasCaptureRunning) {
                    onOffStartedAt = 0L
                    onOffFrozenMs = 0L
                    onOffWasRunning = false
                }
                if (wasCaptureRunning != running) {
                    countdown.onCaptureReset(captureNow, BotSettings.running)
                    autoStopSeenFish = Session.fish
                }
                wasCaptureRunning = running
                refreshUi()
            }
        }
        scope.launch {
            BotSettings.castDelay.collect { refreshUi() }
        }
        scope.launch {
            CaptureBus.preview.collect { preview ->
                val state = if (preview?.bigBiteActive == true) {
                    GameState.BIG_BITE
                } else {
                    preview?.state
                }
                // Hitungan ikan diurus CaptureService sebagai event popup RESULT
                // terkonfirmasi; overlay hanya menyegarkan tampilan.
                if (state != lastStage || Session.fish != lastFishCount) refreshUi()
                lastStage = state
                lastFishCount = Session.fish
            }
        }
        scope.launch {
            CaptureBus.bigBiteTapping.collect { applyBigBitePassThrough(it) }
        }
        scope.launch {
            CaptureHistoryBus.entries.collect { entries ->
                if (entries != captureHistory) {
                    captureHistory = entries
                    refreshUi()
                }
            }
        }
    }

    /**
     * Saat rantai tap big bite jalan, pil (dan menu kalau terbuka) disembunyikan
     * dan dibuat tidak bisa menerima sentuhan, supaya ketukan jatuh ke game.
     */
    private fun applyBigBitePassThrough(active: Boolean) {
        if (bigBitePassThrough == active) {
            // Pertahankan sinyal siap bila collector memancarkan ulang state aktif.
            if (active) CaptureBus.bigBitePassThroughReady.value = true
            return
        }
        bigBitePassThrough = active
        if (active) {
            if (phase.value != MenuPhase.Closed) finishMenuImmediately()
            removeFade()
            val host = pillHost
            val params = pillParams
            if (host != null && params != null) {
                host.visibility = View.GONE
                params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                runCatching { windowManager.updateViewLayout(host, params) }
            }
            // Sinyalkan ke thread capture bahwa overlay sudah tidak menutupi
            // area tap. Jangan diset sebelum visibilitas + NOT_TOUCHABLE dikirim.
            CaptureBus.bigBitePassThroughReady.value = true
        } else {
            CaptureBus.bigBitePassThroughReady.value = false
            val host = pillHost
            val params = pillParams
            if (host == null || params == null) return
            host.visibility = View.VISIBLE
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            runCatching { windowManager.updateViewLayout(host, params) }
            scheduleFade()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        scope.launch {
            if (phase.value != MenuPhase.Closed) finishMenuImmediately()
            stopPillSnap()
            settings = overlayPrefs.loadSettings(defaultBlurDp())
            pillConfig = overlayPrefs.loadPillConfig(settings)
            PillAlertRuntime.config = pillConfig
            placement = overlayPrefs.loadPlacement(
                newConfig.orientation == Configuration.ORIENTATION_PORTRAIT,
            )
            initialPositioned = false
            refreshUi()
            applyPlacement()
            schedulePillRelayout()
            scheduleFade()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        batteryMonitor.stop()
        stopPillSnap()
        removeFade()
        ringAnimator?.cancel()
        removeRing()
        removeMessage()
        removeEditorImmediately(restorePanel = false)
        removeMenu()
        removePill()
        PillAlertRuntime.config = null
        CaptureBus.analysisPaused.value = false
        CaptureBus.analysisLowPriority.value = false
        CaptureBus.overlayRunning.value = false
        owner.destroy()
        super.onDestroy()
    }

    private fun overlayView(content: @androidx.compose.runtime.Composable () -> Unit): ComposeView =
        ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent(content)
        }

    private fun showPill() {
        if (pillHost != null || detectingHud) return
        val view = overlayView {
            val snapshot by ui.collectAsState()
            OverlayThemeProvider(
                theme = snapshot.settings.theme,
                motion = snapshot.settings.animations && systemMotionEnabled(),
            ) {
                val baseDensity = LocalDensity.current
                val scale = OverlayMetrics.uiScaleFactor(snapshot.panel.uiScale)
                val scaledDensity = remember(baseDensity, scale) {
                    Density(
                        density = baseDensity.density * scale,
                        fontScale = baseDensity.fontScale,
                    )
                }
                CompositionLocalProvider(LocalDensity provides scaledDensity) {
                    FloatingPill(
                        ui = snapshot,
                        onToggleBot = { toggleBot() },
                        onOpenMenu = { openMenu() },
                    )
                }
            }
        }
        val host = PillTouchHost(
            this,
            dp(OverlayTokens.PILL_DRAG_SLOP_DP).toFloat(),
            pillTouchListener,
        ).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            addView(
                view,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
        lastPillLayoutKey = null
        lastPillLoggedSize = null
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = placement.x.coerceAtLeast(0)
            y = placement.y.coerceAtLeast(0)
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        windowManager.addView(host, params)
        pillHost = host
        pillView = view
        pillParams = params
        host.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            onPillLayoutChanged()
        }
        host.post { onPillLayoutChanged() }
        scheduleFade()
    }

    private fun removePill() {
        stopPillSnap()
        removeFade()
        val view = pillHost ?: return
        runCatching { windowManager.removeView(view) }
        pillHost = null
        pillView = null
        pillParams = null
        initialPositioned = false
        lastPillLayoutKey = null
        lastPillLoggedSize = null
        pillRelayoutGeneration++
    }

    private fun onPillLayoutChanged() {
        val host = pillHost ?: return
        if (host.width <= 0 || host.height <= 0) return
        val size = host.width to host.height
        if (size != lastPillLoggedSize) {
            lastPillLoggedSize = size
            Log.d("FishBot", "pill window ${host.width}x${host.height}px")
        }
        if (!initialPositioned) {
            initialPositioned = true
            applyPlacement()
        } else {
            keepPillAnchor()
        }
    }

    private fun applyPlacement() {
        val host = pillHost ?: return
        val params = pillParams ?: return
        val width = host.width
        val height = host.height
        if (width <= 0 || height <= 0) return
        val (screenW, screenH) = screenSize()
        val snap = placement.snap
        val x = when {
            snap != null -> OverlayMath.snappedX(
                snap,
                width,
                screenW,
                dp(OverlayTokens.PILL_EDGE_MARGIN_DP),
            )
            placement.x >= 0 -> placement.x
            else -> OverlayMath.snappedX(
                PillSnap.RIGHT,
                width,
                screenW,
                dp(OverlayTokens.PILL_EDGE_MARGIN_DP),
            )
        }
        val y = if (placement.y >= 0) placement.y else OverlayMath.defaultPillY(screenH, height)
        val clamped = OverlayMath.clampPillPosition(x, y, width, height, screenW, screenH)
        params.x = clamped.x
        params.y = clamped.y
        updatePillNow()
    }

    private fun keepPillAnchor() {
        val host = pillHost ?: return
        val params = pillParams ?: return
        if (host.width <= 0 || host.height <= 0) return
        val (screenW, screenH) = screenSize()
        val snap = placement.snap
        val targetX = if (snap != null) {
            OverlayMath.snappedX(
                snap,
                host.width,
                screenW,
                dp(OverlayTokens.PILL_EDGE_MARGIN_DP),
            )
        } else {
            params.x
        }
        val clamped = OverlayMath.clampPillPosition(
            targetX,
            params.y,
            host.width,
            host.height,
            screenW,
            screenH,
        )
        if (clamped.x != params.x || clamped.y != params.y) {
            params.x = clamped.x
            params.y = clamped.y
            schedulePillLayout()
        }
    }

    private fun schedulePillLayout() {
        if (pillLayoutPosted) return
        pillLayoutPosted = true
        Choreographer.getInstance().postFrameCallback {
            pillLayoutPosted = false
            updatePillNow()
        }
    }

    private fun updatePillNow() {
        val view = pillHost ?: return
        val params = pillParams ?: return
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    /**
     * Konten pil boleh berubah lebar (preset, chip statistik, timer, ukuran pil).
     * Paksa Compose mengukur ulang seluruh anak dengan window WRAP_CONTENT,
     * kirim ulang layout ke WindowManager, lalu jepit posisi ke dalam layar.
     */
    private fun schedulePillRelayout() {
        val host = pillHost ?: return
        val params = pillParams ?: return
        pillRelayoutGeneration++
        val generation = pillRelayoutGeneration
        params.width = WindowManager.LayoutParams.WRAP_CONTENT
        params.height = WindowManager.LayoutParams.WRAP_CONTENT
        pillView?.requestLayout()
        host.requestLayout()
        updatePillNow()
        Choreographer.getInstance().postFrameCallback {
            if (pillHost !== host || generation != pillRelayoutGeneration) return@postFrameCallback
            pillView?.requestLayout()
            host.requestLayout()
            updatePillNow()
            host.post {
                if (pillHost !== host || generation != pillRelayoutGeneration) return@post
                keepPillAnchor()
                updatePillNow()
            }
        }
    }

    /** Sidik konten yang memengaruhi lebar pil; angka timer disamakan agar tidak tiap detik. */
    private fun pillLayoutKey(ui: OverlayUi): String {
        val config = ui.pillConfig
        val activeMs = if (config.timerMode == PillTimerMode.PER_SESSION) {
            ui.elapsedMs
        } else {
            ui.onOffElapsedMs
        }
        val timerShape = PillFormatting.timerText(
            activeMs,
            config,
            ui.countdownRemainingMs,
        ).map { if (it.isDigit()) '0' else it }.joinToString("")
        val live = ui.botRunning || ui.bagFull || ui.errorText != null
        val activeSeconds = PillFormatting.activeSeconds(activeMs)
        val chipText = if (live && config.showStats) {
            config.selectedChips().joinToString(",") { chip ->
                PillFormatting.chipValue(
                    chip = chip,
                    fish = ui.fishCount,
                    casts = ui.casts,
                    bigBite = ui.bigBiteCount,
                    activeSeconds = activeSeconds,
                    config = config,
                )
            }
        } else {
            ""
        }
        return listOf(
            config,
            ui.settings.pillSize,
            ui.botRunning,
            ui.bagFull,
            ui.errorText,
            ui.stageLabel,
            timerShape,
            chipText,
        ).joinToString("|")
    }

    private val pillTouchListener = object : PillTouchHost.Listener {
        override fun onPillTouchStart() {
            markPillTouched()
        }

        override fun onPillDragStart() {
            val params = pillParams ?: return
            stopPillSnap()
            draggingPill = true
            dragStartX = params.x
            dragStartY = params.y
            lastDx = 0f
            lastDy = 0f
            Log.d("GESTURE", "GESTURE pill DOWN decision=GESER")
        }

        override fun onPillDrag(dx: Float, dy: Float) {
            if (!draggingPill) return
            val host = pillHost ?: return
            val params = pillParams ?: return
            val (screenW, screenH) = screenSize()
            lastDx = dx
            lastDy = dy
            val clamped = OverlayMath.clampPillPosition(
                (dragStartX + dx).toInt(),
                (dragStartY + dy).toInt(),
                host.width,
                host.height,
                screenW,
                screenH,
            )
            params.x = clamped.x
            params.y = clamped.y
            schedulePillLayout()
        }

        override fun onPillDragEnd() {
            if (!draggingPill) return
            draggingPill = false
            finishPillDrag()
        }

        override fun onPillDragCancel() {
            if (!draggingPill) return
            draggingPill = false
            finishPillDrag()
        }

        override fun onPillTouchEnd() {
            scheduleFade()
        }
    }

    private fun finishPillDrag() {
        val host = pillHost ?: return
        val params = pillParams ?: return
        val (screenW, _) = screenSize()
        val snap = OverlayMath.snapSide(
            params.x,
            host.width,
            screenW,
            dp(OverlayTokens.PILL_SNAP_ZONE_DP),
        )
        placement = placement.copy(x = params.x, y = params.y, snap = snap)
        Log.d(
            "GESTURE",
            "GESTURE pill UP dx=${lastDx / resources.displayMetrics.density}dp " +
                "dy=${lastDy / resources.displayMetrics.density}dp " +
                "decision=${if (snap == null) "TAHAN" else "SNAP-${snap.name}"}",
        )
        if (snap == null) {
            persistPlacement()
            scheduleFade()
            return
        }
        vibratePill()
        val target = OverlayMath.snappedX(
            snap,
            host.width,
            screenW,
            dp(OverlayTokens.PILL_EDGE_MARGIN_DP),
        )
        stopPillSnap()
        if (!motionEnabled() || target == params.x) {
            params.x = target
            updatePillNow()
            persistPlacement()
            scheduleFade()
            return
        }
        val start = params.x
        val animator = ValueAnimator.ofInt(start, target).setDuration(OverlayTokens.PILL_SNAP_MS)
        animator.interpolator = android.view.animation.PathInterpolator(0.22f, 1f, 0.36f, 1f)
        animator.addUpdateListener {
            params.x = it.animatedValue as Int
            schedulePillLayout()
        }
        animator.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                if (pillSnapAnimator !== animation) return
                pillSnapAnimator = null
                params.x = target
                updatePillNow()
                placement = placement.copy(x = params.x)
                persistPlacement()
                scheduleFade()
            }
        })
        pillSnapAnimator = animator
        animator.start()
    }

    private fun stopPillSnap() {
        val animator = pillSnapAnimator
        pillSnapAnimator = null
        animator?.cancel()
    }

    private fun markPillTouched() {
        removeFade()
        val host = pillHost ?: return
        host.animate().cancel()
        host.alpha = 1f
    }

    private fun scheduleFade() {
        removeFade()
        if (!settings.fadeIdle || Session.bagFull || phase.value != MenuPhase.Closed || detectingHud) {
            pillHost?.alpha = 1f
            return
        }
        val runnable = Runnable {
            if (settings.fadeIdle && !Session.bagFull &&
                phase.value == MenuPhase.Closed && !detectingHud
            ) {
                val host = pillHost ?: return@Runnable
                if (motionEnabled()) {
                    host.animate()
                        .alpha(OverlayTokens.PILL_FADE_ALPHA)
                        .setDuration(OverlayTokens.PILL_FADE_MS)
                        .start()
                } else {
                    host.alpha = OverlayTokens.PILL_FADE_ALPHA
                }
            }
        }
        fadeJob = runnable
        handler.postDelayed(runnable, OverlayTokens.PILL_IDLE_MS)
    }

    private fun removeFade() {
        fadeJob?.let { handler.removeCallbacks(it) }
        fadeJob = null
    }

    private fun persistPlacement() {
        val snapshot = placement
        val portrait = isPortrait()
        scope.launch { runCatching { overlayPrefs.savePlacement(portrait, snapshot) } }
    }

    private fun vibratePill() {
        if (!settings.vibration) return
        pillHost?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun openMenu() {
        if (phase.value != MenuPhase.Closed || detectingHud) return
        markPillTouched()
        removeFade()
        val view = overlayView {
            val snapshot by ui.collectAsState()
            val currentPhase by phase.collectAsState()
            OverlayThemeProvider(
                theme = snapshot.settings.theme,
                motion = snapshot.settings.animations && systemMotionEnabled(),
            ) {
                OverlayMenu(
                    ui = snapshot,
                    phase = currentPhase,
                    onOpenFinished = {
                        if (phase.value == MenuPhase.Opening) {
                            phase.value = MenuPhase.Open
                            refreshUi()
                        }
                    },
                    onCloseFinished = { finishMenuClose() },
                    onClose = { closeMenu() },
                    onToggleBot = { toggleBot() },
                    onToggleCapture = { toggleCapture() },
                    onHudDetect = { detectHud() },
                    onBagDetect = { detectBagHud() },
                    onTheme = { theme -> updateSettings { it.copy(theme = theme) } },
                    onAnimations = { value -> updateSettings { it.copy(animations = value) } },
                    onVibration = { value -> updateSettings { it.copy(vibration = value) } },
                    onLiquidGlass = { value -> setLiquidGlass(value) },
                    onBlur = { value -> updateSettings { it.copy(blurDp = value) } },
                    onPillSize = { value -> updateSettings { it.copy(pillSize = value) } },
                    onShowTimer = { value -> updatePillConfig { it.copy(showTimer = value) } },
                    onShowStats = { value -> updatePillConfig { it.copy(showStats = value) } },
                    onShowBot = { value -> updatePillConfig { it.copy(showBot = value) } },
                    onFadeIdle = { value -> updateSettings { it.copy(fadeIdle = value) } },
                    onPanel = { updatePanel(it) },
                    onDelay = { setDelay(it) },
                    onMode = { setMode(it) },
                    onBigBiteAutoTap = { setBigBiteAutoTap(it) },
                    onBigBiteVibrate = { setBigBiteVibrate(it) },
                    onBigBiteVibrateMs = { setBigBiteVibrateMs(it) },
                    onPillConfig = { next -> updatePillConfig { _ -> next } },
                    onOpenEditor = { openEditor() },
                    onClearHistory = { clearHistory() },
                    onCloseOverlay = { closeEverything() },
                )
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setFitInsetsTypes(0)
        }
        view.isFocusable = true
        view.isFocusableInTouchMode = true
        view.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && phase.value != MenuPhase.Closed) {
                if (event.action == KeyEvent.ACTION_UP) closeMenu()
                true
            } else {
                false
            }
        }
        windowManager.addView(view, params)
        menuView = view
        menuParams = params
        if (Build.VERSION.SDK_INT >= OverlayTokens.BLUR_API) {
            runCatching {
                windowManager.addCrossWindowBlurEnabledListener(menuBlurListener)
                menuBlurListenerRegistered = true
            }
        }
        panelBlurActive = false
        panelBlurRadius = -1
        val panelBlur = applyPanelBlur()
        phase.value = MenuPhase.Opening
        ui.value = ui.value.copy(menuOpen = true, panelBlurActive = panelBlur)
        updateAnalysisPause()
        view.requestFocus()
    }

    private fun closeMenu() {
        if (phase.value != MenuPhase.Opening && phase.value != MenuPhase.Open) return
        phase.value = MenuPhase.Closing
        refreshUi()
    }

    /**
     * Editor berjalan di window overlay sendiri supaya blur-behind hanya
     * berlaku di sana. Panel menu dan pil disembunyikan selama editor terbuka.
     */
    private fun openEditor() {
        if (editorView != null || phase.value == MenuPhase.Closed) return
        removeFade()
        editorClosing = false
        editorTransitionProgress = 0f
        val blurSafe = OverlayBackdropPolicy.safeWithoutCapture(
            BotSettings.running,
            CaptureBus.running.value,
        )
        val blurAvailable = glassActive &&
            OverlayBackdropPolicy.editorBlurActive(blurSupported(), blurSafe)
        editorBlurActive.value = blurAvailable

        // Sembunyikan penuh, bukan ditimpa, agar panel/pil asli tidak terlihat.
        menuView?.visibility = View.GONE
        pillHost?.visibility = View.GONE

        val view = overlayView {
            val snapshot by ui.collectAsState()
            val blurActive by editorBlurActive.collectAsState()
            OverlayThemeProvider(
                theme = snapshot.settings.theme,
                motion = snapshot.settings.animations && systemMotionEnabled(),
            ) {
                PillEditor(
                    initial = snapshot.pillConfig,
                    pillSize = snapshot.settings.pillSize,
                    presets = PillPresets.all,
                    blurActive = blurActive,
                    onConfigChange = { next -> updatePillConfig { _ -> next } },
                    onClose = { closeEditor() },
                )
            }
        }
        view.alpha = 0f
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setFitInsetsTypes(0)
            if (Build.VERSION.SDK_INT >= OverlayTokens.BLUR_API) {
                if (blurAvailable) {
                    flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                }
                setBlurBehindRadius(0)
            }
        }
        view.isFocusable = true
        view.isFocusableInTouchMode = true
        view.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && editorView != null) {
                if (event.action == KeyEvent.ACTION_UP) closeEditor()
                true
            } else {
                false
            }
        }
        editorView = view
        editorParams = params
        windowManager.addView(view, params)
        view.requestFocus()
        if (Build.VERSION.SDK_INT >= OverlayTokens.BLUR_API) {
            runCatching {
                windowManager.addCrossWindowBlurEnabledListener(editorBlurListener)
                editorBlurListenerRegistered = true
            }
        }
        animateEditorTransition(0f, 1f, OverlayTokens.DURATION_BASE_MS)
    }

    private fun closeEditor() {
        if (editorView == null || editorClosing) return
        editorClosing = true
        if (!motionEnabled()) {
            finishCloseEditor()
            return
        }
        animateEditorTransition(
            editorTransitionProgress,
            0f,
            OverlayTokens.DURATION_FAST_MS,
        ) { finishCloseEditor() }
    }

    private fun animateEditorTransition(
        from: Float,
        to: Float,
        durationMs: Int,
        onEnd: (() -> Unit)? = null,
    ) {
        cancelEditorTransition()
        val view = editorView ?: return
        val params = editorParams ?: return
        val duration = if (motionEnabled()) durationMs else 1
        if (!motionEnabled()) {
            editorTransitionProgress = to
            view.alpha = to
            applyEditorBlurRadius(view, params, to)
            onEnd?.invoke()
            return
        }
        val animator = ValueAnimator.ofFloat(from, to)
        animator.duration = duration.toLong().coerceAtLeast(1L)
        animator.interpolator = android.view.animation.PathInterpolator(0.22f, 1f, 0.36f, 1f)
        animator.addUpdateListener { animation ->
            val progress = animation.animatedValue as Float
            editorTransitionProgress = progress
            view.alpha = progress
            applyEditorBlurRadius(view, params, progress)
        }
        animator.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                if (editorTransitionAnimator !== animation) return
                editorTransitionAnimator = null
                editorTransitionProgress = to
                view.alpha = to
                applyEditorBlurRadius(view, params, to)
                onEnd?.invoke()
            }
        })
        editorTransitionAnimator = animator
        animator.start()
    }

    private fun applyEditorBlurRadius(
        view: ComposeView,
        params: WindowManager.LayoutParams,
        progress: Float,
    ) {
        if (Build.VERSION.SDK_INT < OverlayTokens.BLUR_API) return
        val radius = if (editorBlurActive.value) {
            (dp(OverlayTokens.EDITOR_BLUR_RADIUS_DP) * progress).roundToInt()
        } else {
            0
        }
        params.setBlurBehindRadius(radius)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun refreshEditorBlur() {
        if (editorView == null) return
        updateEditorBlurAvailability(blurSupported())
    }

    private fun updateEditorBlurAvailability(available: Boolean) {
        if (editorView == null) return
        val active = glassActive && OverlayBackdropPolicy.editorBlurActive(
            OverlayBackdropPolicy.blurAvailable(Build.VERSION.SDK_INT, available),
            OverlayBackdropPolicy.safeWithoutCapture(
                BotSettings.running,
                CaptureBus.running.value,
            ),
        )
        if (editorBlurActive.value == active) return
        editorBlurActive.value = active
        val view = editorView ?: return
        val params = editorParams ?: return
        if (Build.VERSION.SDK_INT < OverlayTokens.BLUR_API) return
        if (active) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        } else {
            val wasBlur = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND != 0
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
            if (wasBlur) params.setBlurBehindRadius(0)
        }
        applyEditorBlurRadius(view, params, editorTransitionProgress)
        Log.i("FishBot", "editor_blur active=$active")
    }

    /**
     * Blur panel hanya untuk window menu, terpisah dari state blur editor.
     * Saat bot/capture aktif, blur asli dimatikan agar tidak ikut terekam
     * MediaProjection; panel memakai faux glass.
     */
    private fun applyPanelBlur(): Boolean {
        val view = menuView ?: return false
        val params = menuParams ?: return false
        if (Build.VERSION.SDK_INT < OverlayTokens.BLUR_API) return false
        val available = glassActive && blurSupported()
        val safe = OverlayBackdropPolicy.safeWithoutCapture(
            BotSettings.running,
            CaptureBus.running.value,
        )
        val radiusDp = OverlayBackdropPolicy.panelBlurDp(settings.blurDp, available, safe)
        val radiusPx = if (radiusDp > 0) dp(radiusDp) else 0
        val active = radiusPx > 0
        if (active == panelBlurActive && radiusPx == panelBlurRadius) return active
        panelBlurActive = active
        panelBlurRadius = radiusPx
        if (active) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        } else {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
        }
        params.setBlurBehindRadius(radiusPx)
        runCatching { windowManager.updateViewLayout(view, params) }
        Log.i(
            "FishBot",
            "panel_blur active=$active radiusDp=$radiusDp safe=$safe blurDp=${settings.blurDp}",
        )
        return active
    }

    private fun cancelEditorTransition() {
        val animator = editorTransitionAnimator
        editorTransitionAnimator = null
        animator?.cancel()
    }

    private fun finishCloseEditor() {
        removeEditorImmediately(restorePanel = true)
    }

    private fun removeEditorImmediately(restorePanel: Boolean) {
        cancelEditorTransition()
        if (editorBlurListenerRegistered && Build.VERSION.SDK_INT >= OverlayTokens.BLUR_API) {
            runCatching { windowManager.removeCrossWindowBlurEnabledListener(editorBlurListener) }
        }
        editorBlurListenerRegistered = false
        editorClosing = false
        editorTransitionProgress = 0f
        editorBlurActive.value = false
        val view = editorView
        editorView = null
        editorParams = null
        if (view != null) runCatching { windowManager.removeView(view) }
        if (restorePanel) restoreAfterEditor()
    }

    private fun restoreAfterEditor() {
        val menu = menuView
        if (menu != null && phase.value != MenuPhase.Closed) {
            menu.visibility = View.VISIBLE
            menu.requestFocus()
        }
        val pill = pillHost
        if (pill != null && !bigBitePassThrough && !detectingHud) {
            pill.visibility = View.VISIBLE
            scheduleFade()
        }
    }

    private fun finishMenuClose() {
        if (phase.value != MenuPhase.Closing) return
        removeEditorImmediately(restorePanel = false)
        removeMenu()
        phase.value = MenuPhase.Closed
        refreshUi()
        updateAnalysisPause()
        scheduleFade()
    }

    private fun finishMenuImmediately() {
        if (phase.value == MenuPhase.Closed) return
        removeEditorImmediately(restorePanel = false)
        removeMenu()
        phase.value = MenuPhase.Closed
        refreshUi()
        updateAnalysisPause()
        scheduleFade()
    }

    private fun removeMenu() {
        if (menuBlurListenerRegistered && Build.VERSION.SDK_INT >= OverlayTokens.BLUR_API) {
            runCatching { windowManager.removeCrossWindowBlurEnabledListener(menuBlurListener) }
        }
        menuBlurListenerRegistered = false
        panelBlurActive = false
        panelBlurRadius = -1
        menuParams = null
        val view = menuView ?: return
        menuView = null
        runCatching { windowManager.removeView(view) }
    }

    private fun updateSettings(transform: (OverlaySettings) -> OverlaySettings) {
        settings = transform(settings)
        refreshUi()
        scope.launch { runCatching { overlayPrefs.saveSettings(settings) } }
        if (settings.fadeIdle) scheduleFade() else {
            removeFade()
            pillHost?.alpha = 1f
        }
    }

    private fun updatePillConfig(transform: (PillConfig) -> PillConfig) {
        val next = transform(pillConfig).normalized()
        if (next == pillConfig) return
        pillConfig = next
        PillAlertRuntime.config = pillConfig
        refreshUi()
        scope.launch { runCatching { overlayPrefs.savePillConfig(pillConfig) } }
    }

    private fun clearHistory() {
        captureHistory = emptyList()
        CaptureHistoryBus.entries.value = emptyList()
        refreshUi()
        scope.launch { runCatching { overlayPrefs.clearCaptureHistory() } }
    }

    private fun countdownDurationMs(config: PillConfig = pillConfig): Long =
        config.countdownMinutes.coerceIn(5, 240) * 60_000L

    /** Hentikan bot otomatis saat hitung mundur habis atau target ikan tercapai. */
    private fun checkAutoStop(now: Long) {
        val config = pillConfig
        val running = BotSettings.running
        countdown.configure(
            durationMs = countdownDurationMs(config),
            mode = config.timerMode,
            enabled = config.countdownEnabled,
            botRunning = running,
            now = now,
        )
        if (!running) {
            autoStopSeenFish = Session.fish
            return
        }
        val fish = Session.fish
        val previousFish = autoStopSeenFish
        autoStopSeenFish = fish
        val timeUp = config.countdownEnabled && countdown.isExpired(now)
        val target = config.targetFish.coerceIn(10, 500)
        val targetUp = config.targetEnabled &&
            PillAutoStop.targetReached(previousFish, fish, target)
        if (!timeUp && !targetUp) return
        BotSettings.running = false
        BotSettings.error = null
        SessionClock.stop(now)
        PillAlerts.fire(this, config, PillEvent.FINISHED)
        showMessage(if (timeUp) "Waktu habis" else "Target ikan tercapai")
        refreshUi()
        updateAnalysisPause()
        scheduleFade()
    }

    private fun onOffElapsedMs(now: Long, running: Boolean): Long {
        if (running) {
            if (!onOffWasRunning) {
                onOffStartedAt = now
                onOffFrozenMs = 0L
                onOffWasRunning = true
            }
            return (now - onOffStartedAt).coerceAtLeast(0L)
        }
        if (onOffWasRunning) {
            onOffFrozenMs = (now - onOffStartedAt).coerceAtLeast(0L)
            onOffWasRunning = false
        }
        return onOffFrozenMs
    }

    private fun toggleBot() {
        if (BotSettings.running) {
            BotSettings.running = false
            BotSettings.error = null
            SessionClock.stop()
        } else if (com.fishbot.data.SessionRecorder.paused.value) {
            // Metode tap putus: tetap dijeda, lanjut otomatis saat tersambung.
            showMessage("Metode tap terputus")
        } else if (BackendManager.current() == null) {
            BotSettings.error = "backend input belum aktif"
            showMessage("Backend input belum aktif")
        } else {
            BotSettings.error = null
            BotSettings.bigBiteStop = false
            BotSettings.running = true
            Session.onBotStarted()
            lastStage = CaptureBus.preview.value?.state
            // Bot ON melanjutkan timer sesi; reset hanya saat capture dimulai.
            SessionClock.resume()
        }
        autoStopSeenFish = Session.fish
        refreshUi()
        updateAnalysisPause()
        scheduleFade()
    }

    private fun toggleCapture() {
        if (CaptureBus.running.value) {
            CaptureService.stop(this)
        } else {
            startActivity(
                Intent(this, CaptureRequestActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        refreshUi()
    }

    private fun setDelay(value: Int) {
        val stepped = ((value.toFloat() / OverlayTokens.DELAY_STEP_MS).roundToInt() *
            OverlayTokens.DELAY_STEP_MS).coerceIn(
            OverlayTokens.DELAY_MIN_MS,
            OverlayTokens.DELAY_MAX_MS,
        )
        BotSettings.castDelay.value = stepped.toLong()
        refreshUi()
        scope.launch { runCatching { releasePrefs.setDelayMs(stepped) } }
    }

    /** Mode disimpan di penyimpanan fitur yang sama dengan halaman Fitur aplikasi. */
    private fun setMode(mode: FishingMode) {
        val next = FeatureSettings.snapshot().copy(mode = mode)
        FeatureSettings.apply(next)
        refreshUi()
        scope.launch { runCatching { featurePrefs.save(next) } }
    }

    private fun updateFeatures(transform: (AutoFeatures) -> AutoFeatures) {
        val next = transform(FeatureSettings.snapshot())
        FeatureSettings.apply(next)
        refreshUi()
        scope.launch { runCatching { featurePrefs.save(next) } }
    }

    private fun setBigBiteAutoTap(value: Boolean) {
        updateFeatures { it.copy(bigBiteAutoTap = value) }
    }

    private fun setBigBiteVibrate(value: Boolean) {
        updateFeatures { it.copy(bigBiteVibrate = value) }
    }

    private fun setBigBiteVibrateMs(value: Int) {
        updateFeatures { it.copy(bigBiteVibrateMs = BigBiteTuning.snapVibrateMs(value)) }
    }

    private fun refreshUi() {
        val panelBlur = applyPanelBlur()
        refreshEditorBlur()
        val preview = CaptureBus.preview.value
        val features: AutoFeatures = FeatureSettings.snapshot()
        val bagFull = Session.bagFull
        if (bagFull && !lastBagFull) {
            removeFade()
            pillHost?.alpha = 1f
            vibratePill()
        }
        lastBagFull = bagFull
        val now = SystemClock.elapsedRealtime()
        val botRunning = BotSettings.running
        countdown.configure(
            durationMs = countdownDurationMs(),
            mode = pillConfig.timerMode,
            enabled = pillConfig.countdownEnabled,
            botRunning = botRunning,
            now = now,
        )
        val nextUi = OverlayUi(
            botRunning = botRunning,
            captureRunning = CaptureBus.running.value,
            backend = BackendManager.current()?.name?.substringBefore(" ("),
            elapsedMs = SessionClock.elapsedMs(now),
            onOffElapsedMs = onOffElapsedMs(now, botRunning),
            countdownRemainingMs = if (pillConfig.countdownEnabled) {
                countdown.remainingMs(now)
            } else {
                null
            },
            features = features,
            delayMs = BotSettings.castDelay.value.toInt().coerceIn(
                OverlayTokens.DELAY_MIN_MS,
                OverlayTokens.DELAY_MAX_MS,
            ),
            settings = settings,
            stageLabel = stageLabel(
                if (preview?.bigBiteActive == true) GameState.BIG_BITE else preview?.state,
            ),
            errorText = BotSettings.error,
            fishCount = Session.fish,
            casts = Session.casts,
            bigBiteCount = Session.bigBiteCaught,
            pillConfig = pillConfig,
            captureHistory = captureHistory,
            bagFull = bagFull,
            blurSupported = blurSupported(),
            blurNote = blurNote(),
            panelBlurActive = panelBlur,
            versionName = BuildConfig.VERSION_NAME,
            menuOpen = phase.value != MenuPhase.Closed,
            detectingHud = detectingHud,
            panel = panelState,
            liquidGlassUserEnabled = glassUserEnabled,
            liquidGlassActive = glassActive,
            liquidGlassNote = glassNote,
        )
        ui.value = nextUi
        val layoutKey = pillLayoutKey(nextUi)
        if (layoutKey != lastPillLayoutKey) {
            lastPillLayoutKey = layoutKey
            schedulePillRelayout()
        }
    }

    private fun setLiquidGlass(enabled: Boolean) {
        glassUserEnabled = enabled
        glassActive = GlassBatteryPolicy.isEffective(enabled, batteryMonitor.state.value)
        refreshUi()
        scope.launch { runCatching { glassPrefs.setEnabled(enabled) } }
    }

    /** Simpan panel sekali per perubahan; ukuran baru dikirim saat jari lepas. */
    private fun updatePanel(state: PanelState) {
        if (state == panelState) return
        panelState = state
        refreshUi()
        scope.launch { runCatching { panelPrefs.save(panelState) } }
    }

    private fun stageLabel(state: GameState?): String = when (state) {
        GameState.IDLE -> "Siap"
        GameState.CASTING -> "Lempar"
        GameState.WAITING -> "Menunggu"
        GameState.STRIKE -> "Strike"
        GameState.BIG_BITE -> "Ikan besar"
        GameState.MINIGAME -> "Minigame"
        GameState.RESULT -> "Hasil"
        null -> "Siap"
    }

    private fun updateAnalysisPause() {
        val menuOpen = phase.value != MenuPhase.Closed
        CaptureBus.analysisPaused.value = menuOpen && !BotSettings.running && !detectingHud
        CaptureBus.analysisLowPriority.value = menuOpen && BotSettings.running
    }

    private fun detectHud() = runHudDetection(
        detect = { ButtonDetector.detect(it) },
        onFound = { rect, roi ->
            withContext(Dispatchers.IO) {
                val current = releasePrefs.calibration()
                releasePrefs.saveCalibration(current.copy(button = roi))
                releasePrefs.markButtonCalibrated()
            }
            CaptureBus.buttonPoint.value = NormPoint(
                (rect.left + rect.right) / 2f,
                (rect.top + rect.bottom) / 2f,
            )
        },
        failMessage =
            "Tidak ditemukan. Pastikan tombol lempar terlihat dan " +
                "dalam keadaan siap (biru), lalu coba lagi.",
        successMessage = "Tombol lempar ditemukan dan tersimpan",
    )

    private fun detectBagHud() = runHudDetection(
        detect = { BagDetector.detect(it) },
        onFound = { _, roi ->
            withContext(Dispatchers.IO) {
                val current = releasePrefs.calibration()
                releasePrefs.saveCalibration(current.copy(bag = roi))
            }
        },
        failMessage =
            "Tidak ditemukan. Pastikan tombol tas terlihat di hotbar " +
                "(kanan bawah), lalu coba lagi.",
        successMessage = "Tombol tas ditemukan dan tersimpan",
    )

    private fun runHudDetection(
        detect: (Frame) -> NormRect?,
        onFound: suspend (NormRect, Roi) -> Unit,
        failMessage: String,
        successMessage: String,
    ) {
        if (detectingHud) return
        if (!CaptureBus.running.value) {
            showMessage("Mulai capture dulu")
            return
        }
        if (BotSettings.running) {
            showMessage("Matikan bot dulu")
            return
        }
        detectingHud = true
        val wasOpen = phase.value != MenuPhase.Closed
        if (wasOpen) closeMenu()
        scope.launch {
            var resultMessage: String? = null
            try {
                if (wasOpen) delay(if (motionEnabled()) OverlayTokens.DURATION_BASE_MS.toLong() else 0L)
                hidePillForHud()
                updateAnalysisPause()
                showMessage("Mendeteksi HUD…", 1_800L)
                delay(OverlayTokens.CLEAN_FRAME_MS)
                removeMessage()
                val frame = CaptureBus.preview.value?.frame
                if (frame == null) {
                    resultMessage = "Frame belum siap, coba lagi"
                    return@launch
                }
                val rect = withContext(Dispatchers.Default) { detect(frame) }
                if (rect == null) {
                    resultMessage = failMessage
                    return@launch
                }
                val roi = Roi(
                    x = rect.left * 100f,
                    y = rect.top * 100f,
                    w = (rect.right - rect.left) * 100f,
                    h = (rect.bottom - rect.top) * 100f,
                )
                onFound(rect, roi)
                showHudRing(rect)
                val cx = (rect.left + rect.right) / 2f
                val cy = (rect.top + rect.bottom) / 2f
                Log.i("FishBot", "HUD ${successMessage}: norm=${cx},${cy}")
                resultMessage = "%s (%.1f%%, %.1f%%)".format(
                    successMessage,
                    cx * 100f,
                    cy * 100f,
                )
            } finally {
                detectingHud = false
                restorePillAfterHud()
                updateAnalysisPause()
                resultMessage?.let {
                    handler.postDelayed({ showMessage(it) }, 80L)
                }
            }
        }
    }

    private fun hidePillForHud() {
        val view = pillHost ?: return
        val params = pillParams ?: return
        removeFade()
        view.visibility = View.GONE
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun restorePillAfterHud() {
        val view = pillHost ?: return
        val params = pillParams ?: return
        view.visibility = View.VISIBLE
        params.flags = pillFlags()
        runCatching { windowManager.updateViewLayout(view, params) }
        scheduleFade()
    }

    private fun showHudRing(rect: NormRect) {
        removeRing()
        val view = HudRingView(this, rect, motionEnabled())
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        windowManager.addView(view, params)
        ringView = view
        val animator = ValueAnimator.ofFloat(0f, 1f).setDuration(
            if (motionEnabled()) OverlayTokens.HUD_RING_ANIM_MS else 1L,
        )
        animator.addUpdateListener { view.progress = it.animatedValue as Float }
        animator.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                removeRing()
            }
        })
        ringAnimator = animator
        animator.start()
        handler.postDelayed({ removeRing() }, OverlayTokens.HUD_RING_MS + 500L)
    }

    private fun removeRing() {
        ringAnimator?.cancel()
        ringAnimator = null
        val view = ringView ?: return
        runCatching { windowManager.removeView(view) }
        ringView = null
    }

    private fun showMessage(text: String, durationMs: Long = OverlayTokens.MESSAGE_MS) {
        removeMessage()
        val palette = OverlayTheme.palette(settings.theme)
        val (screenW, _) = screenSize()
        val view = TextView(this).apply {
            this.text = text
            setTextColor(palette.onSurface.toArgb())
            textSize = 13f
            typeface = ResourcesCompat.getFont(this@ToggleOverlayService, R.font.nunito_bold)
            gravity = Gravity.CENTER
            maxWidth = screenW - dp(48)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(99).toFloat()
                setColor(palette.surface.toArgb())
                setStroke(dp(3), palette.outline.toArgb())
            }
            contentDescription = text
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(24)
        }
        windowManager.addView(view, params)
        messageView = view
        messageJob = scope.launch {
            delay(durationMs)
            removeMessage()
        }
    }

    private fun removeMessage() {
        messageJob?.cancel()
        messageJob = null
        val view = messageView ?: return
        messageView = null
        runCatching { windowManager.removeView(view) }
    }

    private fun closeEverything() {
        BotSettings.running = false
        BotSettings.error = null
        SessionClock.stop()
        com.fishbot.data.SessionRecorder.finishActive()
        runCatching { stopService(Intent(this, CaptureService::class.java)) }
        removeRing()
        removeMessage()
        removeEditorImmediately(restorePanel = false)
        removeMenu()
        removePill()
        PillAlertRuntime.config = null
        CaptureBus.analysisPaused.value = false
        CaptureBus.analysisLowPriority.value = false
        stopSelf()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Overlay bot",
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
    }

    private fun buildNotification(): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_fishbot)
            .setContentTitle("FishBot")
            .setContentText("Overlay aktif")
            .setOngoing(true)
            .build()

    private fun pillFlags(): Int =
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

    private fun defaultBlurDp(): Int {
        val manager = getSystemService(ActivityManager::class.java)
        return if (manager?.isLowRamDevice == true) 0 else OverlayTokens.BLUR_DEFAULT_DP
    }

    private fun blurSupported(): Boolean =
        if (Build.VERSION.SDK_INT >= OverlayTokens.BLUR_API) {
            windowManager.isCrossWindowBlurEnabled
        } else {
            false
        }

    private fun blurNote(): String? = OverlayBackdropPolicy.blurNote(
        api = Build.VERSION.SDK_INT,
        crossWindowBlurEnabled = blurSupported(),
        botRunning = BotSettings.running,
        captureRunning = CaptureBus.running.value,
    )

    private fun systemMotionEnabled(): Boolean = try {
        Settings.Global.getFloat(
            contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) > 0f
    } catch (_: Throwable) {
        true
    }

    private fun motionEnabled(): Boolean = settings.animations && systemMotionEnabled()

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun isPortrait(): Boolean {
        val (w, h) = screenSize()
        return h >= w
    }

    @Suppress("DEPRECATION")
    private fun screenSize(): Pair<Int, Int> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val size = Point()
            windowManager.defaultDisplay.getRealSize(size)
            size.x to size.y
        }

    private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val controller = SavedStateRegistryController.create(this)

        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry
            get() = controller.savedStateRegistry

        fun start() {
            controller.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun destroy() {
            registry.currentState = Lifecycle.State.DESTROYED
        }
    }

    private companion object {
        private const val CHANNEL_ID = "fishbot_toggle"
        private const val NOTIFICATION_ID = 3
    }
}
