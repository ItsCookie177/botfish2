package com.fishbot.vision

enum class GameState { IDLE, CASTING, WAITING, BIG_BITE, MINIGAME, RESULT }

data class BarReading(
    val boxTop: Int,
    val boxBottom: Int,
    val fishY: Int?,
    val boxConfidence: Float,
    val fishConfidence: Float,
)
