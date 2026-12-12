package com.fishbot.control

/**
 * Hybrid release scheduler for the casting power bar. Pure logic with an
 * injected clock value: the service feeds the fill ratio and the frame
 * timestamp, the planner decides when to release.
 */
class CastPlanner {

    enum class Mode { EARLY_FULL, PREDICTED, TIMEOUT, FALLBACK, MANUAL }

    data class Decision(
        val release: Boolean = false,
        val mode: Mode? = null,
        val ratio: Float? = null,
    )

    var durationMs: Long = CastTuning.INITIAL_D_MS
        private set
    var latencyMs: Long = CastTuning.INITIAL_L_MS
        private set
    var offsetMs: Long = CastTuning.TARGET_OFFSET_MS
        private set
    var trimMs: Long = 0L
        private set

    var holdStartMs: Long = -1L
        private set
    var startMs: Long = -1L
        private set
    var fullAtMs: Long = -1L
        private set
    var sendAtMs: Long = -1L
        private set
    var peakRatio: Float = 0f
        private set
    var maxRatio: Float = 0f
        private set
    var lastRatio: Float? = null
        private set
    var released: Boolean = false
        private set

    private var prevRatio: Float? = null
    private var riseStreak = 0

    fun start(
        holdStartMs: Long,
        durationMs: Long = CastTuning.INITIAL_D_MS,
        latencyMs: Long = CastTuning.INITIAL_L_MS,
        offsetMs: Long = CastTuning.TARGET_OFFSET_MS,
        trimMs: Long = 0L,
    ) {
        this.holdStartMs = holdStartMs
        this.durationMs = durationMs
        this.latencyMs = latencyMs
        this.offsetMs = offsetMs
        this.trimMs = trimMs
        startMs = -1L
        fullAtMs = -1L
        sendAtMs = -1L
        peakRatio = 0f
        maxRatio = 0f
        lastRatio = null
        released = false
        prevRatio = null
        riseStreak = 0
    }

    fun update(ratio: Float?, nowMs: Long): Decision {
        if (holdStartMs < 0L) return Decision(ratio = ratio)
        lastRatio = ratio

        if (ratio != null) {
            if (ratio > peakRatio) peakRatio = ratio
            if (ratio > maxRatio) maxRatio = ratio
            if (ratio >= CastTuning.FULL_RATIO && fullAtMs < 0L) fullAtMs = nowMs
        }
        if (released) return Decision(ratio = ratio)

        trackStart(ratio, nowMs)
        if (startMs < 0L) {
            if (nowMs - holdStartMs >= CastTuning.FALLBACK_TIMEOUT_MS &&
                maxRatio < CastTuning.FALLBACK_MAX_RATIO
            ) {
                released = true
                return Decision(true, Mode.FALLBACK, ratio)
            }
            return Decision(ratio = ratio)
        }

        if (ratio != null && ratio >= CastTuning.FULL_RATIO &&
            sendAtMs > 0L && nowMs < sendAtMs - CastTuning.RELEASE_DEBOUNCE_MS
        ) {
            released = true
            return Decision(true, Mode.EARLY_FULL, ratio)
        }
        if (nowMs >= sendAtMs) {
            if (ratio != null && ratio >= CastTuning.PREDICTED_MIN_RATIO) {
                released = true
                return Decision(true, Mode.PREDICTED, ratio)
            }
            val deadline = startMs + (durationMs * CastTuning.TIMEOUT_D_FACTOR).toLong()
            if (nowMs >= deadline) {
                released = true
                return Decision(true, Mode.TIMEOUT, ratio)
            }
        }
        return Decision(ratio = ratio)
    }

    /** Marks the first frame where the bar is at least FULL_RATIO. */
    fun markFull(nowMs: Long) {
        if (fullAtMs < 0L) fullAtMs = nowMs
    }

    fun markReleased() {
        released = true
    }

    private fun trackStart(ratio: Float?, nowMs: Long) {
        if (startMs >= 0L || ratio == null) {
            if (ratio == null) riseStreak = 0
            prevRatio = ratio
            return
        }
        val prev = prevRatio
        if (prev != null && ratio > prev) {
            riseStreak++
        } else {
            riseStreak = 0
        }
        if (ratio >= CastTuning.START_RATIO && riseStreak >= 2) {
            startMs = nowMs
            sendAtMs = startMs + durationMs + offsetMs - latencyMs + trimMs
        } else if (ratio >= CastTuning.FULL_RATIO) {
            startMs = nowMs
            sendAtMs = startMs + durationMs + offsetMs - latencyMs + trimMs
        }
        prevRatio = ratio
    }
}
