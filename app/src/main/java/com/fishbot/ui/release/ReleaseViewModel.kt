package com.fishbot.ui.release

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fishbot.capture.CaptureBus
import com.fishbot.capture.CaptureService
import com.fishbot.control.AutoFeatures
import com.fishbot.control.BotSettings
import com.fishbot.control.FeaturePrefs
import com.fishbot.control.FeatureSettings
import com.fishbot.control.SessionClock
import com.fishbot.data.SessionRecorder
import com.fishbot.data.SessionRecord
import com.fishbot.glass.BatteryMonitor
import com.fishbot.glass.GlassBatteryPolicy
import com.fishbot.glass.GlassPrefs
import com.fishbot.glass.GlassUi
import com.fishbot.input.BackendManager
import com.fishbot.input.BackendPreference
import com.fishbot.input.BackendPrefs
import com.fishbot.input.BackendStatus
import com.fishbot.overlay.OverlayPrefs
import com.fishbot.overlay.PanelPrefs
import com.fishbot.overlay.ToggleOverlayService
import com.fishbot.vision.GameState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

data class BackendUi(
    val shizukuAlive: Boolean = false,
    val shizukuAvailable: Boolean = false,
    val rootAvailable: Boolean = false,
    val activeName: String? = null,
    val message: String = "Belum tersambung",
) {
    val anyAvailable: Boolean get() = shizukuAvailable || rootAvailable

    /** Nama metode tap aktif tanpa detail uid/path. */
    val tapLabel: String
        get() = when {
            activeName == null -> "Belum ada"
            activeName.startsWith("Root", ignoreCase = true) -> "Root"
            activeName.startsWith("Shizuku", ignoreCase = true) -> "Shizuku"
            else -> activeName.substringBefore(" (")
        }

    /** True hanya bila backend aktif masih hidup dan berizin. */
    val tapAlive: Boolean
        get() = when {
            activeName == null -> false
            activeName.startsWith("Root", ignoreCase = true) -> rootAvailable
            else -> shizukuAvailable
        }
}

data class HomeData(
    val overlayShown: Boolean,
    val botRunning: Boolean,
    val paused: Boolean,
    val durationSec: Long,
    val fishCount: Int,
    val minigameRate: Float?,
    val bigBiteCaught: Int,
    val fishPerHour: Int?,
    val stageLabel: String,
    val tapMethodName: String,
    val tapMethodAlive: Boolean,
    val captureRunning: Boolean,
)

class ReleaseViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = ReleasePrefs(app)
    private val glassPrefs = GlassPrefs(app)
    private val batteryMonitor = BatteryMonitor(app)

    private val _glass = MutableStateFlow(
        GlassUi(supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S),
    )
    val glass: StateFlow<GlassUi> = _glass.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    private val _loadError = MutableStateFlow<String?>(null)
    private val _onboarded = MutableStateFlow<Boolean?>(null)
    val onboarded: StateFlow<Boolean?> = _onboarded.asStateFlow()
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()
    val loadError: StateFlow<String?> = _loadError.asStateFlow()

    private val _overlayPermission = MutableStateFlow(false)
    private val _captureGranted = MutableStateFlow(false)
    private val _captureRunning = MutableStateFlow(false)
    private val _botRunning = MutableStateFlow(false)
    private val _overlayShown = MutableStateFlow(false)
    private val _gameState = MutableStateFlow<GameState?>(null)
    private val _backend = MutableStateFlow(BackendUi())
    private val _toast = MutableStateFlow<String?>(null)

    val overlayPermission: StateFlow<Boolean> = _overlayPermission.asStateFlow()
    val captureGranted: StateFlow<Boolean> = _captureGranted.asStateFlow()
    val captureRunning: StateFlow<Boolean> = _captureRunning.asStateFlow()
    val botRunning: StateFlow<Boolean> = _botRunning.asStateFlow()
    val overlayShown: StateFlow<Boolean> = _overlayShown.asStateFlow()
    val gameState: StateFlow<GameState?> = _gameState.asStateFlow()
    val backend: StateFlow<BackendUi> = _backend.asStateFlow()
    val toast: StateFlow<String?> = _toast.asStateFlow()

    val sessions: StateFlow<List<SessionRecord>> = SessionRecorder.sessions
    val sessionsReady: StateFlow<Boolean> = SessionRecorder.ready
    val paused: StateFlow<Boolean> = SessionRecorder.paused

    private val _homeState = MutableStateFlow<UiState<HomeData>>(UiState.Loading)
    val homeState: StateFlow<UiState<HomeData>> = _homeState.asStateFlow()

    private var lastRunning = false

    init {
        refreshPermissions()
        viewModelScope.launch {
            runCatching {
                val done = prefs.onboardingDone()
                deleteLegacyCalibrationFiles()
                withContext(Dispatchers.Main) {
                    _onboarded.value = done
                    _loaded.value = true
                }
            }.onFailure {
                _loadError.value = it.message ?: "Gagal memuat data"
                _loaded.value = true
            }
        }
        viewModelScope.launch { refreshBackendAsync() }
        viewModelScope.launch {
            if (BackendManager.current() == null) {
                val preference = runCatching { BackendPrefs(getApplication()).load() }
                    .getOrDefault(BackendPreference.AUTO)
                val status = withContext(Dispatchers.IO) {
                    BackendManager.connect(getApplication(), preference)
                }
                publishBackend(status)
            }
        }
        viewModelScope.launch { trackRuntime() }
        batteryMonitor.start()
        viewModelScope.launch {
            combine(glassPrefs.enabled, batteryMonitor.state) { user, battery ->
                GlassUi(
                    userEnabled = user,
                    active = GlassBatteryPolicy.isEffective(user, battery),
                    batteryPercent = battery.percent,
                    charging = battery.charging,
                    autoOffReason = GlassBatteryPolicy.autoOffReason(battery),
                    supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                )
            }.collect { _glass.value = it }
        }
    }

    override fun onCleared() {
        batteryMonitor.stop()
        super.onCleared()
    }

    fun setLiquidGlass(enabled: Boolean) {
        viewModelScope.launch { runCatching { glassPrefs.setEnabled(enabled) } }
    }

    fun refreshPermissions() {
        val context = getApplication<Application>()
        _overlayPermission.value = Settings.canDrawOverlays(context)
    }

    fun onCaptureGranted() {
        _captureGranted.value = true
    }

    fun completeOnboarding() {
        _onboarded.value = true
        viewModelScope.launch { runCatching { prefs.setOnboardingDone(true) } }
    }

    fun refreshBackend(onDone: ((BackendUi) -> Unit)? = null) {
        viewModelScope.launch {
            val ui = refreshBackendAsync()
            onDone?.invoke(ui)
        }
    }

    fun connectBackend(preference: BackendPreference) {
        viewModelScope.launch {
            val status = withContext(Dispatchers.IO) {
                BackendManager.connect(getApplication(), preference)
            }
            publishBackend(status)
        }
    }

    fun refreshSessions() {
        SessionRecorder.refresh()
    }

    fun showToast(message: String) {
        _toast.value = message
        viewModelScope.launch {
            delay(2200)
            if (_toast.value == message) _toast.value = null
        }
    }

    /**
     * Alur Mulai: cek metode tap dulu, baru buka game + overlay otomatis.
     * Bot tetap OFF. Capture harus sudah berjalan (diurus MainActivity).
     */
    fun startOverlayAndGame() {
        val context = getApplication<Application>()
        if (!Settings.canDrawOverlays(context)) {
            showToast("Izin tampil di atas aplikasi belum diberikan")
            return
        }
        viewModelScope.launch {
            val backend = refreshBackendAsync()
            if (!backend.tapAlive) {
                showToast("Metode tap belum aktif")
                return@launch
            }
            launchGameAndOverlay(context)
        }
    }

    private fun launchGameAndOverlay(context: Application) {
        val launch = runCatching {
            context.packageManager.getLaunchIntentForPackage(GAME_PACKAGE)
        }.getOrNull()
        if (launch == null) {
            showToast("Game $GAME_PACKAGE tidak ditemukan")
            return
        }
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, ToggleOverlayService::class.java),
            )
        }.onFailure {
            showToast("Gagal membuka overlay: ${it.message}")
            return
        }
        runCatching {
            context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            context.stopService(Intent(context, ToggleOverlayService::class.java))
            showToast("Gagal membuka game: ${it.message}")
            return
        }
        BotSettings.running = false
        BotSettings.error = null
        BotSettings.bigBiteStop = false
        _overlayShown.value = true
        showToast("Game terbuka \u00B7 overlay aktif")
    }

    /** Tutup overlay: bot berhenti, sesi tersimpan, game tidak ditutup. */
    fun closeOverlay() {
        val context = getApplication<Application>()
        BotSettings.running = false
        SessionClock.stop()
        SessionRecorder.finishActive()
        BotSettings.error = null
        CaptureService.stop(context)
        runCatching { context.stopService(Intent(context, ToggleOverlayService::class.java)) }
        _overlayShown.value = false
        _captureGranted.value = false
        showToast("Overlay ditutup \u00B7 sesi disimpan")
    }

    fun clearHistory() {
        SessionRecorder.clearAll { ok ->
            viewModelScope.launch(Dispatchers.Main) {
                showToast(if (ok) "Riwayat dihapus" else "Gagal menghapus riwayat")
            }
        }
    }

    fun resetOverlaySettings() {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val ok = runCatching {
                if (_overlayShown.value || CaptureBus.overlayRunning.value) {
                    BotSettings.running = false
                    SessionClock.stop()
                    SessionRecorder.finishActive()
                    CaptureService.stop(context)
                    context.stopService(Intent(context, ToggleOverlayService::class.java))
                    _overlayShown.value = false
                }
                withContext(Dispatchers.IO) {
                    OverlayPrefs(context).reset()
                    PanelPrefs(context).reset()
                    FeaturePrefs(context).reset()
                    prefs.setDelayMs(1_400)
                }
                FeatureSettings.apply(AutoFeatures())
                BotSettings.castDelay.value = 1_400L
            }.isSuccess
            showToast(if (ok) "Pengaturan overlay direset" else "Gagal mereset pengaturan")
        }
    }

    private suspend fun deleteLegacyCalibrationFiles() = withContext(Dispatchers.IO) {
        runCatching {
            File(getApplication<Application>().filesDir, "calibration").deleteRecursively()
        }
    }

    private suspend fun refreshBackendAsync(): BackendUi {
        val status = withContext(Dispatchers.IO) {
            if (BackendManager.current() == null) {
                BackendManager.connect(
                    getApplication(),
                    BackendPrefs(getApplication()).load(),
                )
            } else {
                BackendManager.refreshBaseStatus()
            }
        }
        publishBackend(status)
        return _backend.value
    }

    private fun publishBackend(status: BackendStatus) {
        _backend.value = BackendUi(
            shizukuAlive = status.shizukuAlive,
            shizukuAvailable = status.shizukuAlive && status.shizukuPermission,
            rootAvailable = status.rootGranted == true,
            activeName = BackendManager.current()?.name ?: status.activeName,
            message = status.message,
        )
    }

    private suspend fun trackRuntime() {
        var lastBackendCheck = 0L
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val running = BotSettings.running
            val captureRunning = CaptureBus.running.value
            val overlayShown = CaptureBus.overlayRunning.value
            val preview = CaptureBus.preview.value

            if (running && !lastRunning) {
                SessionClock.startIfIdle(now)
            }
            lastRunning = running

            _botRunning.value = running
            _captureRunning.value = captureRunning
            _overlayShown.value = overlayShown
            _overlayPermission.value = Settings.canDrawOverlays(getApplication())
            _gameState.value = if (preview?.bigBiteActive == true) {
                GameState.BIG_BITE
            } else {
                preview?.state
            }
            if (now - lastBackendCheck > 2_000) {
                lastBackendCheck = now
                refreshBackendAsync()
            }

            val live = SessionRecorder.live.value
            val paused = SessionRecorder.paused.value
            val durationSec = live?.durationSec ?: 0L
            val fish = live?.fish ?: 0
            val backend = _backend.value
            _homeState.value = when {
                !_loaded.value -> UiState.Loading
                _loadError.value != null -> UiState.Error(_loadError.value.orEmpty())
                else -> UiState.Content(
                    HomeData(
                        overlayShown = overlayShown,
                        botRunning = running,
                        paused = paused,
                        durationSec = durationSec,
                        fishCount = fish,
                        minigameRate = live?.minigameRate,
                        bigBiteCaught = live?.bigBiteCaught ?: 0,
                        fishPerHour = if (durationSec > 30) {
                            (fish * 3600f / durationSec).roundToInt()
                        } else {
                            null
                        },
                        stageLabel = if (!running) {
                            if (overlayShown) "Siaga" else "Idle"
                        } else {
                            stageLabel(_gameState.value)
                        },
                        tapMethodName = backend.tapLabel,
                        tapMethodAlive = backend.tapAlive,
                        captureRunning = captureRunning,
                    ),
                )
            }
            delay(500)
        }
    }

    private fun stageLabel(state: GameState?): String = when (state) {
        GameState.IDLE -> "Siaga"
        GameState.CASTING -> "Lempar"
        GameState.WAITING -> "Menunggu"
        GameState.STRIKE -> "Strike"
        GameState.MINIGAME -> "Minigame"
        GameState.RESULT -> "Hasil"
        GameState.BIG_BITE -> "Ikan besar"
        null -> "Siaga"
    }

    companion object {
        const val GAME_PACKAGE = "wibuku.app.wibuku"

        fun captureIntent(context: Context): Intent? = runCatching {
            val manager = context.getSystemService(android.media.projection.MediaProjectionManager::class.java)
            manager.createScreenCaptureIntent()
        }.getOrNull()
    }
}
