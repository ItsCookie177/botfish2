package com.fishbot.adb

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/** Setelah reboot / update aplikasi, sambungkan ulang ADB dan jalankan helper. */
class AdbBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        val app = context.applicationContext
        val prefs = AdbPrefs(app)
        if (!prefs.autoStart || !AdbKeyStore(app).exists()) return
        runCatching { AdbReconnectService.start(app) }
            .onFailure { Log.w(TAG, "gagal start reconnect ADB: ${it.message}") }
    }

    private companion object {
        const val TAG = "FishBot"
    }
}
