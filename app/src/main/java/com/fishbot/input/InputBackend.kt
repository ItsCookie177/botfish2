package com.fishbot.input

/**
 * Backend-agnostic touch injection. Coordinates are always in the current
 * display orientation (the same coordinate space as MotionEvent screen x/y).
 */
interface InputBackend : AutoCloseable {
    val name: String

    /** Returns elapsedRealtimeNanos captured just before the write is queued. */
    fun down(x: Float, y: Float): Long

    fun up(): Long

    fun tap(x: Float, y: Float): Long

    /** Tap with an explicit hold duration; backends may ignore it. */
    fun tap(x: Float, y: Float, holdMs: Long): Long = tap(x, y)

    override fun close()
}
