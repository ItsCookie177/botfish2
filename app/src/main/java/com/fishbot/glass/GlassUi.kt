package com.fishbot.glass

/** Status liquid glass yang ditampilkan di UI aplikasi. */
data class GlassUi(
    /** Preferensi pengguna (switch tetap menyimpan nilai ini). */
    val userEnabled: Boolean = true,
    /** Efektif: preferensi pengguna dan baterai cukup. */
    val active: Boolean = true,
    val batteryPercent: Int? = null,
    val charging: Boolean = false,
    val autoOffReason: String? = null,
    /** Perangkat mendukung blur RenderEffect (Android 12+). */
    val supported: Boolean = true,
)
