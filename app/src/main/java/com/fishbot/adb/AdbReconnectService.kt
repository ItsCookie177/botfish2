package com.fishbot.adb

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Reconnect ADB setelah boot / saat diminta manual:
 * - fase eksperimen (opsional): coba 127.0.0.1:5555 tanpa menunggu Wi-Fi;
 * - fase normal: tunggu Wi-Fi, aktifkan kembali adb_wifi_enabled bila perlu,
 *   lalu discover _adb-tls-connect._tcp / loopback TCP dan jalankan helper.
 */
class AdbReconnectService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var workJob: Job? = null
    private var collectJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundProgress()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (workJob?.isActive == true) return START_NOT_STICKY
        val app = applicationContext
        workJob = scope.launch {
            collectJob = launch {
                AdbSetupManager.state.collect { state ->
                    val notification = AdbNotifications.build(app, state)
                    runCatching {
                        NotificationManagerCompat.from(app)
                            .notify(AdbNotifications.NOTIFICATION_ID, notification)
                    }
                }
            }
            val prefs = AdbPrefs(app)
            AdbSetupManager.reconnect(
                context = app,
                waitForWifi = true,
                experimentalNoWifi = prefs.experimentalNoWifi && prefs.tcpMode,
            )
            val failed = AdbSetupManager.state.value.phase == AdbSetupManager.Phase.ERROR
            if (failed) {
                val notification = AdbNotifications.build(app, AdbSetupManager.state.value)
                runCatching {
                    NotificationManagerCompat.from(app)
                        .notify(AdbNotifications.NOTIFICATION_ID, notification)
                }
            }
            collectJob?.cancel()
            collectJob = null
            if (failed) {
                runCatching {
                    ServiceCompat.stopForeground(
                        this@AdbReconnectService,
                        ServiceCompat.STOP_FOREGROUND_DETACH,
                    )
                }
            } else {
                stopForegroundCompat()
            }
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startForegroundProgress() {
        val notification = AdbNotifications.buildProgress(
            this,
            "Setup ADB FishBot",
            "Menyambungkan ulang helper…",
        )
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(
                this,
                AdbNotifications.NOTIFICATION_ID,
                notification,
                type,
            )
        }
    }

    private fun stopForegroundCompat() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        runCatching {
            NotificationManagerCompat.from(applicationContext)
                .cancel(AdbNotifications.NOTIFICATION_ID)
        }
    }

    override fun onDestroy() {
        collectJob?.cancel()
        workJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.fishbot.action.ADB_RECONNECT_STOP"

        fun start(context: Context) {
            val intent = Intent(context, AdbReconnectService::class.java)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            val app = context.applicationContext
            runCatching { app.stopService(Intent(app, AdbReconnectService::class.java)) }
            runCatching {
                NotificationManagerCompat.from(app)
                    .cancel(AdbNotifications.NOTIFICATION_ID)
            }
        }
    }
}
