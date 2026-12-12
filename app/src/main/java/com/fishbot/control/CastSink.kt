package com.fishbot.control

/** Debug-only stream for one cast row; release builds have no sink. */
interface CastSink {
    fun ensure()
    fun log(row: String)
}
