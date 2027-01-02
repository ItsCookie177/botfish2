package com.fishbot.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.fishbot.R
import com.fishbot.capture.CaptureBus
import com.fishbot.control.BotSettings
import com.fishbot.control.FeatureSettings
import com.fishbot.control.Session
import com.fishbot.control.SessionClock
import com.fishbot.input.BackendManager
import com.fishbot.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Mencatat sesi bot ke SQLite dan memantau metode tap saat bot berjalan.
 *
 * Sesi = periode BotSettings.running true -> false. Bila Shizuku/root putus
 * di tengah sesi, bot dijeda (timer berhenti, running=false) tanpa menutup
 * sesi; begitu metode aktif lagi, bot lanjut otomatis. Kalau sesi berakhir
 * saat masih terputus, statusnya Error dengan penyebab koneksi terputus.
 *
 * Singleton proses: dimulai dari [com.fishbot.FishBotApp], jadi tetap jalan
 * walau Activity dimatikan saat game di depan.
 */
object SessionRecorder {

    private const val TAG = "FishBot"
    private const val CHANNEL_ID = "fishbot_session"
    private const val NOTIFICATION_ID = 7
    const val CAUSE_DISCONNECT = "Koneksi metode tap terputus"
    private const val PAUSE_ERROR_TEXT = "Bot dijeda \u00B7 Terputus"
    private const val TAP_ALIVE_FAILURE_LIMIT = 3

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val tapAliveDebounce = TapAliveDebounce(TAP_ALIVE_FAILURE_LIMIT)

    private var app: Context? = null
    private var db: SessionDb? = null
    private var job: Job? = null

    private var active: ActiveSession? = null
    private var lastRunning = false
    private var lastOverlay = false

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    private val _live = MutableStateFlow<LiveSession?>(null)
    val live: StateFlow<LiveSession?> = _live.asStateFlow()

    private val _sessions = MutableStateFlow<List<SessionRecord>>(emptyList())
    val sessions: StateFlow<List<SessionRecord>> = _sessions.asStateFlow()

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    data class LiveSession(
        val fish: Int,
        val minigameAttempts: Int,
        val minigameWins: Int,
        val bigBiteCaught: Int,
        val durationSec: Long = 0L,
    ) {
        val minigameRate: Float?
            get() = if (minigameAttempts <= 0) {
                null
            } else {
                (minigameWins.toFloat() / minigameAttempts).coerceIn(0f, 1f)
            }
    }

    private class ActiveSession(
        val startedAt: Long,
        val mode: String,
        val tapMethod: String,
        val baseFish: Int,
        val baseAttempts: Int,
        val baseWins: Int,
        val baseBig: Int,
        var pausedByDisconnect: Boolean = false,
        var pausedAt: Long = 0L,
        var pausedTotalMs: Long = 0L,
    )

    @Synchronized
    fun start(context: Context) {
        if (job != null) return
        val application = context.applicationContext
        app = application
        db = SessionDb(application)
        createChannel(application)
        scope.launch {
            runCatching { db?.all()?.let { _sessions.value = it } }
                .onFailure { Log.e(TAG, "gagal memuat riwayat sesi", it) }
            _ready.value = true
        }
        job = scope.launch {
            while (isActive) {
                runCatching { tick() }.onFailure { Log.e(TAG, "session tick gagal", it) }
                delay(1_000)
            }
        }
    }

    /** Dipanggil UI saat overlay ditutup; mengakhiri sesi aktif bila ada. */
    fun finishActive() {
        val record = synchronized(lock) {
            val session = active ?: return
            active = null
            tapAliveDebounce.reset()
            _paused.value = false
            _live.value = null
            val status = if (session.pausedByDisconnect) SessionStatus.ERROR else SessionStatus.DIHENTIKAN
            val cause = if (session.pausedByDisconnect) disconnectCause() else null
            buildRecord(session, System.currentTimeMillis(), status, cause)
        }
        cancelPauseNotification()
        if (record != null) scope.launch { persist(record) }
    }

    fun refresh() {
        scope.launch {
            runCatching { db?.all()?.let { _sessions.value = it } }
                .onFailure { Log.e(TAG, "gagal memuat riwayat sesi", it) }
            _ready.value = true
        }
    }

