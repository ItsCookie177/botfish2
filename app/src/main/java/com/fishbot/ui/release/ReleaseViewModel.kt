package com.fishbot.ui.release

import android.app.Application
import android.content.Context
import android.content.Intent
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
import com.fishbot.control.Session
import com.fishbot.control.SessionClock
import com.fishbot.input.BackendManager
import com.fishbot.input.BackendPrefs
import com.fishbot.input.BackendPreference
import com.fishbot.input.BackendStatus
import com.fishbot.overlay.ToggleOverlayService
import com.fishbot.vision.ButtonDetector
import com.fishbot.vision.Frame
import com.fishbot.vision.GameState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

data class BackendUi(
    val shizukuAlive: Boolean = false,
    val shizukuAvailable: Boolean = false,
    val rootAvailable: Boolean = false,
    val activeName: String? = null,
    val message: String = "Belum tersambung",
) {
    val anyAvailable: Boolean get() = shizukuAvailable || rootAvailable
}

data class HomeData(
    val ready: Boolean,
    val startAllowed: Boolean,
    val running: Boolean,
    val captureRunning: Boolean,
    val backendName: String?,
    val durationSec: Long,
    val fishCount: Int,
    val overlayShown: Boolean,
    val starting: Boolean,
    val buttonDetected: Boolean,
)

class ReleaseViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = ReleasePrefs(app)
    private val featurePrefs = FeaturePrefs(app)
    private val historyStore = SessionHistoryStore(app)

    private val _loaded = MutableStateFlow(false)
    private val _loadError = MutableStateFlow<String?>(null)
    private val _onboarded = MutableStateFlow<Boolean?>(null)
    val onboarded: StateFlow<Boolean?> = _onboarded.asStateFlow()

    private val _overlayPermission = MutableStateFlow(false)
    private val _captureGranted = MutableStateFlow(false)
    private val _captureRunning = MutableStateFlow(false)
    private val _botRunning = MutableStateFlow(false)
    private val _overlayShown = MutableStateFlow(false)
    private val _buttonDetected = MutableStateFlow(false)
    private val _buttonMismatch = MutableStateFlow(false)
    private val _durationSec = MutableStateFlow(0L)
    private val _gameState = MutableStateFlow<GameState?>(null)
    private val _backend = MutableStateFlow(BackendUi())
    private val _features = MutableStateFlow(FeatureSettings.snapshot())
    private val _delayMs = MutableStateFlow(1_400)
    private val _history = MutableStateFlow<List<SessionEntry>>(emptyList())
    private val _previewFrame = MutableStateFlow<Frame?>(null)
    private val _toast = MutableStateFlow<String?>(null)
    private val _starting = MutableStateFlow(false)

    private var lastRunning = false
    private var lastCaptureRunning = false

    val overlayPermission: StateFlow<Boolean> = _overlayPermission.asStateFlow()
    val captureGranted: StateFlow<Boolean> = _captureGranted.asStateFlow()
    val captureRunning: StateFlow<Boolean> = _captureRunning.asStateFlow()
    val botRunning: StateFlow<Boolean> = _botRunning.asStateFlow()
    val overlayShown: StateFlow<Boolean> = _overlayShown.asStateFlow()
    val buttonDetected: StateFlow<Boolean> = _buttonDetected.asStateFlow()
    val buttonMismatch: StateFlow<Boolean> = _buttonMismatch.asStateFlow()
    val gameState: StateFlow<GameState?> = _gameState.asStateFlow()
    val features: StateFlow<AutoFeatures> = _features.asStateFlow()
    val delayMs: StateFlow<Int> = _delayMs.asStateFlow()
    val history: StateFlow<List<SessionEntry>> = _history.asStateFlow()
    val previewFrame: StateFlow<Frame?> = _previewFrame.asStateFlow()
    val toast: StateFlow<String?> = _toast.asStateFlow()
    val starting: StateFlow<Boolean> = _starting.asStateFlow()
    val backend: StateFlow<BackendUi> = _backend.asStateFlow()
    val loadError: StateFlow<String?> = _loadError.asStateFlow()
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _homeState = MutableStateFlow<UiState<HomeData>>(UiState.Loading)
    val homeState: StateFlow<UiState<HomeData>> = _homeState.asStateFlow()

    init {
        refreshPermissions()
        viewModelScope.launch {
            runCatching {
                val done = prefs.onboardingDone()
                val savedDelay = prefs.delayMs()
                val buttonDetected = prefs.buttonCalibrated()
                val savedFeatures = featurePrefs.load()
                FeatureSettings.apply(savedFeatures)
                val savedHistory = historyStore.load()
                deleteLegacyCalibrationFiles()
                withContext(Dispatchers.Main) {
                    _onboarded.value = done
                    _buttonDetected.value = buttonDetected
                    val hold = if (savedDelay in 200..3_000) savedDelay else 1_400
                    _delayMs.value = hold
                    BotSettings.castDelay.value = hold.toLong()
                    _features.value = savedFeatures
                    _history.value = savedHistory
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
                val preference = BackendPrefs(getApplication()).load()
                val status = withContext(Dispatchers.IO) {
                    BackendManager.connect(getApplication(), preference)
                }
                publishBackend(status)
            }
        }
        viewModelScope.launch { trackRuntime() }
        // Panel overlay dan halaman Fitur memakai nilai yang sama.
        viewModelScope.launch {
            BotSettings.castDelay.collect { ms ->
                val value = ms.toInt()
                if (_delayMs.value != value) _delayMs.value = value
            }
        }
    }

    fun refreshPermissions() {
        val context = getApplication<Application>()
        _overlayPermission.value = Settings.canDrawOverlays(context)
    }

    fun onCaptureGranted() {
        _captureGranted.value = true
    }

    fun startBot() {
        if (_starting.value) return
        if (!_overlayPermission.value) {
            showToast("Izin tampil di atas aplikasi belum diberikan")
            return
        }
        if (BackendManager.current() == null) {
            showToast("Backend belum tersambung")
            return
        }
        if (!_buttonDetected.value) {
            _buttonMismatch.value = true
            return
        }
        _starting.value = true
        viewModelScope.launch {
            val matches = runCatching { verifyButtonPosition() }.getOrDefault(true)
            if (!matches) {
                _buttonMismatch.value = true
                _starting.value = false
                return@launch
            }
            beginBot()
        }
    }

    private suspend fun verifyButtonPosition(): Boolean {
        if (!CaptureBus.running.value) return true
        val frame = CaptureBus.preview.value?.frame ?: return true
        val saved = prefs.calibration().button
        val rect = withContext(Dispatchers.Default) { ButtonDetector.detect(frame) }
            ?: return false
        val savedX = (saved.x + saved.w / 2f) / 100f
        val savedY = (saved.y + saved.h / 2f) / 100f
        val foundX = (rect.left + rect.right) / 2f
        val foundY = (rect.top + rect.bottom) / 2f
        return abs(foundX - savedX) <= 0.06f && abs(foundY - savedY) <= 0.06f
    }

    private fun beginBot() {
        val context = getApplication<Application>()
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, ToggleOverlayService::class.java),
            )
        }.onFailure { showToast("Gagal membuka overlay: ${it.message}") }
        BotSettings.error = null
        BotSettings.bigBiteStop = false
        BotSettings.running = true
        SessionClock.resume()
        _overlayShown.value = true
        _starting.value = false
        showToast("Bot dimulai")
    }

    fun clearButtonMismatch() {
        _buttonMismatch.value = false
    }

    fun stopBot() {
        val context = getApplication<Application>()
        BotSettings.running = false
        SessionClock.stop()
        CaptureService.stop(context)
        runCatching { context.stopService(Intent(context, ToggleOverlayService::class.java)) }
        _overlayShown.value = false
        _captureGranted.value = false
        showToast("Sesi disimpan ke riwayat")
    }

    fun toggleOverlay() {
        val context = getApplication<Application>()
        if (!Settings.canDrawOverlays(context)) {
            _overlayShown.value = false
            showToast("Izin overlay belum diberikan")
            return
        }
        if (_overlayShown.value) {
            runCatching { context.stopService(Intent(context, ToggleOverlayService::class.java)) }
            _overlayShown.value = false
            showToast("Overlay disembunyikan")
        } else {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, ToggleOverlayService::class.java),
                )
            }.onFailure { showToast("Gagal: ${it.message}") }
            _overlayShown.value = true
            showToast("Overlay ditampilkan")
        }
    }

    fun setFeature(key: String, value: Boolean) {
        // Tas penuh selalu aktif dan tidak bisa dimatikan dari layar.
        if (key == "tas") return
        val current = _features.value
        val next = when (key) {
            "lempar" -> current.copy(lempar = value)
            "mini" -> current.copy(minigame = value)
            "tutup" -> current.copy(tutup = value)
            "anti" -> current.copy(antiStuck = value)
            "tas" -> current.copy(bagPenuh = value)
            "garis" -> current.copy(garis = value)
            else -> return
        }
        _features.value = next
        FeatureSettings.apply(next)
        viewModelScope.launch {
            runCatching { featurePrefs.save(next) }
                .onFailure { showToast("Gagal menyimpan fitur") }
        }
        showToast("Tersimpan")
    }

    fun setDelay(value: Int) {
        val snapped = ((value.toFloat() / 50f).roundToInt() * 50).coerceIn(200, 3_000)
        _delayMs.value = snapped
        BotSettings.castDelay.value = snapped.toLong()
    }

    fun persistDelay() {
        viewModelScope.launch {
            runCatching { prefs.setDelayMs(_delayMs.value) }
                .onFailure { showToast("Gagal menyimpan delay") }
        }
    }

    private suspend fun deleteLegacyCalibrationFiles() = withContext(Dispatchers.IO) {
        runCatching {
            File(getApplication<Application>().filesDir, "calibration").deleteRecursively()
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            runCatching { historyStore.clear() }
                .onSuccess {
                    _history.value = emptyList()
                    showToast("Riwayat dihapus")
                }
                .onFailure { showToast("Gagal menghapus riwayat") }
        }
    }

    fun completeOnboarding() {
        _onboarded.value = true
        viewModelScope.launch { runCatching { prefs.setOnboardingDone(true) } }
    }

    fun refreshBackend() {
        viewModelScope.launch { refreshBackendAsync() }
    }

    fun connectBackend(preference: BackendPreference) {
        viewModelScope.launch {
            val status = withContext(Dispatchers.IO) {
                BackendManager.connect(getApplication(), preference)
            }
            publishBackend(status)
        }
    }

    fun showToast(message: String) {
        _toast.value = message
        viewModelScope.launch {
            delay(2200)
            if (_toast.value == message) _toast.value = null
        }
    }

    private suspend fun refreshBackendAsync() {
        val status = withContext(Dispatchers.IO) {
            if (BackendManager.current() == null) {
                BackendManager.connect(getApplication(), BackendPrefs(getApplication()).load())
            } else {
                BackendManager.refreshBaseStatus()
            }
        }
        publishBackend(status)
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
        var lastPreviewAt = 0L
        var lastButtonCheck = 0L
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val running = BotSettings.running
            val captureRunning = CaptureBus.running.value
            val preview = CaptureBus.preview.value

            if (running && !lastRunning) {
                if (_backend.value.activeName == null) {
                    _botRunning.value = false
                    BotSettings.running = false
                    SessionClock.stop(now)
                } else {
                    SessionClock.startIfIdle(now)
                }
            }
            if (!running && lastRunning) {
                SessionClock.stop(now)
                saveFinishedSession(now)
            }
            lastRunning = running
            lastCaptureRunning = captureRunning

            _botRunning.value = running
            _captureRunning.value = captureRunning
            _overlayPermission.value = Settings.canDrawOverlays(getApplication())
            if (now - lastButtonCheck > 2_000) {
                lastButtonCheck = now
                val detected = withContext(Dispatchers.IO) {
                    runCatching { prefs.buttonCalibrated() }.getOrDefault(false)
                }
                _buttonDetected.value = detected
                if (detected) _buttonMismatch.value = false
            }
            _gameState.value = if (preview?.bigBiteActive == true) {
                GameState.BIG_BITE
            } else {
                preview?.state
            }
            val fishCount = Session.fish
            _durationSec.value = SessionClock.elapsedMs(now) / 1000
            _backend.value = _backend.value.copy(
                activeName = BackendManager.current()?.name ?: _backend.value.activeName,
            )
            if (preview != null && now - lastPreviewAt > 1000) {
                lastPreviewAt = now
                _previewFrame.value = preview.frame
            }
            _homeState.value = when {
                !_loaded.value -> UiState.Loading
                _loadError.value != null -> UiState.Error(_loadError.value.orEmpty())
                else -> UiState.Content(
                    HomeData(
                        ready = _overlayPermission.value &&
                            (_captureGranted.value || _captureRunning.value) &&
                            _backend.value.activeName != null,
                        startAllowed = _overlayPermission.value &&
                            _backend.value.activeName != null,
                        running = running,
                        captureRunning = captureRunning,
                        backendName = _backend.value.activeName,
                        durationSec = _durationSec.value,
                        fishCount = fishCount,
                        overlayShown = _overlayShown.value,
                        starting = _starting.value,
                        buttonDetected = _buttonDetected.value,
                    ),
                )
            }
            delay(500)
        }
    }

    private fun saveFinishedSession(now: Long) {
        val duration = SessionClock.elapsedMs(now) / 1000
        if (duration < 5) return
        val error = BotSettings.error
        val bigBite = BotSettings.bigBiteStop
        val bag = BotSettings.bagAlertUntil > SystemClock.uptimeMillis()
        BotSettings.bigBiteStop = false
        val status = when {
            bigBite -> "Big bite"
            error != null -> error
            bag -> "Tas penuh"
            !lastCaptureRunning -> "Capture terputus"
            else -> "Dihentikan manual"
        }
        val kind = when {
            bigBite -> ""
            error != null -> "r"
            bag -> ""
            !lastCaptureRunning -> "r"
            else -> "g"
        }
        val entry = SessionEntry(
            epochMillis = System.currentTimeMillis(),
            durationSec = duration,
            status = status,
            kind = kind,
        )
        viewModelScope.launch {
            runCatching { historyStore.add(entry) }
                .onSuccess { _history.value = historyStore.load() }
        }
    }

    companion object {
        fun captureIntent(context: Context): Intent? = runCatching {
            val manager = context.getSystemService(android.media.projection.MediaProjectionManager::class.java)
            manager.createScreenCaptureIntent()
        }.getOrNull()
    }
}
