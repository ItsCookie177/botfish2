package com.fishbot.glass

import com.fishbot.design.FishTokens
import kotlin.math.roundToInt

/** Kondisi baterai yang dipakai kebijakan liquid glass. */
data class BatteryState(
    /** Persentase 0..100, atau null kalau sistem tidak memberi data. */
    val percent: Int? = null,
    val charging: Boolean = false,
)

/**
 * Kebijakan murni (tanpa API Android) buat auto-off liquid glass.
 * Preferensi pengguna tidak diubah: glass hanya dimatikan efektif selama
 * persentase baterai di bawah ambang, lalu menyala lagi otomatis.
 */
object GlassBatteryPolicy {
    const val CUTOFF_PERCENT = FishTokens.GLASS_BATTERY_CUTOFF

    /** Persentase dari level/scale baterai Android; null kalau data tidak valid. */
    fun percentOf(level: Int, scale: Int): Int? {
        if (level < 0 || scale <= 0) return null
        return (level * 100f / scale).roundToInt().coerceIn(0, 100)
    }

    fun isForcedOff(state: BatteryState): Boolean {
        val percent = state.percent ?: return false
        return percent < CUTOFF_PERCENT
    }

    fun isEffective(userEnabled: Boolean, state: BatteryState): Boolean =
        userEnabled && !isForcedOff(state)

    fun autoOffReason(state: BatteryState): String? {
        if (!isForcedOff(state)) return null
        return "Nonaktif otomatis: baterai ${state.percent}% (< $CUTOFF_PERCENT%)"
    }
}
