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
import com.fishbot.adb.AdbEnvironment
import com.fishbot.adb.AdbKeyStore
import com.fishbot.adb.AdbPrefs
import com.fishbot.adb.AdbReconnectService
import com.fishbot.adb.AdbSetupManager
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
    val adbAvailable: Boolean = false,
    val activeName: String? = null,
    val message: String = "Belum tersambung",
) {
    val anyAvailable: Boolean get() = shizukuAvailable || rootAvailable || adbAvailable

    /** Nama metode tap aktif tanpa detail uid/path. */
    val tapLabel: String
        get() = when {
            activeName == null -> "Belum ada"
            activeName.startsWith("Root", ignoreCase = true) -> "Root"
            activeName.startsWith("Shizuku", ignoreCase = true) -> "Shizuku"
            activeName.startsWith("ADB", ignoreCase = true) -> "ADB FishBot"
            else -> activeName.substringBefore(" (")
        }

    /** True hanya bila backend aktif masih hidup dan berizin. */
    val tapAlive: Boolean
        get() = when {
            activeName == null -> false
            activeName.startsWith("Root", ignoreCase = true) -> rootAvailable
            activeName.startsWith("Shizuku", ignoreCase = true) -> shizukuAvailable
            activeName.startsWith("ADB", ignoreCase = true) -> adbAvailable
            else -> false
        }
}

data class AdbUi(
    val paired: Boolean = false,
    val portState: AdbSetupManager.PortState = AdbSetupManager.PortState.UNKNOWN,
    val tcpMode: Boolean = false,
    val experimentalNoWifi: Boolean = false,
    val autoStart: Boolean = false,
)

