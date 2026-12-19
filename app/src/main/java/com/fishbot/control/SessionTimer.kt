package com.fishbot.control

import android.os.SystemClock

/**
 * Session stopwatch based on elapsedRealtime. `stop` pauses and keeps the
 * accumulated value; `resume` continues from that value. Only `start`/`reset`
 * clears it (called when a capture session truly starts or stops).
 */
class SessionTimer {
    private var startedAt = 0L
    private var accumulatedMs = 0L

    val running: Boolean get() = startedAt != 0L

    /** Reset to zero and start running. New capture session only. */
    @Synchronized
    fun start(now: Long) {
        startedAt = now
        accumulatedMs = 0L
    }

    /** Continue from the paused value; no-op when already running. */
    @Synchronized
    fun resume(now: Long) {
        if (startedAt == 0L) startedAt = now
    }

    /** Pause: keep the elapsed value so the UI still shows it. */
    @Synchronized
    fun stop(now: Long) {
        if (startedAt == 0L) return
        accumulatedMs += (now - startedAt).coerceAtLeast(0L)
        startedAt = 0L
    }

    @Synchronized
    fun elapsedMs(now: Long): Long =
        accumulatedMs + if (startedAt != 0L) (now - startedAt).coerceAtLeast(0L) else 0L

    @Synchronized
    fun reset() {
        startedAt = 0L
        accumulatedMs = 0L
    }
}

/** Shared bot-status clock: written by the service/overlay, read by the UI. */
object SessionClock {
    private val timer = SessionTimer()

    val isRunning: Boolean get() = timer.running

    /** Reset ke 0 lalu jalan; dipakai saat capture session baru dimulai. */
    fun start(now: Long = SystemClock.elapsedRealtime()) = timer.start(now)

    /** Lanjut dari nilai pause; bot OFF/ON tidak mereset timer. */
    fun resume(now: Long = SystemClock.elapsedRealtime()) = timer.resume(now)

    /** Nama lama dipertahankan: jangan reset bila timer hanya pause. */
    fun startIfIdle(now: Long = SystemClock.elapsedRealtime()) = timer.resume(now)

    fun stop(now: Long = SystemClock.elapsedRealtime()) = timer.stop(now)

    fun elapsedMs(now: Long = SystemClock.elapsedRealtime()): Long = timer.elapsedMs(now)

    fun reset() = timer.reset()
}

/** H:MM:SS, e.g. 0:00:00. */
fun formatSessionTime(elapsedMs: Long): String {
    val total = (elapsedMs / 1000L).coerceAtLeast(0L)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return "%d:%02d:%02d".format(h, m, s)
}
