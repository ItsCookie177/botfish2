package com.fishbot.vision

enum class GameState { IDLE, CASTING, WAITING, BIG_BITE, MINIGAME, RESULT }

/** Panel modal di tengah layar; hanya RESULT yang boleh memicu tap tutup. */
enum class PanelKind { NONE, RESULT, PROFILE }

data class BarReading(
    val boxTop: Int,
    val boxBottom: Int,
    val fishY: Int?,
    val boxConfidence: Float,
    val fishConfidence: Float,
)
