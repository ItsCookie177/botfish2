package com.fishbot.glass

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Memantau baterai lewat sticky broadcast ACTION_BATTERY_CHANGED.
 * Satu instance per pemakai (ViewModel / ToggleOverlayService); start/stop
 * idempoten dan aman dipanggil berulang.
 */
class BatteryMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(readSticky())
    val state: StateFlow<BatteryState> = _state.asStateFlow()

    private var registered = false
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent != null) _state.value = parse(intent)
        }
    }

    fun start() {
        if (registered) return
        val sticky = try {
            ContextCompat.registerReceiver(
                appContext,
                receiver,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        } catch (_: Throwable) {
            null
        }
        registered = true
        if (sticky != null) _state.value = parse(sticky)
    }

    fun stop() {
        if (!registered) return
        registered = false
        runCatching { appContext.unregisterReceiver(receiver) }
    }

    private fun readSticky(): BatteryState = try {
        val sticky = appContext.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        )
        if (sticky != null) parse(sticky) else BatteryState()
    } catch (_: Throwable) {
        BatteryState()
    }

    companion object {
        fun parse(intent: Intent): BatteryState {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL ||
                plugged != 0
            return BatteryState(
                percent = GlassBatteryPolicy.percentOf(level, scale),
                charging = charging,
            )
        }
    }
}
