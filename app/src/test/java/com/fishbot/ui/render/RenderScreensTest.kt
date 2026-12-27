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
import com.fishbot.ui.release.AboutScreen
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

    @Test
    fun onboarding() {
        val overlay = MutableStateFlow(false)
        val capture = MutableStateFlow(false)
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
        composeRule.onRoot().recordPng("01a_onboarding_izin.png")

        overlay.value = true
        capture.value = true

        composeRule.onNodeWithText("Lanjut").performClick()
        settle()
        composeRule.onRoot().recordPng("01b_onboarding_metode_tap.png")

        composeRule.onNodeWithText("Lanjut").performClick()
        settle()
        composeRule.onRoot().recordPng("01c_onboarding_siap.png")
    }

    @Test
    fun home() {
        val vm = baseVm().apply {
            every { homeState } returns MutableStateFlow<UiState<HomeData>>(
                UiState.Content(
                    HomeData(
                        overlayShown = true,
                        botRunning = true,
                        paused = false,
                        durationSec = 3_725,
                        fishCount = 42,
                        minigameRate = 0.92f,
                        bigBiteCaught = 3,
                        fishPerHour = 40,
                        stageLabel = "Minigame",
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
        composeRule.onRoot().recordPng("02_home.png")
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

    @Test
    fun tentang() {
        val vm = baseVm().apply {
            every { loaded } returns MutableStateFlow(true)
            every { loadError } returns MutableStateFlow<String?>(null)
            every { overlayPermission } returns MutableStateFlow(true)
            every { captureGranted } returns MutableStateFlow(true)
            every { captureRunning } returns MutableStateFlow(true)
            every { overlayShown } returns MutableStateFlow(true)
            every { backend } returns MutableStateFlow(connectedBackend())
            every { homeState } returns MutableStateFlow<UiState<HomeData>>(UiState.Loading)
        }
        composeRule.setContent {
            AppFrame(FishTab.Tentang) {
                AboutScreen(vm = vm)
            }
        }
        settle()
        composeRule.onRoot().recordPng("05_tentang.png")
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
        val fishes = listOf(8, 14, 11, 19, 22, 17, 26) // 6 hari lalu .. hari ini
        val bigBites = listOf(0, 1, 1, 2, 1, 2, 3)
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
            val duration = 1_500L + i * 240L
            val fish = fishes[i]
            val attempts = fish + 2
            val wins = fish - 1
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
