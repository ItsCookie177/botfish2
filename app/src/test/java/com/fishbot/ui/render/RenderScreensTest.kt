package com.fishbot.ui.render

import android.app.Application
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.fishbot.data.SessionRecord
import com.fishbot.data.SessionStatus
import com.fishbot.ui.release.BackendUi
import com.fishbot.ui.release.BottomNav
import com.fishbot.ui.release.FishColors
import com.fishbot.ui.release.FishTab
import com.fishbot.ui.release.FishTheme
import com.fishbot.ui.release.HistoryScreen
import com.fishbot.ui.release.HomeData
import com.fishbot.ui.release.HomeScreen
import com.fishbot.ui.release.OnboardingScreen
import com.fishbot.ui.release.ReleaseViewModel
import com.fishbot.ui.release.StatsScreen
import com.fishbot.ui.release.UiState
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.mockk
import java.io.File
import java.time.Duration
import java.util.Calendar
import kotlinx.coroutines.flow.MutableStateFlow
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
 * Render layar asli aplikasi (Compose) ke PNG portrait 1179 x 2556 px.
 *
 * ViewModel di-mock supaya data yang tampil adalah DATA CONTOH deterministik;
 * composable yang dirender tetap composable asli dari ui/release.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [34],
    qualifiers = "w393dp-h852dp-xxhdpi",
    application = Application::class,
)
class RenderScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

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
        composeRule.mainClock.autoAdvance = false
    }

    @After
    fun tearDown() {
        RENDER_RAW_DIR.deleteRecursively()
        clearAllMocks()
    }

    /** Majukan jam Compose + looper Robolectric supaya animasi/delay selesai. */
    private fun settle(ms: Long = 900) {
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(ms)
        composeRule.waitForIdle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
    }

    /** Satu kilasan "Shizuku atau root" dari langkah metode tap onboarding. */
    @Test
    fun metodeTap() {
        val overlay = MutableStateFlow(true)
        val capture = MutableStateFlow(true)
        val vm = baseVm().apply {
            every { onboarded } returns MutableStateFlow<Boolean?>(false)
            every { overlayPermission } returns overlay
            every { captureGranted } returns capture
            every { captureRunning } returns MutableStateFlow(false)
            every { backend } returns MutableStateFlow(connectedBackend())
        }
        composeRule.setContent {
            FishTheme {
                Box(Modifier.fillMaxSize().background(FishColors.Bg)) {
                    Column(Modifier.fillMaxSize().statusBarsPadding()) {
                        OnboardingScreen(
                            vm = vm,
                            onRequestOverlay = {},
                            onRequestCapture = {},
                            onFinished = {},
                        )
                    }
                }
            }
        }
        settle()
        composeRule.onNodeWithText("Lanjut").performClick()
        settle()
        composeRule.onRoot().recordPng("01_metode_tap.png")
    }

    /** Home state awal dengan tombol Mulai; teks nama package diganti di PNG. */
    @Test
    fun homeMulai() {
        val vm = baseVm().apply {
            every { homeState } returns MutableStateFlow<UiState<HomeData>>(
                UiState.Content(
                    HomeData(
                        overlayShown = false,
                        botRunning = false,
                        paused = false,
                        durationSec = 0,
                        fishCount = 0,
                        minigameRate = null,
                        bigBiteCaught = 0,
                        fishPerHour = null,
                        stageLabel = "Idle",
                        tapMethodName = "Shizuku",
                        tapMethodAlive = true,
                        captureRunning = true,
                    ),
                ),
            )
            every { backend } returns MutableStateFlow(connectedBackend())
        }
        composeRule.setContent {
            AppFrame(FishTab.Home) {
                HomeScreen(vm = vm, onRequestStart = {})
            }
        }
        settle()
        RENDER_RAW_DIR.mkdirs()
        val rawName = "02_home_mulai_raw.png"
        composeRule.onRoot().recordPng(rawName, RENDER_RAW_DIR)
        val footer = composeRule
            .onNodeWithText("wibuku", substring = true)
            .fetchSemanticsNode()
            .boundsInRoot
        patchHomePackageFooter(
            raw = File(RENDER_RAW_DIR, rawName),
            out = File(RENDER_OUTPUT_DIR, "02_home_mulai.png"),
            left = footer.left,
            top = footer.top,
            right = footer.right,
            bottom = footer.bottom,
        )
    }

    @Test
    fun statistik() {
        val sample = sampleSessions()
        val vm = baseVm().apply {
            every { sessionsReady } returns MutableStateFlow(true)
            every { sessions } returns MutableStateFlow(sample)
            every { homeState } returns MutableStateFlow<UiState<HomeData>>(UiState.Loading)
            every { backend } returns MutableStateFlow(connectedBackend())
        }
        composeRule.setContent {
            AppFrame(FishTab.Statistik) {
                StatsScreen(vm = vm)
            }
        }
        // StatsScreen menahan skeleton 280 ms sebelum menggambar grafik.
        settle(ms = 700)
        composeRule.onRoot().recordPng("03_statistik.png")
    }

    @Test
    fun riwayat() {
        val vm = baseVm().apply {
            every { sessionsReady } returns MutableStateFlow(true)
            val sample = sampleSessions()
            every { sessions } returns MutableStateFlow(sample)
            every { homeState } returns MutableStateFlow<UiState<HomeData>>(UiState.Loading)
            every { backend } returns MutableStateFlow(connectedBackend())
        }
        composeRule.setContent {
            AppFrame(FishTab.Riwayat) {
                HistoryScreen(vm = vm)
            }
        }
        settle()
        composeRule.onRoot().recordPng("04_riwayat.png")
    }

    @Composable
    private fun AppFrame(tab: FishTab, content: @Composable () -> Unit) {
        FishTheme {
            Box(Modifier.fillMaxSize().background(FishColors.Bg)) {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    Box(Modifier.weight(1f).fillMaxWidth()) { content() }
                    Box(Modifier.fillMaxWidth().background(Color(0xFF121214))) {
                        BottomNav(
                            currentRoute = tab.route,
                            onSelect = {},
                            modifier = Modifier.navigationBarsPadding(),
                        )
                    }
                }
            }
        }
    }

    private fun baseVm(): ReleaseViewModel = mockk(relaxed = true)

    private fun connectedBackend(): BackendUi = BackendUi(
        shizukuAlive = true,
        shizukuAvailable = true,
        rootAvailable = false,
        activeName = "Shizuku",
        message = "Shizuku aktif",
    )

    /** DATA CONTOH untuk tangkapan layar; bukan hasil sesi nyata. */
    private fun sampleSessions(): List<SessionRecord> {
        val now = System.currentTimeMillis()
        fun dayAt(daysAgo: Int, hour: Int): Long {
            val cal = Calendar.getInstance()
            cal.timeInMillis = now
            cal.set(Calendar.HOUR_OF_DAY, hour)
            cal.set(Calendar.MINUTE, 12)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
            return cal.timeInMillis
        }
        // Nilai sengaja bervariasi supaya grafik 7 hari punya bentuk jelas.
        // Sesi hari ini sama dengan SampleData: 46 ikan, 3 big bite, 1:09:00,
        // 50 percobaan minigame / 46 menang (92%), 54 lemparan.
        val fishes = listOf(8, 14, 11, 19, 22, 17, SampleData.FISH) // 6 hari lalu .. hari ini
        val bigBites = listOf(0, 1, 1, 2, 1, 2, SampleData.BIG_BITE)
        val statuses = listOf(
            SessionStatus.SELESAI,
            SessionStatus.SELESAI,
            SessionStatus.DIHENTIKAN,
            SessionStatus.SELESAI,
            SessionStatus.ERROR,
            SessionStatus.SELESAI,
            SessionStatus.SELESAI,
        )
        val causes = listOf(
            null,
            null,
            null,
            null,
            "Koneksi Shizuku terputus",
            null,
            null,
        )
        return fishes.indices.map { i ->
            val started = dayAt(6 - i, 19)
            val duration = if (i == 6) SampleData.DURATION_SEC else 1_500L + i * 240L
            val fish = fishes[i]
            val attempts = if (i == 6) SampleData.MINIGAME_ATTEMPTS else fish + 2
            val wins = if (i == 6) SampleData.MINIGAME_WINS else fish - 1
            SessionRecord(
                id = (i + 1).toLong(),
                startedAt = started,
                endedAt = started + duration * 1000L,
                durationSec = duration,
                fish = fish,
                minigameAttempts = attempts,
                minigameWins = wins,
                bigBite = bigBites[i],
                status = statuses[i],
                cause = causes[i],
                mode = "Full",
                tapMethod = "Shizuku",
            )
        }.sortedByDescending { it.startedAt }
    }
}
