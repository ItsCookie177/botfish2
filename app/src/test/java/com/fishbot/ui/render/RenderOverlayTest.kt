package com.fishbot.ui.render

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.fishbot.control.AutoFeatures
import com.fishbot.overlay.FloatingPill
import com.fishbot.overlay.MenuPhase
import com.fishbot.overlay.OverlayMenu
import com.fishbot.overlay.OverlayMetrics
import com.fishbot.overlay.OverlaySettings
import com.fishbot.overlay.OverlayThemeName
import com.fishbot.overlay.OverlayThemeProvider
import com.fishbot.overlay.OverlayUi
import com.fishbot.overlay.PanelState
import com.fishbot.overlay.PillConfig
import com.fishbot.overlay.PillSize
import java.io.File
import java.time.Duration
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Render pil dan panel overlay asli di latar transparan (1179 x 2556 px).
 *
 * Panel memakai faux glass karena blur asli dimatikan saat capture. OverlayMenu
 * menggambar scrim penuh layar; test ini memotong area di luar rounded-rect
 * panel supaya latar luar panel benar-benar transparan.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [34],
    qualifiers = "w393dp-h852dp-xxhdpi",
    application = Application::class,
)
class RenderOverlayTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        System.setProperty("roborazzi.test.record", "true")
        val app = ApplicationProvider.getApplicationContext<Application>()
        runCatching {
            Settings.Global.putFloat(
                app.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                0f,
            )
        }
        RENDER_RAW_DIR.mkdirs()
        RENDER_OUTPUT_DIR.mkdirs()
        composeRule.mainClock.autoAdvance = false
    }

    @After
    fun tearDown() {
        RENDER_RAW_DIR.deleteRecursively()
    }

    private fun settle(ms: Long = 700) {
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(ms)
        composeRule.waitForIdle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
    }

    @Test
    fun pill() {
        val ui = sampleUi(menuOpen = false)
        composeRule.setContent {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                OverlayThemeProvider(
                    theme = OverlayThemeName.LAUNCHER,
                    motion = false,
                ) {
                    FloatingPill(ui = ui, onToggleBot = {}, onOpenMenu = {})
                }
            }
        }
        clearWindowBackground()
        settle()
        composeRule.onRoot().recordPng("06_pil_overlay.png")
    }

    @Test
    fun panelKontrol() {
        val ui = sampleUi(menuOpen = true)
        composeRule.setContent {
            OverlayThemeProvider(
                theme = OverlayThemeName.LAUNCHER,
                motion = false,
            ) {
                OverlayMenu(
                    ui = ui,
                    // Opening + motion=false membuat progress langsung snap ke 1
                    // lalu memanggil onOpenFinished, sama seperti alur layanan asli.
                    phase = MenuPhase.Opening,
                    onOpenFinished = {},
                    onCloseFinished = {},
                    onClose = {},
                    onToggleBot = {},
                    onToggleCapture = {},
                    onHudDetect = {},
                    onBagDetect = {},
                    onTheme = {},
                    onAnimations = {},
                    onVibration = {},
                    onBlur = {},
                    onPillSize = {},
                    onShowTimer = {},
                    onShowStats = {},
                    onShowBot = {},
                    onFadeIdle = {},
                    onPanel = {},
                    onDelay = {},
                    onMode = {},
                    onBigBiteAutoTap = {},
                    onBigBiteVibrate = {},
                    onBigBiteVibrateMs = {},
                    onPillConfig = {},
                    onOpenEditor = {},
                    onClearHistory = {},
                    onCloseOverlay = {},
                )
            }
        }
        clearWindowBackground()
        settle()
        capturePanel("07a_panel_kontrol_raw.png", "07_panel_overlay_kontrol.png")
    }

    @Test
    fun panelModeDropdown() {
        val ui = sampleUi(menuOpen = true)
        composeRule.setContent {
            OverlayThemeProvider(
                theme = OverlayThemeName.LAUNCHER,
                motion = false,
            ) {
                OverlayMenu(
                    ui = ui,
                    phase = MenuPhase.Opening,
                    onOpenFinished = {},
                    onCloseFinished = {},
                    onClose = {},
                    onToggleBot = {},
                    onToggleCapture = {},
                    onHudDetect = {},
                    onBagDetect = {},
                    onTheme = {},
                    onAnimations = {},
                    onVibration = {},
                    onBlur = {},
                    onPillSize = {},
                    onShowTimer = {},
                    onShowStats = {},
                    onShowBot = {},
                    onFadeIdle = {},
                    onPanel = {},
                    onDelay = {},
                    onMode = {},
                    onBigBiteAutoTap = {},
                    onBigBiteVibrate = {},
                    onBigBiteVibrateMs = {},
                    onPillConfig = {},
                    onOpenEditor = {},
                    onClearHistory = {},
                    onCloseOverlay = {},
                )
            }
        }
        clearWindowBackground()
        settle()

        composeRule.onNodeWithContentDescription("Fitur").performClick()
        settle()
        composeRule.onNodeWithContentDescription("Mode").performClick()
        settle(ms = 400)
        capturePanel("08a_panel_mode_menu_raw.png", "08_panel_overlay_mode_menu.png")
    }

    private fun clearWindowBackground() {
        composeRule.activity.runOnUiThread {
            composeRule.activity.window.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
            composeRule.activity.window.decorView.setBackgroundColor(AndroidColor.TRANSPARENT)
        }
        settle(ms = 50)
    }

    private fun capturePanel(rawName: String, finalName: String) {
        composeRule.onRoot().recordPng(rawName, RENDER_RAW_DIR)
        val raw = File(RENDER_RAW_DIR, rawName)
        val out = File(RENDER_OUTPUT_DIR, finalName)
        maskOutsidePanel(raw, out)
    }

    /**
     * OverlayMenu menggambar scrim penuh layar. Untuk aset storyboard, area
     * di luar panel (termasuk sudut rounded) dibuat transparan; isi panel
     * adalah piksel asli hasil render, tidak diubah.
     */
    private fun maskOutsidePanel(raw: File, out: File) {
        val src = BitmapFactory.decodeFile(raw.absolutePath)
            ?: error("Gagal membaca ${raw.absolutePath}")
        val w = src.width
        val h = src.height
        val density = 3f // xxhdpi
        val panel = PanelState()
        val panelW = OverlayMetrics.panelWidthDp(w / density, panel.widthDp.toFloat()) * density
        val panelH = OverlayMetrics.panelHeightDp(h / density, panel.heightDp.toFloat()) * density
        val left = (w - panelW) / 2f
        val top = (h - panelH) / 2f
        val right = left + panelW
        val bottom = top + panelH
        val radius = panel.radiusDp * density

        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val cx = x + 0.5
                val cy = y + 0.5
                val keep = insideRoundedRect(cx, cy, left, top, right, bottom, radius)
                if (!keep) pixels[y * w + x] = 0
            }
        }
        val dst = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        dst.setPixels(pixels, 0, w, 0, 0, w, h)
        out.parentFile?.mkdirs()
        out.outputStream().use { stream ->
            check(dst.compress(Bitmap.CompressFormat.PNG, 100, stream)) { "Gagal menulis PNG" }
        }
        dst.recycle()
        src.recycle()
    }

    private fun insideRoundedRect(
        x: Double,
        y: Double,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radius: Float,
    ): Boolean {
        if (x < left || x > right || y < top || y > bottom) return false
        val r = radius.toDouble()
        val l = left.toDouble()
        val t = top.toDouble()
        val rr = right.toDouble()
        val b = bottom.toDouble()
        val cx = when {
            x < l + r -> l + r
            x > rr - r -> rr - r
            else -> x
        }
        val cy = when {
            y < t + r -> t + r
            y > b - r -> b - r
            else -> y
        }
        val dx = x - cx
        val dy = y - cy
        return dx * dx + dy * dy <= r * r
    }

    /** DATA CONTOH untuk tangkapan layar overlay. */
    private fun sampleUi(menuOpen: Boolean): OverlayUi = OverlayUi(
        botRunning = true,
        captureRunning = true,
        backend = "Shizuku",
        elapsedMs = 3_725_000L,
        onOffElapsedMs = 1_845_000L,
        features = AutoFeatures(),
        delayMs = 1_400,
        settings = OverlaySettings(
            theme = OverlayThemeName.LAUNCHER,
            animations = false,
            pillSize = PillSize.SEDANG,
        ),
        stageLabel = "Menunggu",
        fishCount = 42,
        casts = 18,
        bigBiteCount = 3,
        pillConfig = PillConfig(),
        captureHistory = emptyList(),
        countdownRemainingMs = null,
        bagFull = false,
        blurSupported = true,
        panelBlurActive = false,
        versionName = "1.18.6",
        menuOpen = menuOpen,
        detectingHud = false,
        panel = PanelState(),
    )
}
