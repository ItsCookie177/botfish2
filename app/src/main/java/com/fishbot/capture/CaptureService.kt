package com.fishbot.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.fishbot.BuildConfig
import com.fishbot.R
import com.fishbot.control.AutoAction
import com.fishbot.control.AutoFeatures
import com.fishbot.control.AutoFisher
import com.fishbot.control.BagCheckOutcome
import com.fishbot.control.BagCheckScheduler
import com.fishbot.control.BigBiteAction
import com.fishbot.control.BigBiteResponse
import com.fishbot.control.BigBiteScheduler
import com.fishbot.control.BigBiteStopGate
import com.fishbot.control.BigBiteTuning
import com.fishbot.control.BotSettings
import com.fishbot.control.FeatureSettings
import com.fishbot.control.CastLearning
import com.fishbot.control.CastLearningStore
import com.fishbot.control.CastMode
import com.fishbot.control.CastPlanner
import com.fishbot.control.CastSink
import com.fishbot.control.CastSinkFactory
import com.fishbot.control.CastTuning
import com.fishbot.control.Controller
import com.fishbot.control.FrameEvidence
import com.fishbot.control.FishingStateMachine
import com.fishbot.control.ProfileAction
import com.fishbot.control.ProfileRecovery
import com.fishbot.control.SessionClock
import com.fishbot.control.Session
import com.fishbot.control.FrameStamp
import com.fishbot.control.TapFreshness
import com.fishbot.input.BackendManager
import com.fishbot.input.InputBackend
import com.fishbot.overlay.CaptureHistoryBus
import com.fishbot.overlay.CaptureHistoryEntry
import com.fishbot.overlay.OverlayPrefs
import com.fishbot.overlay.PillAlertRuntime
import com.fishbot.overlay.PillConfig
import com.fishbot.overlay.PillAlertSpecs
import com.fishbot.overlay.PillAlerts
import com.fishbot.overlay.PillEvent
import com.fishbot.ui.release.ReleasePrefs
import com.fishbot.ui.release.toCalibration
import com.fishbot.ui.release.toNormRect
import com.fishbot.vision.BarDetectNative
import com.fishbot.vision.BarReading
import com.fishbot.vision.BigBiteCandidate
import com.fishbot.vision.Calibration
import com.fishbot.vision.Detector
import com.fishbot.vision.Frame
import com.fishbot.vision.FrameMap
import com.fishbot.vision.GameState
import com.fishbot.vision.HudButton
import com.fishbot.vision.NormPoint
import com.fishbot.vision.NormRect
import com.fishbot.vision.PanelKind
import com.fishbot.vision.ProfileHit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/** Scope proses untuk menulis riwayat capture walau service sedang berhenti. */
private val captureHistoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/**
 * Foreground service holding the MediaProjection session. Publishes detection
 * snapshots through [CaptureBus]; during MINIGAME it also drives the
 * hold/release controller through the active input backend.
 */
class CaptureService : Service(), CaptureEngine.Listener {

    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var detector = Detector()
    @Volatile private var activeCalibration = Calibration.Default
    @Volatile private var frameStamp: FrameStamp? = null
    private var frameSeq = 0L
    @Volatile private var captureGeneration = 0L
    private val fsm = FishingStateMachine()
    private val controller = Controller()
    private val autoFisher = AutoFisher()
    private val profileRecovery = ProfileRecovery()
    private val bagChecks = BagCheckScheduler()
    private val bigBiteScheduler = BigBiteScheduler()
    private val bigBiteStopGate = BigBiteStopGate()
    private var bigBiteAlerted = false
    @Volatile private var bigBiteFramePresent = false
    /** Scan window opened only after the Angkat/strike tap is sent. */
    private var bigBitePostHookUntil = 0L
    private var lastBigBiteFramePoint: Pair<Float, Float>? = null
    private var lastBigBiteScreenPoint: Pair<Float, Float>? = null
    private val castPlanner = CastPlanner()
    private val castLearningStore by lazy { CastLearningStore(this) }
    private val releasePrefs by lazy { ReleasePrefs(this) }
    private val overlayPrefs by lazy { OverlayPrefs(this) }
    @Volatile private var historyRecorded = false
    @Volatile private var calibratedHoldPoint: NormPoint? = null
    @Volatile private var calibratedButtonRoi: NormRect? = null
    @Volatile private var calibratedBagRoi: NormRect? = null
    private val castSink: CastSink? by lazy { CastSinkFactory.create(this) }
    private val castScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var castLearning = CastLearning()
    private var castId = 0
    private var castTWriteMs = 0L
    private var awaitingGone = false
    private var ratioAtRelease: Float? = null
    private var castMode: CastPlanner.Mode? = null
    private var castFullRowsUsed = 0f
    private var castPeakRows = 0f
    private var castReleasedTsMs = 0L
    private var castFinishedAt = 0L
    private var lastRatioSeenMs = 0L
    private var lastFrameTsMs = 0L
    private var lastBagRecheckMs = 0L
    private val castFrameGaps = ArrayDeque<Long>()
    private val displayManager by lazy {
        getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    }

    private var holdApplied = false
    private var lastAutoState: GameState? = null
    private var lastNonOrange: GameState? = null
    private var lastConfirmedState: GameState? = null
    /** Stage sebelumnya untuk menghitung percobaan minigame (telemetri sesi). */
    private var countedSessionStage: GameState? = null
    private var captureSessionStarted = false
    private var castActive = false
    private var castHoldDown = false
    private var castStartedAt = 0L
    private var castReleasedAt = 0L
    private var castStartTsMs = 0L
    private var botWasRunning = false
    private var debugSaver: DebugSaver? = null
    private var notificationText = "Membaca layar + auto"
    @Volatile private var barNativeFailed = false
    private val popupTapToken = AtomicLong(0L)
    private val popupTapQueuedAt = AtomicLong(0L)
    private val profileTapToken = AtomicLong(0L)
    private val profileTapQueuedAt = AtomicLong(0L)

    private var engine: CaptureEngine? = null
    private var hudBaseline: Float? = null
    private var lastExcludedLogMs = 0L
    private var lastPublish = 0L
    private var fpsWindowStart = 0L
    private var fpsFrames = 0
    private var fps = 0f