    fun clearAll(onDone: (Boolean) -> Unit = {}) {
        scope.launch {
            val ok = runCatching {
                db?.clear()
                _sessions.value = emptyList()
            }.isSuccess
            if (!ok) runCatching { db?.all()?.let { _sessions.value = it } }
            onDone(ok)
        }
    }

    private fun tick() {
        var startNotification = false
        var cancelNotification = false
        val finished: SessionRecord? = synchronized(lock) {
            val now = System.currentTimeMillis()
            var toWrite: SessionRecord? = null

            val running = BotSettings.running
            val overlay = CaptureBus.overlayRunning.value
            val session = active

            if (overlay && !lastOverlay) {
                // overlay baru tampil; belum ada bot yang jalan
            }
            if (!overlay && lastOverlay) {
                // Overlay ditutup (juga saat service dihentikan sistem): bot ikut berhenti.
                if (BotSettings.running) {
                    BotSettings.running = false
                    SessionClock.stop()
                }
                tapAliveDebounce.reset()
                if (session != null) {
                    active = null
                    _paused.value = false
                    val status = if (session.pausedByDisconnect) SessionStatus.ERROR else SessionStatus.DIHENTIKAN
                    val cause = if (session.pausedByDisconnect) disconnectCause() else null
                    toWrite = buildRecord(session, now, status, cause)
                    cancelNotification = true
                }
                _live.value = null
            } else if (running && overlay && active == null) {
                tapAliveDebounce.reset()
                active = ActiveSession(
                    startedAt = now,
                    mode = FeatureSettings.snapshot().mode.label,
                    tapMethod = backendModeLabel(),
                    baseFish = Session.fish,
                    baseAttempts = Session.minigameAttempts,
                    baseWins = Session.minigameWins,
                    baseBig = Session.bigBiteCaught,
                )
                _live.value = LiveSession(0, 0, 0, 0, 0)
            } else if (!running && lastRunning && session != null) {
                // Sesi berakhir normal lewat tombol bot di overlay/big bite.
                active = null
                tapAliveDebounce.reset()
                _paused.value = false
                val status = when {
                    session.pausedByDisconnect -> SessionStatus.ERROR
                    BotSettings.bigBiteStop -> SessionStatus.SELESAI
                    BotSettings.error != null -> SessionStatus.ERROR
                    else -> SessionStatus.DIHENTIKAN
                }
                val cause = when {
                    session.pausedByDisconnect -> disconnectCause()
                    status == SessionStatus.ERROR -> BotSettings.error
                    else -> null
                }
                toWrite = buildRecord(session, now, status, cause)
                // Simpan angka sesi yang baru selesai sampai overlay ditutup.
                _live.value = snapshot(session, now)
                if (status == SessionStatus.ERROR && session.pausedByDisconnect) cancelNotification = true
            } else if (running && session != null && !session.pausedByDisconnect) {
                if (isTapMethodAlive()) {
                    tapAliveDebounce.ok()
                } else {
                    val reachedLimit = tapAliveDebounce.fail()
                    if (!reachedLimit) {
                        Log.w(
                            TAG,
                            "tap method belum responsif " +
                                "(${tapAliveDebounce.failuresSoFar}/$TAP_ALIVE_FAILURE_LIMIT)",
                        )
                    } else {
                        tapAliveDebounce.reset()
                        session.pausedByDisconnect = true
                        session.pausedAt = now
                        _paused.value = true
                        BotSettings.error = PAUSE_ERROR_TEXT
                        BotSettings.running = false
                        SessionClock.stop()
                        startNotification = true
                    }
                }
            } else if (session != null && session.pausedByDisconnect) {
                if (isTapMethodAlive()) {
                    tapAliveDebounce.reset()
                    if (session.pausedAt > 0L) {
                        session.pausedTotalMs += (now - session.pausedAt).coerceAtLeast(0L)
                        session.pausedAt = 0L
                    }
                    session.pausedByDisconnect = false
                    _paused.value = false
                    BotSettings.error = null
                    BotSettings.running = true
                    SessionClock.resume()
                    cancelNotification = true
                }
            }

            lastRunning = BotSettings.running
            lastOverlay = overlay
            active?.let { current -> _live.value = snapshot(current, now) }
            toWrite
        }

        if (startNotification) notifyPaused()
        if (cancelNotification) cancelPauseNotification()
        if (finished != null) scope.launch { persist(finished) }
    }

