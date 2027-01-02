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
 * Foreground service penjaga alur pairing ADB. Notifikasi yang sama dipakai
 * untuk meminta kode 6 digit lewat RemoteInput.
 */
class AdbPairingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundWithState()
        collectJob = scope.launch {
            AdbSetupManager.state.collect { state ->
                when (state.phase) {
                    AdbSetupManager.Phase.IDLE,
                    AdbSetupManager.Phase.CONNECTED -> {
                        stopForegroundCompat()
                        stopSelf()
                    }

                    AdbSetupManager.Phase.ERROR -> {
                        runCatching {
                            NotificationManagerCompat.from(applicationContext)
                                .notify(
                                    AdbNotifications.NOTIFICATION_ID,
                                    AdbNotifications.build(applicationContext, state),
                                )
                        }
                        runCatching {
                            ServiceCompat.stopForeground(
                                this@AdbPairingService,
                                ServiceCompat.STOP_FOREGROUND_DETACH,
                            )
                        }
                        stopSelf()
                    }

                    else -> {
                        val notification = AdbNotifications.build(applicationContext, state)
                        runCatching {
                            NotificationManagerCompat.from(applicationContext)
                                .notify(AdbNotifications.NOTIFICATION_ID, notification)
                        }
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SUBMIT_CODE -> {
                val code = intent.getStringExtra(AdbNotifications.EXTRA_CODE).orEmpty()
                AdbSetupManager.submitCode(code)
            }

            ACTION_CANCEL -> AdbSetupManager.cancelPairing(applicationContext)

            ACTION_STOP -> {
                stopForegroundCompat()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundWithState() {
        val state = AdbSetupManager.state.value
        val notification = AdbNotifications.build(applicationContext, state)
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
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.fishbot.action.ADB_PAIRING_START"
        const val ACTION_SUBMIT_CODE = "com.fishbot.action.ADB_PAIRING_SUBMIT"
        const val ACTION_CANCEL = "com.fishbot.action.ADB_PAIRING_CANCEL"
        const val ACTION_STOP = "com.fishbot.action.ADB_PAIRING_STOP"

        fun start(context: Context) {
            val intent = Intent(context, AdbPairingService::class.java)
                .setAction(ACTION_START)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            val app = context.applicationContext
            runCatching { app.stopService(Intent(app, AdbPairingService::class.java)) }
            runCatching {
                NotificationManagerCompat.from(app)
                    .cancel(AdbNotifications.NOTIFICATION_ID)
            }
        }
    }
}
