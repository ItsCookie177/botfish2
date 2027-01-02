package com.fishbot.adb

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat

/** Menerima kode pairing dari RemoteInput notifikasi lalu meneruskannya ke service. */
class PairingCodeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_PAIR_CODE) return
        val code = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(AdbNotifications.EXTRA_CODE)
            ?.toString()
            ?.trim()
            .orEmpty()
        val serviceIntent = Intent(context, AdbPairingService::class.java)
            .setAction(AdbPairingService.ACTION_SUBMIT_CODE)
            .putExtra(AdbNotifications.EXTRA_CODE, code)
        runCatching { ContextCompat.startForegroundService(context, serviceIntent) }
            .onFailure {
                runCatching { context.startService(serviceIntent) }
            }
    }

    companion object {
        const val ACTION_PAIR_CODE = "com.fishbot.action.ADB_PAIR_CODE"
    }
}