private const val ADB_RECONNECT_RETRY_MS = 30_000L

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
    private val _onboardingStartAtTap = MutableStateFlow(false)
    val onboarded: StateFlow<Boolean?> = _onboarded.asStateFlow()
    val onboardingStartAtTap: StateFlow<Boolean> = _onboardingStartAtTap.asStateFlow()
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()
    val loadError: StateFlow<String?> = _loadError.asStateFlow()

    private val _overlayPermission = MutableStateFlow(false)
    private val _captureGranted = MutableStateFlow(false)
    private val _captureRunning = MutableStateFlow(false)
    private val _botRunning = MutableStateFlow(false)
    private val _overlayShown = MutableStateFlow(false)
    private val _gameState = MutableStateFlow<GameState?>(null)
    private val _backend = MutableStateFlow(BackendUi())
    private val _backendBusy = MutableStateFlow(false)
    private val _adbUi = MutableStateFlow(AdbUi())
    private val _notificationGranted = MutableStateFlow(true)
    private val _toast = MutableStateFlow<String?>(null)

    val overlayPermission: StateFlow<Boolean> = _overlayPermission.asStateFlow()
    val captureGranted: StateFlow<Boolean> = _captureGranted.asStateFlow()
    val captureRunning: StateFlow<Boolean> = _captureRunning.asStateFlow()
    val botRunning: StateFlow<Boolean> = _botRunning.asStateFlow()
    val overlayShown: StateFlow<Boolean> = _overlayShown.asStateFlow()
    val gameState: StateFlow<GameState?> = _gameState.asStateFlow()
    val backend: StateFlow<BackendUi> = _backend.asStateFlow()
    val backendBusy: StateFlow<Boolean> = _backendBusy.asStateFlow()
    val adbUi: StateFlow<AdbUi> = _adbUi.asStateFlow()
    val adbState: StateFlow<AdbSetupManager.State> = AdbSetupManager.state
    val notificationGranted: StateFlow<Boolean> = _notificationGranted.asStateFlow()
    val toast: StateFlow<String?> = _toast.asStateFlow()

    val sessions: StateFlow<List<SessionRecord>> = SessionRecorder.sessions
    val sessionsReady: StateFlow<Boolean> = SessionRecorder.ready
    val paused: StateFlow<Boolean> = SessionRecorder.paused

    private val _homeState = MutableStateFlow<UiState<HomeData>>(UiState.Loading)
    val homeState: StateFlow<UiState<HomeData>> = _homeState.asStateFlow()

    private var lastRunning = false
    @Volatile
    private var lastAdbReconnectAttemptAt = 0L
    private var adbProbeJob: kotlinx.coroutines.Job? = null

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
        // Jangan auto-prompt root saat start; root hanya dicoba manual atau
        // bila sudah terbukti granted lewat cached shell.
        viewModelScope.launch { refreshBackendAsync() }
        viewModelScope.launch { refreshAdbUiAsync() }
        viewModelScope.launch {
            AdbSetupManager.state.collect { state ->
                if (state.phase == AdbSetupManager.Phase.CONNECTED) {
                    if (state.selectAdb) {
                        val status = withContext(Dispatchers.IO) {
                            BackendManager.connect(getApplication(), BackendPreference.ADB)
                        }
                        publishBackend(status)
                        if (status.activeName != null) {
                            runCatching {
                                BackendPrefs(getApplication()).save(BackendPreference.ADB)
                            }
                        }
                    }
                    refreshAdbUiAsync()
                }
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
        _notificationGranted.value = AdbEnvironment.hasNotificationPermission(context)
    }

    fun onCaptureGranted() {
        _captureGranted.value = true
    }

    fun completeOnboarding() {
        _onboardingStartAtTap.value = false
        _onboarded.value = true
        viewModelScope.launch { runCatching { prefs.setOnboardingDone(true) } }
    }

    /** Buka lagi layar setup akses tanpa menghapus pairing/backend yang ada. */
    fun reopenOnboarding(atTap: Boolean = true) {
        _onboardingStartAtTap.value = atTap
        _onboarded.value = false
        viewModelScope.launch { runCatching { prefs.setOnboardingDone(false) } }
    }

    fun refreshBackend(onDone: ((BackendUi) -> Unit)? = null) {
        viewModelScope.launch {
            val ui = refreshBackendAsync()
            onDone?.invoke(ui)
        }
    }

    fun connectBackend(preference: BackendPreference, onDone: ((BackendUi) -> Unit)? = null) {
        viewModelScope.launch {
            _backendBusy.value = true
            val app = getApplication<Application>()
            val status = withContext(Dispatchers.IO) {
                BackendManager.connect(app, preference)
            }
            publishBackend(status)
            if (status.activeName != null) {
                runCatching { BackendPrefs(app).save(preference) }
            }
            if (preference == BackendPreference.ADB) refreshAdbUiAsync()
            _backendBusy.value = false
            onDone?.invoke(_backend.value)
        }
    }

    /** Auto-check akses tap tanpa memunculkan prompt root. */
    fun autoCheckTapAccess(onDone: ((BackendUi) -> Unit)? = null) {
        viewModelScope.launch {
            _backendBusy.value = true
            val app = getApplication<Application>()
            val status = withContext(Dispatchers.IO) {
                BackendManager.connect(app, BackendPreference.AUTO)
            }
            publishBackend(status)
            _backendBusy.value = false
            onDone?.invoke(_backend.value)
        }
    }

    fun startAdbPairing() {
        AdbSetupManager.startPairing(getApplication())
    }

    fun refreshAdbPortState() {
        if (AdbSetupManager.state.value.busy) return
        if (adbProbeJob?.isActive == true) return
        adbProbeJob = viewModelScope.launch {
            val current = _adbUi.value
            _adbUi.value = current.copy(portState = AdbSetupManager.PortState.CHECKING)
            val state = AdbSetupManager.probeLocalPort(getApplication())
            _adbUi.value = _adbUi.value.copy(portState = state)
            if (state == AdbSetupManager.PortState.CLOSED &&
                AdbKeyStore(getApplication()).exists()
            ) {
                AdbSetupManager.startPairing(getApplication())
            } else if (state == AdbSetupManager.PortState.OPEN_AUTHORIZED ||
                state == AdbSetupManager.PortState.OPEN_APPROVAL
            ) {
                AdbSetupManager.startPairing(getApplication())
            }
        }
    }

    fun cancelAdbPairing() {
        AdbSetupManager.cancelPairing(getApplication())
        viewModelScope.launch { refreshAdbUiAsync() }
    }

    fun dismissAdbError() {
        AdbSetupManager.dismissError()
    }

    fun reconnectAdb() {
        AdbReconnectService.start(getApplication())
        showToast("Menyambungkan ulang ADB\u2026")
    }

    fun setAdbTcpMode(enabled: Boolean) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val result = AdbSetupManager.setTcpMode(app, enabled)
            refreshAdbUiAsync()
            if (result.isSuccess) {
                showToast(if (enabled) "Mode TCP aktif" else "Mode TCP nonaktif")
                refreshBackend()
            } else {
                showToast(result.exceptionOrNull()?.message ?: "Gagal mengubah Mode TCP")
            }
        }
    }

    fun setAdbExperimentalNoWifi(enabled: Boolean) {
        AdbSetupManager.setExperimentalNoWifi(getApplication(), enabled)
        viewModelScope.launch {
            refreshAdbUiAsync()
            showToast(
                if (enabled) {
                    "Eksperimen tanpa Wi-Fi aktif"
                } else {
                    "Eksperimen tanpa Wi-Fi nonaktif"
                },
            )
        }
    }

    fun resetTapMethod() {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val status = withContext(Dispatchers.IO) {
                AdbSetupManager.reset(app)
                BackendManager.disconnect()
                runCatching { BackendPrefs(app).save(BackendPreference.AUTO) }
                BackendManager.refreshBaseStatus()
            }
            publishBackend(status)
            refreshAdbUiAsync()
            refreshPermissions()
            _onboardingStartAtTap.value = true
            _onboarded.value = false
            runCatching { prefs.setOnboardingDone(false) }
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
        val app = getApplication<Application>()
        val status = withContext(Dispatchers.IO) {
            val preference = BackendPrefs(app).load()
            val current = BackendManager.current()
            val result = if (current == null) {
                val safePreference = com.fishbot.input.BackendPolicy.quietStartPreference(
                    preference,
                )
                BackendManager.connect(app, safePreference)
            } else if (!current.isAlive()) {
                if (preference == BackendPreference.ROOT) {
                    BackendManager.refreshBaseStatus()
                } else {
                    BackendManager.connect(app, preference)
                }
            } else {
                BackendManager.refreshBaseStatus()
            }
            maybeAutoReconnectAdb(app, preference)
            result
        }
        publishBackend(status)
        return _backend.value
    }

    /** Hidupkan lagi helper ADB bila metode tap ADB mati dan pengaturan sudah ada. */
    private fun maybeAutoReconnectAdb(app: Application, preference: BackendPreference) {
        if (preference != BackendPreference.ADB && preference != BackendPreference.AUTO) return
        if (BackendManager.current()?.isAlive() == true) return
        val phase = AdbSetupManager.state.value.phase
        if (phase != AdbSetupManager.Phase.IDLE &&
            phase != AdbSetupManager.Phase.CONNECTED
        ) {
            return
        }
        val adbPrefs = AdbPrefs(app)
        if (!adbPrefs.autoStart || adbPrefs.endpoint() == null) return
        if (!AdbKeyStore(app).exists()) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastAdbReconnectAttemptAt < ADB_RECONNECT_RETRY_MS) return
        lastAdbReconnectAttemptAt = now
        AdbReconnectService.start(app)
    }

    private suspend fun refreshAdbUiAsync() {
        val app = getApplication<Application>()
        val prefs = AdbPrefs(app)
        val paired = withContext(Dispatchers.IO) { AdbKeyStore(app).exists() }
        _adbUi.value = AdbUi(
            paired = paired,
            portState = _adbUi.value.portState,
            tcpMode = prefs.tcpMode,
            experimentalNoWifi = prefs.experimentalNoWifi,
            autoStart = prefs.autoStart,
        )
    }

    fun refreshAdbUi() {
        viewModelScope.launch { refreshAdbUiAsync() }
    }

    private fun publishBackend(status: BackendStatus) {
        _backend.value = BackendUi(
            shizukuAlive = status.shizukuAlive,
            shizukuAvailable = status.shizukuAlive && status.shizukuPermission,
            rootAvailable = status.rootGranted == true,
            adbAvailable = status.adbAvailable,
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