    private fun snapshot(session: ActiveSession, now: Long): LiveSession {
        val pausedNow = if (session.pausedAt > 0L) {
            (now - session.pausedAt).coerceAtLeast(0L)
        } else {
            0L
        }
        val durationMs = ((now - session.startedAt) - session.pausedTotalMs - pausedNow)
            .coerceAtLeast(0L)
        return LiveSession(
            fish = (Session.fish - session.baseFish).coerceAtLeast(0),
            minigameAttempts = (Session.minigameAttempts - session.baseAttempts).coerceAtLeast(0),
            minigameWins = (Session.minigameWins - session.baseWins).coerceAtLeast(0),
            bigBiteCaught = (Session.bigBiteCaught - session.baseBig).coerceAtLeast(0),
            durationSec = durationMs / 1000L,
        )
    }

    private fun buildRecord(
        session: ActiveSession,
        endedAt: Long,
        status: SessionStatus,
        cause: String?,
    ): SessionRecord? {
        val pausedNow = if (session.pausedAt > 0L) {
            (endedAt - session.pausedAt).coerceAtLeast(0L)
        } else {
            0L
        }
        val totalMs = ((endedAt - session.startedAt) - session.pausedTotalMs - pausedNow).coerceAtLeast(0L)
        val durationSec = totalMs / 1000L
        val fish = (Session.fish - session.baseFish).coerceAtLeast(0)
        return SessionRecord(
            startedAt = session.startedAt,
            endedAt = endedAt,
            durationSec = durationSec,
            fish = fish,
            minigameAttempts = (Session.minigameAttempts - session.baseAttempts).coerceAtLeast(0),
            minigameWins = (Session.minigameWins - session.baseWins).coerceAtLeast(0),
            bigBite = (Session.bigBiteCaught - session.baseBig).coerceAtLeast(0),
            status = status,
            cause = cause,
            mode = session.mode,
            tapMethod = session.tapMethod,
        )
    }

    private suspend fun persist(record: SessionRecord) {
        runCatching {
            db?.insert(record)
            _sessions.value = db?.all().orEmpty()
        }.onFailure { Log.e(TAG, "gagal menyimpan sesi", it) }
    }

    private fun backendModeLabel(): String {
        val name = BackendManager.current()?.name ?: BackendManager.status().activeName
        return when {
            name == null -> "Belum ada"
            name.startsWith("Shizuku", ignoreCase = true) -> "Shizuku"
            name.startsWith("Root", ignoreCase = true) -> "Root"
            name.startsWith("ADB", ignoreCase = true) -> "ADB FishBot"
            else -> name.substringBefore(" (")
        }
    }

    private fun disconnectCause(): String {
        val label = backendModeLabel()
        return "Koneksi ${if (label == "Belum ada") "metode tap" else label} terputus"
    }

    private fun isTapMethodAlive(): Boolean {
        val current = BackendManager.current() ?: return false
        if (!current.isAlive()) return false
        // Writer root / socket helper ADB yang persisten adalah bukti langsung
        // jalur injeksi hidup; refreshBaseStatus() untuk root bisa null sesaat.
        if (current.name.startsWith("Root", ignoreCase = true) ||
            current.name.startsWith("ADB", ignoreCase = true)
        ) {
            return true
        }
        val status = runCatching { BackendManager.refreshBaseStatus() }
            .getOrElse { BackendManager.status() }
        return status.shizukuAlive && status.shizukuPermission
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Status sesi FishBot",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "Bot dijeda saat metode tap terputus" },
        )
    }

    private fun notifyPaused() {
        val context = app ?: return
        runCatching {
            val intent = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pending = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_fishbot)
                .setContentTitle("Bot dijeda \u00B7 Terputus")
                .setContentText("Koneksi metode tap terputus. Bot lanjut otomatis saat tersambung.")
                .setContentIntent(pending)
                .setAutoCancel(true)
                .build()
            context.getSystemService(NotificationManager::class.java)
                ?.notify(NOTIFICATION_ID, notification)
        }.onFailure { Log.w(TAG, "notifikasi jeda gagal: ${it.message}") }
    }

    private fun cancelPauseNotification() {
        val context = app ?: return
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        }
    }
}
