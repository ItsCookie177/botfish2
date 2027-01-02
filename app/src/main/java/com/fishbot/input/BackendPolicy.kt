package com.fishbot.input

/** Urutan backend yang dicoba dan aturan auto-check tanpa prompt. Murni untuk diuji. */
enum class BackendKind { SHIZUKU, ROOT, ADB }

object BackendPolicy {

    /** Urutan AUTO: Shizuku (binder + izin) -> root yang sudah terbukti granted -> ADB helper. */
    fun autoOrder(
        shizukuReady: Boolean,
        rootGranted: Boolean,
        adbReady: Boolean,
    ): List<BackendKind> = buildList {
        if (shizukuReady) add(BackendKind.SHIZUKU)
        if (rootGranted) add(BackendKind.ROOT)
        if (adbReady) add(BackendKind.ADB)
    }

    /**
     * Saat start/auto-check, preferensi ROOT tidak boleh memicu prompt superuser.
     * Turunkan ke AUTO yang hanya memakai root bila sudah terbukti granted.
     */
    fun quietStartPreference(stored: BackendPreference): BackendPreference =
        if (stored == BackendPreference.ROOT) BackendPreference.AUTO else stored

    fun fallbackMessage(
        shizukuReady: Boolean,
        rootGranted: Boolean,
        adbReady: Boolean,
        lastError: String?,
    ): String {
        if (lastError != null) return lastError
        return when {
            !shizukuReady && !rootGranted && !adbReady ->
                "Tidak ada backend. Aktifkan Shizuku + izin, root, atau pairing ADB."
            else -> "Backend yang terdeteksi gagal tersambung."
        }
    }
}
