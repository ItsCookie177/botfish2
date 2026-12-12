package com.fishbot.control

import android.os.SystemClock

/**
 * Session stopwatch based on elapsedRealtime. The elapsed value survives a
 * stop so the UI can keep showing it until the next start.
 */
class SessionTimer {
    private var startedAt = 0L
    private var stoppedElapsedMs = 0L

    val running: Boolean get() = startedAt != 0L

    @Synchronized
    fun start(now: Long) {
        startedAt = now
        stoppedElapsedMs = 0L
    }

    /** Idempotent: a second stop keeps the value from the first stop. */
    @Synchronized
    fun stop(now: Long) {
        if (startedAt == 0L) return
        stoppedElapsedMs = (now - startedAt).coerceAtLeast(0L)
        startedAt = 0L
    }

    @Synchronized
    fun elapsedMs(now: Long): Long =
        if (startedAt != 0L) (now - startedAt).coerceAtLeast(0L) else stoppedElapsedMs

    @Synchronized
    fun reset() {
        startedAt = 0L
        stoppedElapsedMs = 0L
    }
}

/** Shared bot-status clock: written by the service/overlay, read by the UI. */
object SessionClock {
    private val timer = SessionTimer()

    val isRunning: Boolean get() = timer.running

    fun start(now: Long = SystemClock.elapsedRealtime()) = timer.start(now)

    fun startIfIdle(now: Long = SystemClock.elapsedRealtime()) {
        if (!timer.running) timer.start(now)
    }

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
