package com.fishbot.adb

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.fishbot.R
import com.fishbot.ui.MainActivity

/** Channel, notifikasi foreground, dan RemoteInput kode pairing. */
object AdbNotifications {
    const val CHANNEL_ID = "fishbot_adb"
    const val NOTIFICATION_ID = 8
    const val EXTRA_CODE = "fishbot_adb_pairing_code"
    private const val REQUEST_CODE = 810

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Setup ADB FishBot",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Pairing dan status helper ADB lokal"
            },
        )
    }

    fun build(
        context: Context,
        state: AdbSetupManager.State,
    ): android.app.Notification {
        ensureChannel(context)
        val openIntent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val openPending = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val busy = state.phase == AdbSetupManager.Phase.CHECKING ||
            state.phase == AdbSetupManager.Phase.SEARCHING ||
            state.phase == AdbSetupManager.Phase.WAITING_CODE ||
            state.phase == AdbSetupManager.Phase.CONNECTING ||
            state.phase == AdbSetupManager.Phase.WAITING_APPROVAL ||
            state.phase == AdbSetupManager.Phase.SETTING_UP
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_fishbot)
            .setContentIntent(openPending)
            .setOnlyAlertOnce(true)
            .setOngoing(busy)

        when (state.phase) {
            AdbSetupManager.Phase.WAITING_APPROVAL -> {
                builder.setContentTitle("Izinkan debugging USB")
                builder.setContentText(state.message)
            }

            AdbSetupManager.Phase.WAITING_CODE -> {
                val hasError = state.error != null
                builder.setContentTitle(
                    if (hasError) "Kode pairing belum benar" else "Masukkan kode pairing",
                )
                builder.setContentText(
                    state.message.ifBlank { "Kode 6 digit dari layar Wireless debugging" },
                )
                val remoteInput = RemoteInput.Builder(EXTRA_CODE)
                    .setLabel("Kode pairing 6 digit")
                    .build()
                val replyIntent = Intent(context, PairingCodeReceiver::class.java)
                    .setAction(PairingCodeReceiver.ACTION_PAIR_CODE)
                val replyPending = PendingIntent.getBroadcast(
                    context,
                    REQUEST_CODE,
                    replyIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                val action = NotificationCompat.Action.Builder(
                    R.drawable.ic_check,
                    "Pasangkan",
                    replyPending,
                )
                    .addRemoteInput(remoteInput)
                    .setAllowGeneratedReplies(true)
                    .build()
                builder.addAction(action)
            }

            AdbSetupManager.Phase.ERROR -> {
                builder.setContentTitle("ADB FishBot gagal")
                builder.setContentText(state.message)
                builder.setOngoing(false)
                builder.setAutoCancel(true)
            }

            AdbSetupManager.Phase.CONNECTED -> {
                builder.setContentTitle("ADB FishBot siap")
                builder.setContentText(state.message.ifBlank { "Helper ADB aktif" })
                builder.setOngoing(false)
                builder.setAutoCancel(true)
            }

            else -> {
                builder.setContentTitle("Setup ADB FishBot")
                builder.setContentText(
                    state.message.ifBlank { "Menyiapkan helper ADB…" },
                )
            }
        }
        return builder.build()
    }

    fun buildProgress(context: Context, title: String, text: String): android.app.Notification {
        ensureChannel(context)
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_fishbot)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }
}
