package com.fishbot.vision

/**
 * STRIKE ditambahkan di akhir supaya ordinal state lama tetap sama untuk JNI.
 * Urutan fase HUD: SIAP -> LEMPAR -> (biru sejenak) -> KAIL/MENUNGGU -> ANGKAT.
 */
enum class GameState { IDLE, CASTING, WAITING, BIG_BITE, MINIGAME, RESULT, STRIKE }

/** Lima tampilan tombol HUD aksi (docs/ref/HUD-color-sequence.jpg). */
enum class HudButton { SIAP, LEMPAR, KAIL, MENUNGGU, ANGKAT }

/** Panel modal di tengah layar; hanya RESULT yang boleh memicu tap tutup. */
enum class PanelKind { NONE, RESULT, PROFILE }

data class BarReading(
    val boxTop: Int,
    val boxBottom: Int,
    val fishY: Int?,
    val boxConfidence: Float,
    val fishConfidence: Float,
)