    override fun onCreate() {
        super.onCreate()
        createChannel()
        if (BuildConfig.DEBUG) runCatching { castSink?.ensure() }
        castScope.launch {
            runCatching {
                castLearning = castLearningStore.load()
                engine?.setCastFullRows(castLearning.trackRows)
            }
        }
        castScope.launch {
            CaptureBus.analysisPaused.collect { paused ->
                engine?.setAnalysisPaused(paused)
            }
        }
        castScope.launch {
            CaptureBus.analysisLowPriority.collect { low ->
                engine?.setAnalysisLowPriority(low)
            }
        }
        castScope.launch {
            runCatching {
                releasePrefs.calibrationFlow().collect { cal ->
                    val point = NormPoint(
                        x = ((cal.button.x + cal.button.w / 2f) / 100f).coerceIn(0f, 1f),
                        y = ((cal.button.y + cal.button.h / 2f) / 100f).coerceIn(0f, 1f),
                    )
                    calibratedHoldPoint = point
                    calibratedButtonRoi = cal.button.toNormRect()
                    calibratedBagRoi = cal.bag.toNormRect()
                    val nextCal = cal.toCalibration()
                    if (nextCal != activeCalibration) {
                        activeCalibration = nextCal
                        detector = Detector(nextCal)
                        engine?.setCastBarRoi(nextCal.castBar)
                        Log.i(
                            TAG,
                            "kalibrasi popup=${nextCal.popup} bar=${nextCal.barTrack} " +
                                "cast=${nextCal.castBar}",
                        )
                    }
                    CaptureBus.buttonPoint.value = point
                    Log.i(TAG, "titik tombol lempar -> ${point.x},${point.y}")
                }
            }.onFailure { Log.e(TAG, "titik tombol lempar gagal dibaca", it) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForegroundNow()

        if (engine != null) return START_NOT_STICKY
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val resultData = intent?.let {
            IntentCompat.getParcelableExtra(it, EXTRA_RESULT_DATA, Intent::class.java)
        }
        if (resultCode == 0 || resultData == null) {
            Log.e(TAG, "izin MediaProjection tidak valid")
            CaptureBus.message.value = "izin capture tidak valid"
            stopSelf()
            return START_NOT_STICKY
        }

        CaptureBus.message.value = "menyiapkan capture..."
        CaptureBus.auto.value = "auto: menunggu game"
        engine = CaptureEngine(this, resultCode, resultData, this).also {
            it.setCastFullRows(castLearning.trackRows)
            it.setCastBarRoi(activeCalibration.castBar)
            it.setAnalysisPaused(CaptureBus.analysisPaused.value)
            it.setAnalysisLowPriority(CaptureBus.analysisLowPriority.value)
            it.start()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        driveController(null, null, SystemClock.uptimeMillis())
        releaseCast(BackendManager.current(), SystemClock.uptimeMillis())
        debugSaver?.close()
        debugSaver = null
        setBigBiteTapping(false)
        CaptureBus.auto.value = "auto: berhenti"
        val current = engine
        engine = null
        current?.stop()
        CaptureBus.running.value = false
        CaptureBus.preview.value = null
        CaptureBus.message.value = "capture berhenti"
        clearTapTracking()
        profileRecovery.reset()
        Log.i(
            TAG,
            "session STOP elapsedMs=${SessionClock.elapsedMs()} fish=${Session.fish} " +
                "reason=capture_stop",
        )
        recordCaptureHistory()
        Session.captureStopped()
        captureSessionStarted = false
        castScope.cancel()
        super.onDestroy()
    }

    /** Catat satu sesi capture ke riwayat overlay saat capture dihentikan. */
    private fun recordCaptureHistory() {
        if (!captureSessionStarted || historyRecorded) return
        historyRecorded = true
        val durationSec = (SessionClock.elapsedMs() / 1000L).coerceAtLeast(0L)
        val fish = Session.fish
        if (fish == 0 && durationSec < 5L) return
        val entry = CaptureHistoryEntry(
            endedAt = System.currentTimeMillis(),
            durationSec = durationSec,
            fish = fish,
            casts = Session.casts,
            bigBite = Session.bigBiteCaught,
        )
        val prefs = overlayPrefs
        captureHistoryScope.launch {
            runCatching {
                CaptureHistoryBus.entries.value = prefs.appendCaptureHistory(entry)
            }
        }
    }

    override fun onFrame(
        frame: Frame,
        timestampNanos: Long,
        castRatio: Float?,
        castFullRows: Float,
        bigBite: BigBiteCandidate?,
        bigBiteExcluded: List<com.fishbot.vision.ExcludedBigBite>,
    ) {
        val now = SystemClock.uptimeMillis()
        val nowRealtime = SystemClock.elapsedRealtime()
        bigBiteFramePresent = bigBite != null
        val tsMs = timestampNanos / 1_000_000L
        if (lastFrameTsMs > 0L && tsMs > lastFrameTsMs) {
            castFrameGaps.addLast(tsMs - lastFrameTsMs)
            if (castFrameGaps.size > 120) castFrameGaps.removeFirst()
        }
        lastFrameTsMs = tsMs
        // Rangkaian state kini dipegang FishingStateMachine.
        // `previousState` = state terkonfirmasi frame sebelumnya, sama seperti
        // `readBar` yang tetap jalan saat state masih MINIGAME.
        val previousState = fsm.state
        val activeDetector = detector
        val cal = activeCalibration
        // Panel modal dan kelas HUD selalu dari detektor Kotlin (kartu krem +
        // teks/pil, 5 tampilan tombol HUD); hanya readBar minigame yang
        // memakai JNI bila `.so` tersedia.
        val panel = activeDetector.detectPanel(frame)
        frameSeq++
        frameStamp = FrameStamp(frameSeq, panel, now)
        val profileVisible = panel == PanelKind.PROFILE
        val profileHit: ProfileHit? = if (profileVisible) activeDetector.detectProfile(frame) else null
        val hud = if (panel == PanelKind.NONE) {
            activeDetector.classifyHud(frame, calibratedButtonRoi)
        } else {
            null
        }
        val orange = hud == HudButton.LEMPAR
        val raw: GameState? = when {
            panel == PanelKind.RESULT -> GameState.RESULT
            panel == PanelKind.PROFILE -> null
            hud == HudButton.SIAP -> GameState.IDLE
            hud == HudButton.LEMPAR -> GameState.CASTING
            hud == HudButton.KAIL || hud == HudButton.MENUNGGU -> GameState.WAITING
            hud == HudButton.ANGKAT -> GameState.STRIKE
            else -> null
        }
        if (!orange && panel != PanelKind.PROFILE) lastNonOrange = raw
        val bar = when {
            previousState != GameState.MINIGAME -> null
            BarDetectNative.loaded && !barNativeFailed -> {
                try {
                    BarDetectNative.readBar(frame, cal)
                } catch (t: Throwable) {
                    barNativeFailed = true
                    Log.e(TAG, "bar JNI gagal, fallback ke Kotlin: ${t.message}", t)
                    activeDetector.readBar(frame)
                }
            }
            else -> activeDetector.readBar(frame)
        }
        val barValid = bar != null && bar.boxBottom > bar.boxTop && bar.boxConfidence > 0f
        val evidence = FrameEvidence(
            panel = panel,
            hud = hud,
            castBarVisible = castRatio != null,
            castRatio = castRatio,
            minigameBarValid = barValid,
            barConfidence = bar?.boxConfidence ?: 0f,
            fishConfidence = bar?.fishConfidence ?: 0f,
        )
        val update = fsm.update(evidence, now)
        for (event in update.events) {
            if (event.kind == "FALLBACK") Log.w(TAG, event.toLogLine()) else Log.i(TAG, event.toLogLine())
        }
        val snapshot = update.snapshot
        val state = snapshot.state
        lastConfirmedState = state
        val castFill = if (castActive || castPlanner.startMs >= 0L || state == GameState.CASTING) {
            castRatio
        } else {
            null
        }

        val features = FeatureSettings.snapshot()
        var running = BotSettings.running
        if (state == GameState.MINIGAME && countedSessionStage != GameState.MINIGAME && running) {
            Session.minigameStarted()
        }
        countedSessionStage = state
        val justStarted = running && !botWasRunning
        if (!running && botWasRunning) {
            SessionClock.stop(nowRealtime)
            autoFisher.reset()
            profileRecovery.reset()
            clearTapTracking()
            bagChecks.reset()
            bigBiteScheduler.reset()
            bigBitePostHookUntil = 0L
            bigBiteAlerted = false
            setBigBiteTapping(false)
            hudBaseline = null
            releaseHold()
            releaseCast(BackendManager.current(), now)
        } else if (running && !botWasRunning) {
            SessionClock.resume(nowRealtime)
            Session.onBotStarted()
            autoFisher.reset()
            profileRecovery.reset()
            clearTapTracking()
            bagChecks.reset()
            bigBiteScheduler.reset()
            bigBitePostHookUntil = 0L
            bigBiteStopGate.reset()
            bigBiteAlerted = false
            BotSettings.bigBiteStop = false
            hudBaseline = null
            BotSettings.error = null
        }
        botWasRunning = running
        if (running) pollTapCompletions(now)
        if (snapshot.fishCaught && running) {
            Session.caughtFish()
            Log.i(
                TAG,
                "fish COUNT #${Session.fish} old=MINIGAME new=RESULT " +
                    "popup=${panel.name} barConf=${"%.2f".format(evidence.barConfidence)}",
            )
        }

        // Saat bot OFF karena tas penuh, cek ulang tiap 3 detik; kalau tas sudah
        // kosong, lepas latch supaya pil kembali normal (bot tetap OFF).
        if (!running && Session.bagFull && features.bagPenuh &&
            nowRealtime - lastBagRecheckMs >= BAG_RECHECK_MS
        ) {
            lastBagRecheckMs = nowRealtime
            val reading = activeDetector.readBag(frame, calibratedBagRoi)
            if (reading.templateScore > 0f && !activeDetector.isBagFull(reading)) {
                Log.i(TAG, "tas kosong lagi, latch tas penuh dilepas")
                Session.bagEmptied()
            }
        }

        var bagStopped = false
        if (!running || !features.bagPenuh || profileVisible) {
            bagChecks.reset()
        } else {
            if (state == GameState.IDLE &&
                (previousState != GameState.IDLE || justStarted)
            ) {
                bagChecks.arm(now)
            }
            if (bagChecks.pending) {
                if (state != GameState.IDLE) {
                    bagChecks.abort()
                } else {
                    val scanStart = System.nanoTime()
                    val reading = activeDetector.readBag(frame, calibratedBagRoi)
                    val scanMs = (System.nanoTime() - scanStart) / 1_000_000f
                    val outcome = bagChecks.onFrame(
                        now = now,
                        full = activeDetector.isBagFull(reading),
                        readable = reading.templateScore > 0f,
                    )
                    if (features.debug) {
                        Log.d(
                            TAG,
                            "bag check border=%.2f template=%.2f %.1fms -> $outcome".format(
                                reading.borderRatio,
                                reading.templateScore,
                                scanMs,
                            ),
                        )
                    }
                    when (outcome) {
                        BagCheckOutcome.FULL -> {
                            stopForFullBag(now)
                            bagStopped = true
                        }
                        BagCheckOutcome.UNREADABLE -> Log.d(TAG, "bag check tidak terbaca")
                        else -> {}
                    }
                }
            }
        }

        var profileStopped = false
        if (profileVisible && running && !bagStopped) {
            val decision = profileRecovery.update(panel, now)
            when (decision.action) {
                ProfileAction.TAP_SCRIM, ProfileAction.TAP_CLOSE -> {
                    val isClose = decision.action == ProfileAction.TAP_CLOSE
                    val label = if (isClose) "close X" else "scrim"
                    val target = if (isClose) {
                        activeDetector.profileCloseButtonPoint(frame)
                    } else {
                        profileHit?.let { activeDetector.profileClosePoint(frame, it) }
                    }
                    val backend = BackendManager.current()
                    val point = target?.let { screenPoint(it) }
                    if (backend == null || point == null) {
                        profileRecovery.onTapFailed(now)
                        Log.w(
                            TAG,
                            "profile recovery gagal tap $label: backend=${backend != null} " +
                                "target=${target != null} point=${point != null}",
                        )
                    } else if (profileTapToken.get() > 0L) {
                        // Tap sebelumnya masih in-flight; jangan tumpuk tap.
                        profileRecovery.onTapFailed(now)
                        Log.w(TAG, "profile recovery tunda: tap sebelumnya belum selesai")
                    } else {
                        try {
                            val token = backend.tapTracked(point.first, point.second)
                            profileTapQueuedAt.set(now)
                            if (token > 0L) {
                                profileTapToken.set(token)
                            } else {
                                profileRecovery.onTapAcked(now)
                            }
                            Log.w(
                                TAG,
                                "profile recovery tap $label @ ${point.first},${point.second} token=$token",
                            )
                        } catch (t: Throwable) {
                            profileRecovery.onTapFailed(now)
                            Log.e(TAG, "profile recovery tap gagal: ${t.message}", t)
                        }
                    }
                }
                ProfileAction.STOP -> {
                    // Jangan sampai release cast menambah tap ke area game saat
                    // panel profil masih menutupi layar.
                    stopAuto(
                        BackendManager.current(),
                        now,
                        decision.reason ?: "profil tidak tertutup",
                        tapIfNeeded = false,
                    )
                    profileStopped = true
                    running = false
                }
                null -> {}
            }
        } else if (!profileVisible || !running || bagStopped) {
            profileRecovery.reset()
        }

        if (state == GameState.WAITING && !profileVisible && !bigBiteScheduler.active && hudBaseline == null) {
            hudBaseline = hudSignature(frame)
        }

        var bigBiteEnabled = running && !bagStopped && !profileVisible &&
            features.boss && features.minigame && features.mode.reel
        var bigBiteStopped = false
        if (bigBitePostHookUntil != 0L && now >= bigBitePostHookUntil) {
            bigBitePostHookUntil = 0L
            if (!bigBiteScheduler.active) bigBiteScheduler.reset()
            Log.d(TAG, "big_bite_scan selesai: tidak ada ikon setelah Angkat")
        }
        // Bar valid berarti ini minigame biasa. Tutup window scan sebelum
        // scheduler melihat kandidat agar deteksi lama tidak ikut diproses.
        if (bigBitePostHookUntil > now && barValid && !bigBiteScheduler.active) {
            bigBitePostHookUntil = 0L
            bigBiteScheduler.reset()
            Log.d(TAG, "big_bite_scan selesai: bar minigame biasa terdeteksi")
        }
        if (!bigBiteEnabled) {
            if (bigBiteScheduler.active) bigBiteScheduler.reset()
            bigBitePostHookUntil = 0L
            bigBiteFramePresent = false
            setBigBiteTapping(false)
        } else if (BigBiteTuning.BIG_BITE_ACTION == BigBiteResponse.STOP_AND_ALERT) {
            if (!bigBiteStopGate.handled && bigBite != null && bigBitePostHookUntil > now) {
                alertBigBiteOnce(features)
                stopForBigBite(now, nowRealtime)
                bigBiteStopped = true
            }
        } else {
            val postHookScan = bigBitePostHookUntil > now
            val action = bigBiteScheduler.onFrame(
                now,
                bigBite,
                barValid,
                postHookScan,
            )
            when (action) {
                BigBiteAction.PREPARE -> {
                    // Ikon terlihat: getar sekali per kemunculan, lalu hentikan
                    // aksi lain dan lepas sentuhan sebelum tap di frame berikutnya.
                    lastBigBiteFramePoint = null
                    lastBigBiteScreenPoint = null
                    alertBigBiteOnce(features)
                    releaseHold()
                    releaseCast(BackendManager.current(), now, tapIfNeeded = false)
                    logBigBitePrepare(bigBiteScheduler.tapCandidate)
                    Log.i(
                        TAG,
                        "big_bite_switch autoTap=${features.bigBiteAutoTap} " +
                            "vibrate=${features.bigBiteVibrate} " +
                            "vibrateMs=${BigBiteTuning.snapVibrateMs(features.bigBiteVibrateMs)} " +
                            "mode=${features.mode.name}",
                    )
                    if (features.bigBiteAutoTap) {
                        setBigBiteTapping(true)
                    } else {
                        logBigBiteResult("auto_tap_off", now)
                        stopForBigBite(now, nowRealtime, "auto_tap_off")
                        bigBiteStopped = true
                    }
                }
                BigBiteAction.TAP -> {
                    if (!tapBigBite(bigBiteScheduler.tapCandidate, now, features)) {
                        logBigBiteResult("tap_failed", now)
                        if (!bigBiteScheduler.active) {
                            stopForBigBite(now, nowRealtime, "tap_failed")
                            bigBiteStopped = true
                        }
                    }
                }
                BigBiteAction.SUCCESS -> {
                    if (bigBiteScheduler.attempts > 0) {
                        logBigBiteResult("success", now)
                        Session.bigBiteCaught()
                        bigBitePostHookUntil = 0L
                        stopForBigBite(now, nowRealtime)
                        bigBiteStopped = true
                    } else {
                        Log.w(TAG, "big_bite_result=ignored attempts=0 reason=success")
                    }
                }
                BigBiteAction.FAILED -> {
                    logBigBiteResult("failed", now)
                    // Getar tetap dipastikan sekali walau rantai gagal sebelum PREPARE.
                    alertBigBiteOnce(features)
                    bigBitePostHookUntil = 0L
                    stopForBigBite(now, nowRealtime)
                    bigBiteStopped = true
                }
                BigBiteAction.NONE -> {}
            }
        }
        if (bigBiteStopped) {
            running = false
            bigBiteEnabled = false
        }
        val bigBiteScanWanted = bigBiteEnabled &&
            (bigBitePostHookUntil > now || bigBiteScheduler.active)
        if (BuildConfig.DEBUG && (bigBiteScanWanted || bigBiteScheduler.active ||
                bigBite != null || bigBitePostHookUntil > now)
        ) {
            logBigBiteFrame(state, bigBite, bigBiteScanWanted, features)
        }
        if (BuildConfig.DEBUG && bigBiteExcluded.isNotEmpty() && now - lastExcludedLogMs > 500) {
            lastExcludedLogMs = now
            val e = bigBiteExcluded.first()
            Log.d(
                TAG,
                "big_bite_excluded zone=${e.zone} center=%.1f%%,%.1f%% size=${e.widthPx}x${e.heightPx}"
                    .format(e.centerXFrac * 100f, e.centerYFrac * 100f),
            )
        }
        engine?.setBigBiteScan(bigBiteScanWanted)
        engine?.setBigBiteDebug(BuildConfig.DEBUG && features.debug)

        val bite = orange && state == GameState.WAITING && panel == PanelKind.NONE
        val bigBiteBusy = bigBiteStopped || bigBiteScheduler.active
        val autoBite = bite && !bigBiteScheduler.active
        // IDLE fallback tanpa bukti tombol segar tidak boleh memicu lempar buta.
        val actionState = if (state == GameState.IDLE && !snapshot.hasProof) null else state
        val autoTapped = running && !bagStopped && !bigBiteBusy && !bagChecks.pending &&
            !profileVisible && !profileStopped &&
            driveAuto(actionState, panel, autoBite, now, tsMs, features)
        if (!(autoTapped && state == GameState.MINIGAME)) {
            if (running && !bagStopped && !bigBiteBusy && !profileVisible && !profileStopped &&
                features.minigame && features.mode.minigame
            ) {
                driveController(state, bar, now, tsMs)
            } else {
                driveController(null, null, now, tsMs)
            }
        }
        if (running && !bagStopped && !bigBiteBusy && !profileVisible && !profileStopped &&
            features.lempar && features.mode.cast
        ) {
            driveCast(state, castFill, now, tsMs, castRatio, castFullRows, hud == HudButton.LEMPAR)
        } else if (castActive || (profileVisible && castHoldDown)) {
            releaseCast(
                BackendManager.current(),
                now,
                tapIfNeeded = !bigBiteBusy && !profileVisible,
            )
            castActive = false
        }
        if (BuildConfig.DEBUG && features.debug && running && !bagStopped) {
            val saver = debugSaver ?: DebugSaver(this).also { debugSaver = it }
            saver.saveIfDue(frame, state, castFill, now)
            Log.d(
                TAG,
                "dbg state=$state raw=$raw bar=$bar cast=$castFill bite=$bite ts=$tsMs",
            )
        }
        if (fpsWindowStart == 0L) fpsWindowStart = now
        fpsFrames++
        if (now - fpsWindowStart >= 1000) {
            fps = fpsFrames * 1000f / (now - fpsWindowStart)
            fpsFrames = 0
            fpsWindowStart = now
        }

        if (now - lastPublish >= PUBLISH_INTERVAL_MS) {
            lastPublish = now
            CaptureBus.preview.value = PreviewData(
                frame = frame.copy(),
                rawState = raw,
                panel = panel,
                state = state,
                bar = bar,
                castFill = castFill,
                castDebug = castDebugText(),
                bite = bite,
                fps = fps,
                timestampMs = now,
                bigBiteActive = bigBiteStopped ||
                    (bigBiteScheduler.active && state == GameState.WAITING),
                bigBite = if (bigBiteStopped || bigBiteScheduler.active) {
                    bigBiteScheduler.tapCandidate ?: bigBite
                } else {
                    null
                },
                bigBiteExcluded = bigBiteExcluded,
            )
            CaptureBus.running.value = true
        }
    }

    override fun onCaptureStarted(width: Int, height: Int) {
        val firstStart = !captureSessionStarted
        captureSessionStarted = true
        captureGeneration++
        frameStamp = null
        fsm.reset()
        controller.reset()
        lastConfirmedState = null
        countedSessionStage = null
        lastNonOrange = null
        if (firstStart) {
            historyRecorded = false
            Session.captureStarted()
            SessionClock.reset()
            if (BotSettings.running) {
                SessionClock.resume(SystemClock.elapsedRealtime())
            }
            Log.i(TAG, "session START elapsedMs=0 fish=0 reason=capture_start")
        } else {
            Log.i(
                TAG,
                "session KEEP elapsedMs=${SessionClock.elapsedMs()} fish=${Session.fish} " +
                    "reason=display_reconfigure size=${width}x$height",
            )
        }
        mainHandler.post {
            CaptureBus.message.value = "capture ${width}x$height"
        }
        // onCaptureStarted datang dari thread capture yang sama dengan onFrame.
        clearTapTracking()
        profileRecovery.reset()
    }

    override fun onCaptureError(message: String) {
        Log.e(TAG, "capture error: $message")
        mainHandler.post {
            CaptureBus.message.value = "capture error: $message"
            if (!BotSettings.running) {
                PillAlerts.fireEvent(applicationContext, PillEvent.CAPTURE_ERROR)
            }
            CaptureBus.running.value = false
            recordCaptureHistory()
            Session.captureStopped()
            stopSelf()
        }
    }

    override fun onCaptureStopped() {
        mainHandler.post {
            if (engine != null) {
                CaptureBus.running.value = false
                CaptureBus.message.value = "capture berhenti"
                stopSelf()
            }
        }
    }

    /** Holds/releases the Tarik button while MINIGAME is detected. */
    private fun driveController(
        state: GameState?,
        bar: BarReading?,
        now: Long,
        tsMs: Long = now,
    ) {
        val backend = BackendManager.current()
        if (state != GameState.MINIGAME || bar == null || backend == null) {
            releaseHold()
            return
        }
        val wanted = controller.update(bar, now)
        if (wanted == holdApplied) return
        val point = screenPoint(holdPoint()) ?: return
        val started = SystemClock.uptimeMillis()
        try {
            if (wanted) backend.down(point.first, point.second) else backend.up()
            holdApplied = wanted
            Log.i(
                TAG,
                "controller ${if (wanted) "DOWN" else "UP"} " +
                    "inject=${SystemClock.uptimeMillis() - started}ms",
            )
        } catch (t: Throwable) {
            holdApplied = false
            controller.reset()
            Log.e(TAG, "controller gagal inject: ${t.message}", t)
        }
    }

    /** Runs one full fishing cycle; returns true if it injected a tap. */
    private fun driveAuto(
        state: GameState?,
        panel: PanelKind,
        bite: Boolean,
        now: Long,
        tsMs: Long,
        features: AutoFeatures,
    ): Boolean {
        val backend = BackendManager.current() ?: return false
        val decision = autoFisher.update(state, bite, now, features, panel)
        if (state != lastAutoState) {
            lastAutoState = state
            if (!autoFisher.stopped) {
                CaptureBus.auto.value = "auto: ${state?.name ?: "cari layar"}"
            }
        }
        when (decision.action) {
            AutoAction.TAP_BUTTON -> {
                val point = screenPoint(holdPoint()) ?: return false
                val castPress = state == GameState.IDLE && BotSettings.castMode == CastMode.HOLD
                if (castPress) {
                    backend.down(point.first, point.second)
                    beginCast(now, tsMs, holding = true)
                    CaptureBus.auto.value = "auto: IDLE tekan (hold)"
                    Log.w(TAG, "cast DOWN (hold)")
                } else {
                    backend.tap(point.first, point.second)
                    if (state == GameState.IDLE) beginCast(now, tsMs, holding = false)
                    CaptureBus.auto.value = "auto: ${state?.name ?: "?"} tap"
                    Log.i(TAG, "auto tap ${state?.name ?: "?"} @ ${point.first},${point.second}")
                    // Tap Strike/Angkat (atau kilat gigitan saat WAITING)
                    // langsung mengunci MINIGAME latched tanpa fase tunggu.
                    if (state == GameState.STRIKE || (state == GameState.WAITING && bite)) {
                        if (state == GameState.STRIKE) {
                            // BIG BITE muncul sesudah Angkat. Arm scan mulai
                            // dari frame berikutnya; bite biasa akan membuka bar
                            // lebih dulu dan menutup window ini.
                            bigBitePostHookUntil = now + BIG_BITE_POST_HOOK_SCAN_MS
                            bigBiteScheduler.reset()
                            Log.d(
                                TAG,
                                "big_bite_scan mulai setelah Angkat " +
                                    "budget=${BIG_BITE_POST_HOOK_SCAN_MS}ms",
                            )
                        }
                        fsm.onHookTap(now, "auto_tap_${state?.name?.lowercase(Locale.US) ?: "?"}")
                            ?.let { Log.i(TAG, it.toLogLine()) }
                    }
                }
                return true
            }

            AutoAction.TAP_POPUP -> {
                // Panel RESULT harus ada di frame terbaru; jangan tap area game
                // kalau popup sudah hilang dan state stabilizer masih RESULT.
                if (panel != PanelKind.RESULT) {
                    autoFisher.onPopupTapFailed(now)
                    return false
                }
                if (popupTapToken.get() > 0L) {
                    // Token lama belum ACK; jangan kirim tap kedua.
                    autoFisher.onPopupTapFailed(now)
                    Log.w(TAG, "auto tap popup tunda: tap sebelumnya belum selesai")
                    return false
                }
                val popup = activeCalibration.popup
                val point = screenPoint(
                    NormPoint((popup.left + popup.right) / 2f, (popup.top + popup.bottom) / 2f),
                )
                if (point == null) {
                    autoFisher.onPopupTapFailed(now)
                    Log.w(TAG, "auto tap popup gagal: ukuran layar tidak tersedia")
                    return false
                }
                val stamp = frameStamp
                val generation = captureGeneration
                val fresh = {
                    generation == captureGeneration &&
                        TapFreshness.isFresh(stamp, frameStamp, SystemClock.uptimeMillis())
                }
                val token = try {
                    backend.tapTrackedWhen(point.first, point.second, fresh = fresh)
                } catch (t: Throwable) {
                    autoFisher.onPopupTapFailed(now)
                    Log.e(TAG, "auto tap popup gagal: ${t.message}", t)
                    return false
                }
                popupTapQueuedAt.set(now)
                if (token > 0L) popupTapToken.set(token) else autoFisher.onPopupTapAcked(now)
                CaptureBus.auto.value = "auto: RESULT tap popup"
                Log.i(TAG, "auto tap popup @ ${point.first},${point.second} token=$token")
                return true
            }

            AutoAction.STOP -> stopAuto(backend, now, decision.reason ?: "berhenti")

            null -> {}
        }
        return false
    }

    private fun pollTapCompletions(now: Long) {
        val backend = BackendManager.current() ?: return
        val popupToken = popupTapToken.get()
        if (popupToken > 0L && backend.isTapComplete(popupToken) &&
            popupTapToken.compareAndSet(popupToken, 0L)
        ) {
            Log.i(TAG, "popup tap ACK ${now - popupTapQueuedAt.get()}ms")
            autoFisher.onPopupTapAcked(now)
        }
        val profileToken = profileTapToken.get()
        if (profileToken > 0L && backend.isTapComplete(profileToken) &&
            profileTapToken.compareAndSet(profileToken, 0L)
        ) {
            Log.i(TAG, "profile tap ACK ${now - profileTapQueuedAt.get()}ms")
            profileRecovery.onTapAcked(now)
        }
    }

    private fun clearTapTracking() {
        popupTapToken.set(0L)
        popupTapQueuedAt.set(0L)
        profileTapToken.set(0L)
        profileTapQueuedAt.set(0L)
    }

    private fun stopAuto(backend: InputBackend?, now: Long, reason: String, tapIfNeeded: Boolean = true) {
        releaseHold()
        releaseCast(backend, now, tapIfNeeded = tapIfNeeded)
        clearTapTracking()
        profileRecovery.reset()
        BotSettings.running = false
        BotSettings.error = reason
        CaptureBus.auto.value = "auto berhenti: $reason"
        updateNotification("Auto berhenti: $reason")
        mainHandler.post {
            Toast.makeText(this, "FishBot auto berhenti: $reason", Toast.LENGTH_LONG).show()
        }
        Log.w(TAG, "auto berhenti: $reason")
    }

    /**
     * Bag full: release held touches/cast and switch the bot OFF only. Capture
     * and the overlay stay alive so the user still sees the "Tas penuh" alert
     * (SPEC: master bot OFF, bukan ERROR).
     */
    private fun stopForFullBag(now: Long) {
        val backend = BackendManager.current()
        if (holdApplied) {
            runCatching { backend?.up() }
            holdApplied = false
        }
        releaseCast(backend, now)
        releaseHold()
        BotSettings.running = false
        BotSettings.error = null
        SessionClock.stop(SystemClock.elapsedRealtime())
        Session.onBagFull()
        PillAlerts.fireEvent(applicationContext, PillEvent.BAG_FULL)
        lastBagRecheckMs = SystemClock.elapsedRealtime()
        // Overlay compares against elapsedRealtime(); keep the same clock.
        BotSettings.bagAlertUntil = SystemClock.elapsedRealtime() + 10_000
        autoFisher.reset()
        profileRecovery.reset()
        clearTapTracking()
        bagChecks.reset()
        CaptureBus.auto.value = "auto: tas penuh, berhenti"
        updateNotification("Tas penuh, bot berhenti")
        notifyBagFull()
        Log.w(TAG, "tas penuh (cek ulang tiap 3 dtk), bot OFF")
        mainHandler.post {
            Toast.makeText(this, "Tas penuh, bot berhenti", Toast.LENGTH_LONG).show()
        }
    }

    private fun notifyBagFull() {
        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_fishbot)
            .setContentTitle("FishBot berhenti")
            .setContentText("Tas penuh, bot berhenti")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setVibrate(longArrayOf(0, 250, 120, 250))
            .build()
        getSystemService(NotificationManager::class.java).notify(ALERT_NOTIFICATION_ID, notification)
    }

    /** Casting: hybrid predicted + observed release of the power bar. */
    private fun driveCast(
        state: GameState?,
        fill: Float?,
        now: Long,
        tsMs: Long,
        ratio: Float?,
        fullRows: Float,
        leparHud: Boolean,
    ) {
        val backend = BackendManager.current() ?: return
        if (ratio != null) lastRatioSeenMs = tsMs

        if (awaitingGone) {
            val gone = ratio == null || ratio < 0.02f
            if (tsMs >= castTWriteMs && gone) {
                finishCast(tsMs)
            } else if (tsMs - castReleasedTsMs > 1_200L) {
                awaitingGone = false
                castActive = false
                Log.w(TAG, "bar tidak hilang setelah lepas, pembelajaran dilewati")
            }
            return
        }

        if (state == GameState.CASTING) {
            if (!castActive) {
                // Jangan mulai lempar ulang saat tombol sudah bukan "Lepas!"
                // (biru sejenak setelah lepas / KAIL) atau baru selesai cast.
                if (!leparHud || now - castFinishedAt < CAST_RESTART_COOLDOWN_MS) return
                beginCast(now, tsMs)
                if (castHoldDown) {
                    screenPoint(holdPoint())?.let {
                        backend.down(it.first, it.second)
                        Log.w(TAG, "cast DOWN (hold, late)")
                    }
                }
            }
            if (fullRows > 0f && castFullRowsUsed <= 0f) castFullRowsUsed = fullRows
            if (!BotSettings.castPredictive) {
                if (ratio != null) {
                    if (ratio >= CastTuning.FULL_RATIO) castPlanner.markFull(tsMs)
                    ratioAtRelease = ratio
                }
                castPeakRows = maxOf(castPeakRows, (ratio ?: 0f) * fullRows)
                val holdMs = BotSettings.castDelay.value.coerceIn(
                    CastTuning.HOLD_MIN_MS.toLong(),
                    CastTuning.HOLD_MAX_MS.toLong(),
                )
                if (tsMs - castStartTsMs >= holdMs) {
                    releaseByPlanner(
                        CastPlanner.Decision(true, CastPlanner.Mode.MANUAL, ratio),
                        backend,
                        now,
                        tsMs,
                    )
                }
                return
            }
            val decision = castPlanner.update(ratio, tsMs)
            castPeakRows = maxOf(castPeakRows, (decision.ratio ?: 0f) * fullRows)
            if (decision.release) {
                releaseByPlanner(decision, backend, now, tsMs)
            } else if (castPlanner.startMs >= 0L && ratio == null &&
                tsMs - lastRatioSeenMs > CANCEL_NO_BAR_MS
            ) {
                cancelCast(backend, now, "bar hilang sebelum lepas")
            }
            return
        }

        if (!castActive) return
        val finished = state == GameState.WAITING || state == GameState.STRIKE ||
            state == GameState.MINIGAME || state == GameState.RESULT ||
            (state == GameState.IDLE && now - castStartedAt > CAST_NO_BAR_TIMEOUT_MS)
        if (!finished) return
        if (castReleasedAt == 0L) {
            releaseByPlanner(
                CastPlanner.Decision(true, CastPlanner.Mode.FALLBACK, ratio),
                backend,
                now,
                tsMs,
            )
        } else if (castHoldDown) {
            runCatching { backend.up() }
        }
        castActive = false
        castHoldDown = false
        if (!awaitingGone) castReleasedAt = 0L
    }

    private fun beginCast(now: Long, tsMs: Long, holding: Boolean = true) {
        if (!castActive) Session.cast()
        castActive = true
        castHoldDown = BotSettings.castMode == CastMode.HOLD
        castStartedAt = now
        castStartTsMs = if (tsMs > 0L) tsMs else now
        castReleasedAt = 0L
        awaitingGone = false
        ratioAtRelease = null
        castMode = null
        castPeakRows = 0f
        castFullRowsUsed = castLearning.trackRows
        if (!BotSettings.castPredictive) {
            castPlanner.start(
                holdStartMs = castStartTsMs,
                durationMs = BotSettings.castDelay.value.coerceIn(
                    CastTuning.HOLD_MIN_MS.toLong(),
                    CastTuning.HOLD_MAX_MS.toLong(),
                ),
                latencyMs = 0L,
                offsetMs = 0L,
                trimMs = 0L,
            )
            return
        }
        val trim = 0L
        val baseLatency = if (castLearning.peaks.isEmpty()) {
            CastTuning.INITIAL_L_MS
        } else {
            castLearning.latencyMs
        }
        castPlanner.start(
            holdStartMs = castStartTsMs,
            durationMs = castLearning.durationMs,
            latencyMs = baseLatency,
            offsetMs = CastTuning.TARGET_OFFSET_MS,
            trimMs = trim,
        )
    }

    private fun releaseByPlanner(
        decision: CastPlanner.Decision,
        backend: InputBackend,
        now: Long,
        tsMs: Long,
    ) {
        if (castReleasedAt != 0L) return
        castMode = decision.mode
        ratioAtRelease = decision.ratio ?: castPlanner.lastRatio
        val written = runCatching {
            if (castHoldDown) {
                backend.up()
            } else {
                screenPoint(holdPoint())
                    ?.let { backend.tap(it.first, it.second) } ?: 0L
            }
        }.getOrDefault(0L)
        castTWriteMs = if (written > 0L) {
            written / 1_000_000L
        } else {
            SystemClock.elapsedRealtimeNanos() / 1_000_000L
        }
        castReleasedTsMs = tsMs
        castReleasedAt = now
        awaitingGone = true
        if (castHoldDown) castHoldDown = false
        castPlanner.markReleased()
        Log.w(
            TAG,
            "cast release mode=${decision.mode} ratio=${ratioAtRelease?.let { "%.2f".format(it) }} " +
                "send=${castPlanner.sendAtMs} gone=wait",
        )
    }

    private fun cancelCast(backend: InputBackend, now: Long, note: String) {
        runCatching {
            if (castHoldDown) {
                backend.up()
            } else {
                screenPoint(holdPoint())?.let { backend.tap(it.first, it.second) }
            }
        }
        awaitingGone = false
        castActive = false
        castHoldDown = false
        castReleasedAt = now
        castFinishedAt = SystemClock.uptimeMillis()
        Log.w(TAG, "cast batal ($note), pembelajaran dilewati")
    }

    private fun finishCast(goneTsMs: Long) {
        awaitingGone = false
        castActive = false
        castReleasedAt = 0L
        castFinishedAt = SystemClock.uptimeMillis()
        val tStart = castPlanner.startMs
        val reachedFull = castPlanner.fullAtMs >= 0L
        val lastRatio = (ratioAtRelease ?: castPlanner.lastRatio ?: 0f).coerceAtLeast(0.01f)
        if (tStart < 0L) return
        val lReal = goneTsMs - castTWriteMs
        val dObs = if (reachedFull) {
            castPlanner.fullAtMs - tStart
        } else {
            ((goneTsMs - tStart) / lastRatio).toLong()
        }
        var learn = castLearning
        if (lReal in 0L..2_000L) learn = learn.withLatency(lReal)
        learn = learn.withDuration(dObs, halfWeight = !reachedFull)
        learn = learn.withPeak(castPeakRows)
        castLearning = learn
        castScope.launch { runCatching { castLearningStore.save(learn) } }
        engine?.setCastFullRows(learn.trackRows)
        castId++
        if (BuildConfig.DEBUG) logCast(learn, goneTsMs, lReal, reachedFull, dObs)
    }

    private fun logCast(
        learn: CastLearning,
        goneTsMs: Long,
        lReal: Long,
        reachedFull: Boolean,
        dObs: Long,
    ) {
        val wall = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val holdFull = if (reachedFull) {
            (castReleasedTsMs - castPlanner.fullAtMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val row = listOf(
            castId.toString(),
            wall,
            castPlanner.startMs.toString(),
            castPlanner.durationMs.toString(),
            castPlanner.latencyMs.toString(),
            castPlanner.offsetMs.toString(),
            BotSettings.castDelay.value.toString(),
            castPlanner.sendAtMs.toString(),
            goneTsMs.toString(),
            lReal.toString(),
            "%.3f".format(ratioAtRelease ?: 0f),
            if (reachedFull) "1" else "0",
            holdFull.toString(),
            dObs.toString(),
            castMode?.name?.lowercase(Locale.US)?.replace('_', '-') ?: "fallback",
            "%.1f".format(fpsMedian()),
            "%.1f".format(learn.trackRows),
            if (castPlanner.released) "" else "state berubah",
        ).joinToString(",")
        castSink?.log(row)
    }

    private fun fpsMedian(): Float {
        val gaps = castFrameGaps.toList().sorted()
        if (gaps.isEmpty()) return 0f
        val median = gaps[gaps.size / 2]
        return if (median <= 0L) 0f else 1_000f / median
    }

    private fun castDebugText(): String? {
        if (!castActive && !awaitingGone) return null
        val ratio = castPlanner.lastRatio ?: ratioAtRelease
        val send = castPlanner.sendAtMs
        return "cast ${ratio?.let { "%.2f".format(it) } ?: "-"} " +
            "send=${if (send > 0) "${send - castStartTsMs}ms" else "-"} " +
            "D=${castPlanner.durationMs} L=${castPlanner.latencyMs}"
    }

    /** Immediate release for stop/bag/timeout paths; skips learning. */
    private fun releaseCast(backend: InputBackend?, now: Long, tapIfNeeded: Boolean = true) {
        if (!castActive && !awaitingGone) return
        if (castHoldDown) {
            runCatching { backend?.up() }
        } else if (tapIfNeeded && castReleasedAt == 0L) {
            runCatching {
                screenPoint(holdPoint())?.let { backend?.tap(it.first, it.second) }
            }
        }
        Log.w(
            TAG,
            "cast UP fill=${(ratioAtRelease ?: castPlanner.lastRatio)?.let { "%.2f".format(it) } ?: "-"} " +
                "hold=${now - castStartedAt}ms reason=stop",
        )
        awaitingGone = false
        castActive = false
        castHoldDown = false
        castReleasedAt = 0L
        castFinishedAt = now
    }

    private fun releaseHold() {
        if (holdApplied) {
            runCatching { BackendManager.current()?.up() }
            holdApplied = false
            Log.i(TAG, "controller UP (keluar minigame)")
        }
        controller.reset()
    }

    private fun holdPoint(): NormPoint =
        CaptureBus.buttonPoint.value ?: calibratedHoldPoint ?: Calibration.Default.holdPoint

    private fun screenPoint(point: NormPoint): Pair<Float, Float>? {
        val size = screenSize() ?: return null
        val px = point.x * (size.x - 1)
        val py = point.y * (size.y - 1)
        Log.d(TAG, "tap point norm=${point.x},${point.y} -> px=$px,$py screen=${size.x}x${size.y}")
        return px to py
    }

    private fun screenSize(): Point? {
        val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
        val size = Point()
        @Suppress("DEPRECATION")
        display.getRealSize(size)
        return size
    }

    private fun setBigBiteTapping(active: Boolean) {
        val changed = CaptureBus.bigBiteTapping.value != active
        if (changed) {
            // Reset sinyal hanya saat status berubah; collector overlay yang
            // menaikkannya lagi setelah pil benar-benar pass-through.
            CaptureBus.bigBitePassThroughReady.value = false
            CaptureBus.bigBiteTapping.value = active
        }
        Log.i(TAG, "big_bite_tapping active=$active changed=$changed")
    }

    private fun logBigBiteFrame(
        state: GameState?,
        candidate: BigBiteCandidate?,
        scanWanted: Boolean,
        features: AutoFeatures,
    ) {
        val detail = candidate?.let {
            "cand=%.1f,%.1f size=%dx%d area=%d hue=%d frame=%dx%d roi=%.3f,%.3f".format(
                Locale.US,
                it.centerX,
                it.centerY,
                it.widthPx,
                it.heightPx,
                it.areaPx,
                it.medianHue,
                it.frameWidth,
                it.frameHeight,
                it.centerXFrac,
                it.centerYFrac,
            )
        } ?: "cand=-"
        Log.d(
            TAG,
            "big_bite_frame state=$state scan=$scanWanted active=${bigBiteScheduler.active} " +
                "attempts=${bigBiteScheduler.attempts} autoTap=${features.bigBiteAutoTap} $detail",
        )
    }

    private fun logBigBitePrepare(candidate: BigBiteCandidate?) {
        candidate ?: return
        Log.i(
            TAG,
            "big_bite_detect frame_center=%.1f,%.1f frame=${candidate.frameWidth}x${candidate.frameHeight} " +
                "size=${candidate.widthPx}x${candidate.heightPx} confirm=${BigBiteTuning.CONFIRM_FRAMES}f".format(
                    candidate.centerX,
                    candidate.centerY,
                ),
        )
    }

    /**
     * Ketuk pusat ikon big bite. Koordinat frame (hasil downscale MediaProjection)
     * dipetakan ke koordinat layar asli lewat [FrameMap]; posisi tidak di-hardcode.
     */
    private fun tapBigBite(
        candidate: BigBiteCandidate?,
        now: Long,
        features: AutoFeatures,
    ): Boolean {
        val backend = BackendManager.current()
        val size = screenSize()
        if (candidate == null || backend == null || size == null) {
            bigBiteScheduler.onTapFailed(now)
            Log.w(
                TAG,
                "big_bite_tap attempt=${bigBiteScheduler.attempts} gagal: " +
                    "kandidat=${candidate != null} backend=${backend != null} layar=${size != null}",
            )
            return false
        }
        // Frame sudah upright (CaptureEngine recreate virtual display saat rotasi)
        // dan mencakup layar penuh, jadi origin ROI = 0.
        val map = FrameMap(
            frameWidth = candidate.frameWidth,
            frameHeight = candidate.frameHeight,
            screenWidth = size.x,
            screenHeight = size.y,
        )
        if (!map.usable) {
            bigBiteScheduler.onTapFailed(now)
            Log.w(
                TAG,
                "big_bite_tap attempt=${bigBiteScheduler.attempts} gagal: frame " +
                    "${candidate.frameWidth}x${candidate.frameHeight} tidak cocok layar ${size.x}x${size.y}",
            )
            return false
        }
        val radius = candidate.widthPx * 0.5f * BigBiteTuning.TAP_JITTER_FRACTION
        val jitterX = (Random.nextFloat() * 2f - 1f) * radius
        val jitterY = (Random.nextFloat() * 2f - 1f) * radius
        val x = map.toScreenX(candidate.centerX + jitterX)
        val y = map.toScreenY(candidate.centerY + jitterY)
        val hold = Random.nextLong(BigBiteTuning.TAP_HOLD_MIN_MS, BigBiteTuning.TAP_HOLD_MAX_MS + 1)

        // Overlay harus sudah tidak menutupi area tap sebelum event DOWN dikirim.
        if (!waitForBigBitePassThrough()) {
            bigBiteScheduler.onTapFailed(now)
            Log.w(
                TAG,
                "big_bite_tap attempt=${bigBiteScheduler.attempts} tunda: " +
                    "overlay belum pass-through dalam ${PASS_THROUGH_WAIT_MS}ms",
            )
            return false
        }

        val generation = captureGeneration
        val tapStamp = frameStamp
        val taskStartedAt = SystemClock.uptimeMillis()
        val fresh = {
            generation == captureGeneration &&
                bigBiteFramePresent &&
                TapFreshness.isBigBiteFresh(
                    tapped = tapStamp,
                    latest = frameStamp,
                    latestHasBigBite = bigBiteFramePresent,
                    nowMs = SystemClock.uptimeMillis(),
                )
        }
        val freshCalled = AtomicBoolean(false)
        val freshAllowed = AtomicBoolean(false)
        val guardedFresh = {
            val ok = fresh()
            freshCalled.set(true)
            freshAllowed.set(ok)
            ok
        }
        val queuedAt = SystemClock.elapsedRealtime()
        val token = try {
            backend.tapTrackedWhen(x, y, hold, guardedFresh)
        } catch (t: Throwable) {
            bigBiteScheduler.onTapFailed(now)
            Log.e(
                TAG,
                "big_bite_tap attempt=${bigBiteScheduler.attempts} gagal inject: ${t.message}",
                t,
            )
            return false
        }
        if (token <= 0L && freshCalled.get() && !freshAllowed.get()) {
            bigBiteScheduler.onTapFailed(now)
            Log.w(
                TAG,
                "big_bite_tap attempt=${bigBiteScheduler.attempts} dilewati: frame basi " +
                    "seq=${tapStamp?.seq} nowSeq=${frameStamp?.seq}",
            )
            return false
        }
        if (token > 0L) {
            val deadline = queuedAt + TAP_ACK_TIMEOUT_MS
            while (!backend.isTapComplete(token) && SystemClock.elapsedRealtime() < deadline) {
                try {
                    Thread.sleep(2L)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }
            val complete = backend.isTapComplete(token)
            if (!complete) {
                bigBiteScheduler.onTapFailed(now)
                Log.w(
                    TAG,
                    "big_bite_tap attempt=${bigBiteScheduler.attempts} timeout ACK token=$token " +
                        "menunggu=${SystemClock.elapsedRealtime() - queuedAt}ms",
                )
                return false
            }
            val ok = backend.isTapOk(token)
            val ackMs = SystemClock.elapsedRealtime() - queuedAt
            Log.i(
                TAG,
                "big_bite_tap ACK attempt=${bigBiteScheduler.attempts} token=$token ok=$ok " +
                    "latency=${ackMs}ms backend=${backend.name}",
            )
            if (!ok) {
                bigBiteScheduler.onTapFailed(now)
                Log.w(
                    TAG,
                    "big_bite_tap attempt=${bigBiteScheduler.attempts} gagal: backend menolak/basi " +
                        "token=$token",
                )
                return false
            }
        } else {
            Log.i(
                TAG,
                "big_bite_tap attempt=${bigBiteScheduler.attempts} backend=${backend.name} " +
                    "tanpa token ACK (dianggap terkirim)",
            )
        }
        lastBigBiteFramePoint = candidate.centerX to candidate.centerY
        lastBigBiteScreenPoint = x to y
        Log.i(
            TAG,
            "big_bite_tap attempt=${bigBiteScheduler.attempts} " +
                "frame=%.1f,%.1f screen=%.1f,%.1f scale=%.3f,%.3f hold=${hold}ms " +
                "screenSize=${size.x}x${size.y} task=${SystemClock.uptimeMillis() - taskStartedAt}ms".format(
                    Locale.US,
                    candidate.centerX,
                    candidate.centerY,
                    x,
                    y,
                    map.scaleX,
                    map.scaleY,
                ),
        )
        if (BuildConfig.DEBUG && features.debug) {
            Log.d(
                TAG,
                "big_bite_tap detail center=%.1f%%,%.1f%% size=%.1f%% hue=${candidate.medianHue} " +
                    "rgb=${candidate.avgR}/${candidate.avgG}/${candidate.avgB}".format(
                        Locale.US,
                        candidate.centerXFrac * 100f,
                        candidate.centerYFrac * 100f,
                        candidate.widthFraction * 100f,
                    ),
            )
        }
        return true
    }

    private fun waitForBigBitePassThrough(): Boolean {
        if (!CaptureBus.overlayRunning.value) return true
        val deadline = SystemClock.uptimeMillis() + PASS_THROUGH_WAIT_MS
        while (!CaptureBus.bigBitePassThroughReady.value) {
            if (SystemClock.uptimeMillis() >= deadline) return false
            try {
                Thread.sleep(2L)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return false
            }
        }
        return true
    }

    /**
     * Big fish cannot be finished by the bot. Alert first, then use the same
     * stop path as the manual toggle: release held input, stop the timer, keep
     * capture/overlay alive. History reads [BotSettings.bigBiteStop].
     */
    private fun stopForBigBite(now: Long, nowRealtime: Long, reasonOverride: String? = null) {
        if (!bigBiteStopGate.claim()) return
        val event = bigBiteScheduler.lastEvent
        val reason = reasonOverride ?: event?.reason ?: "success"
        setBigBiteTapping(false)
        notifyBigBite()
        val backend = BackendManager.current()
        if (holdApplied) {
            runCatching { backend?.up() }
            holdApplied = false
        }
        releaseCast(backend, now, tapIfNeeded = false)
        releaseHold()
        BotSettings.error = null
        BotSettings.bigBiteStop = true
        BotSettings.running = false
        SessionClock.stop(nowRealtime)
        autoFisher.reset()
        bagChecks.reset()
        bigBiteScheduler.reset()
        CaptureBus.auto.value = "auto: ikan besar, bot OFF"
        updateNotification("Ikan besar, bot OFF")
        Log.w(
            TAG,
            "big bite: bot OFF result=$reason " +
                "attempts=${event?.attempts ?: 0}",
        )
    }

    private fun notifyBigBite() {
        val notification = NotificationCompat.Builder(this, BIG_BITE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_fishbot)
            .setContentTitle("Ikan besar menyangkut!")
            .setContentText("Bot dimatikan, tarik manual.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setTimeoutAfter(15_000L)
            .build()
        getSystemService(NotificationManager::class.java)
            .notify(BIG_BITE_NOTIFICATION_ID, notification)
    }

    /** Sekali per kemunculan big bite, tidak tergantung saklar auto tap. */
    private fun alertBigBiteOnce(features: AutoFeatures) {
        if (bigBiteAlerted) return
        bigBiteAlerted = true
        val config = PillAlertRuntime.config ?: PillConfig()
        val alert = config.event(PillEvent.BIG_BITE)
        val spec = PillAlertSpecs.of(PillEvent.BIG_BITE)
        val vibrate = alert.vibrate && features.bigBiteVibrate
        Log.i(
            TAG,
            "big_bite_alert vibrate=$vibrate alertVibrate=${alert.vibrate} " +
                "featureVibrate=${features.bigBiteVibrate} " +
                "durationMs=${BigBiteTuning.snapVibrateMs(features.bigBiteVibrateMs)} " +
                "sound=${alert.sound}",
        )
        if (vibrate) {
            // Lama getar Big bite memakai pengaturan Fitur, bukan pola pendek event.
            PillAlerts.vibrateDuration(
                this,
                BigBiteTuning.snapVibrateMs(features.bigBiteVibrateMs).toLong(),
                "big_bite",
            )
        }
        if (alert.sound) PillAlerts.tone(spec.toneHz)
    }

    private fun logBigBiteResult(kind: String, now: Long) {
        val event = bigBiteScheduler.lastEvent
        val framePoint = lastBigBiteFramePoint
        val screenPoint = lastBigBiteScreenPoint
        Log.i(
            TAG,
            "big_bite_result=$kind reason=${event?.reason ?: "-"} " +
                "attempts=${event?.attempts ?: bigBiteScheduler.attempts} " +
                "age=${event?.ageMs ?: (now - bigBiteScheduler.firstSeenAt)}ms " +
                "frame=${framePoint?.let { "%.1f,%.1f".format(it.first, it.second) } ?: "-"} " +
                "screen=${screenPoint?.let { "%.1f,%.1f".format(it.first, it.second) } ?: "-"}",
        )
        if (BuildConfig.DEBUG) {
            val hud = hudBaseline?.let { "hud=%.1f".format(it) } ?: "hud=-"
            val hudNow = hudSignature(CaptureBus.preview.value?.frame)?.let { "%.1f".format(it) }
            Log.d(
                TAG,
                "big_bite_$kind $hud->${hudNow ?: "-"} fps=%.1f".format(fpsMedian()),
            )
        }
    }

    private fun hudSignature(frame: Frame?): Float? {
        frame ?: return null
        var sum = 0L
        var n = 0
        BigBiteTuning.EXCLUSION_ZONES.forEachIndexed { index, zone ->
            if (index != 4 && index != 5) return@forEachIndexed
            var y = (zone.top * frame.height).toInt()
            val yEnd = (zone.bottom * frame.height).toInt()
            while (y < yEnd) {
                var x = (zone.left * frame.width).toInt()
                val xEnd = (zone.right * frame.width).toInt()
                while (x < xEnd) {
                    val argb = frame.argb[y * frame.width + x]
                    sum += ((argb ushr 16 and 0xFF) + (argb ushr 8 and 0xFF) + (argb and 0xFF))
                    n++
                    x += 16
                }
                y += 16
            }
        }
        return if (n == 0) null else sum.toFloat() / (n * 3)
    }

    private fun startForegroundNow() {
        val notification = buildNotification()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            } else {
                0
            },
        )
    }

    private fun updateNotification(text: String) {
        notificationText = text
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Capture layar FishBot",
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        manager.createNotificationChannel(
            NotificationChannel(
                ALERT_CHANNEL_ID,
                "Peringatan FishBot",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250, 120, 250)
            },
        )
        // Kanal big bite tanpa getar channel: getar diatur saklar "Getar big bite".
        manager.createNotificationChannel(
            NotificationChannel(
                BIG_BITE_CHANNEL_ID,
                "Big bite FishBot",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                enableVibration(false)
            },
        )
    }

    private fun buildNotification(): Notification {
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, CaptureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_fishbot)
            .setContentTitle("FishBot capture")
            .setContentText(notificationText)
            .setOngoing(true)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    companion object {
        private const val TAG = "FishBot"
        private const val CHANNEL_ID = "fishbot_capture"
        private const val ALERT_CHANNEL_ID = "fishbot_alert"
        private const val BIG_BITE_CHANNEL_ID = "fishbot_big_bite"
        private const val NOTIFICATION_ID = 2
        private const val ALERT_NOTIFICATION_ID = 4
        private const val BIG_BITE_NOTIFICATION_ID = 5
        private const val PASS_THROUGH_WAIT_MS = 120L
        private const val TAP_ACK_TIMEOUT_MS = 300L
        private const val PUBLISH_INTERVAL_MS = 150L
        private const val BAG_RECHECK_MS = 3_000L
        private const val CAST_NO_BAR_TIMEOUT_MS = 2_500L
        private const val CANCEL_NO_BAR_MS = 250L
        private const val CAST_RESTART_COOLDOWN_MS = 2_000L
        private const val BIG_BITE_POST_HOOK_SCAN_MS = BigBiteTuning.TOTAL_BUDGET_MS

        private const val ACTION_STOP = "com.fishbot.capture.STOP"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_RESULT_DATA = "result_data"

        fun start(context: Context, resultCode: Int, resultData: Intent) {
            val intent = Intent(context, CaptureService::class.java)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_RESULT_DATA, resultData)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CaptureService::class.java))
        }
    }
}
