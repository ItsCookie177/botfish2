package com.fishbot.control

/**
 * Mode bot: tahap mana yang boleh dijalankan otomatis.
 * Detektor dan controller tetap sama; mode hanya memilih aksi tahap.
 */
enum class FishingMode(
    val label: String,
    val detail: String,
    val cast: Boolean,
    val reel: Boolean,
    val minigame: Boolean,
) {
    FULL("Full", "Lempar, tarik, dan minigame berjalan otomatis.", true, true, true),
    CAST("Lempar saja", "Hanya melempar umpan.", true, false, false),
    REEL("Tarik saja", "Hanya menarik saat ikan menyambar.", false, true, false),
    MINI("Minigame saja", "Hanya memainkan minigame penarikan.", false, false, true),
    CAST_REEL("Lempar + Tarik", "Tanpa minigame.", true, true, false),
    REEL_MINI("Tarik + Minigame", "Tanpa lempar otomatis.", false, true, true),
    ;

    companion object {
        /** Nama lama/asing dianggap Full supaya nilai tersimpan selalu valid. */
        fun fromKey(key: String?): FishingMode =
            entries.firstOrNull { it.name == key } ?: FULL
    }
}
