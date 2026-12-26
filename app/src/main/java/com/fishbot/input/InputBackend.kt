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

    /**
     * Queue a tap and return a completion token untuk [isTapComplete].
     * Token `0` berarti backend tidak melacak ACK (dianggap selesai).
     */
    fun tapTracked(x: Float, y: Float, holdMs: Long = 40L): Long = 0L

    /**
     * Seperti [tapTracked], tetapi [fresh] dievaluasi di thread injeksi tepat
     * sebelum DOWN dikirim; bila basi, tap dilewati dan token tetap selesai.
     */
    fun tapTrackedWhen(
        x: Float,
        y: Float,
        holdMs: Long = 40L,
        fresh: () -> Boolean,
    ): Long = if (runCatching { fresh() }.getOrDefault(false)) tapTracked(x, y, holdMs) else 0L

    /** True setelah event UP untuk token ini benar-benar dikirim ke sistem. */
    fun isTapComplete(token: Long): Boolean = true

    /**
     * True bila event DOWN dan UP untuk token ini terkirim tanpa error dan
     * tidak dilewati guard freshness. Panggil setelah [isTapComplete].
     */
    fun isTapOk(token: Long): Boolean = true

    /**
     * False kalau jalur injeksi sudah mati (mis. writer root putus).
     * Default true untuk backend yang tidak punya kanal persisten.
     */
    fun isAlive(): Boolean = true

    override fun close()
}
