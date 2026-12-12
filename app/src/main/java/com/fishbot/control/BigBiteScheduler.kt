package com.fishbot.control

import com.fishbot.vision.BigBiteCandidate

enum class BigBiteAction { NONE, TAP, SUCCESS, FAILED }

data class BigBiteEvent(
    val attempts: Int,
    val ageMs: Long,
    val reason: String,
)

/**
 * Owns the tap-confirm-retry chain. No allocation per frame; events are
 * allocated only when the chain starts or ends.
 */
class BigBiteScheduler {
    var active = false
        private set
    var attempts = 0
        private set
    var firstSeenAt = 0L
        private set
    var tapCandidate: BigBiteCandidate? = null
        private set
    var lastEvent: BigBiteEvent? = null
        private set

    private var tapAt = 0L
    private var preTapArea = 0
    private var goneStreak = 0

    fun onFrame(
        now: Long,
        candidate: BigBiteCandidate?,
        barDetected: Boolean,
        waiting: Boolean,
    ): BigBiteAction {
        if (!active) {
            if (candidate == null || !waiting) return BigBiteAction.NONE
            active = true
            attempts = 1
            firstSeenAt = now
            tapAt = now
            tapCandidate = candidate
            preTapArea = candidate.areaPx
            goneStreak = 0
            lastEvent = null
            return BigBiteAction.TAP
        }

        if (barDetected) {
            return finish(now, "bar")
        }

        val gone = candidate == null ||
            candidate.areaPx < preTapArea * BigBiteTuning.GONE_AREA_FRACTION
        if (gone) {
            goneStreak++
            if (goneStreak >= BigBiteTuning.CONFIRM_FRAMES) {
                return finish(now, "gone")
            }
        } else {
            goneStreak = 0
        }

        if (!waiting) {
            return fail(now, "state")
        }

        if (candidate != null) tapCandidate = candidate
        val elapsed = now - firstSeenAt
        if (elapsed > BigBiteTuning.TOTAL_BUDGET_MS) {
            return fail(now, "timeout")
        }
        if (candidate != null && now - tapAt >= BigBiteTuning.RETRY_DELAY_MS) {
            if (attempts >= BigBiteTuning.MAX_ATTEMPTS) {
                return fail(now, "3 attempts")
            }
            attempts++
            tapAt = now
            return BigBiteAction.TAP
        }
        return BigBiteAction.NONE
    }

    fun onTapFailed(now: Long) {
        if (active) {
            active = false
            lastEvent = BigBiteEvent(attempts, now - firstSeenAt, "inject")
        }
    }

    fun reset() {
        active = false
        attempts = 0
        firstSeenAt = 0L
        tapAt = 0L
        preTapArea = 0
        goneStreak = 0
        tapCandidate = null
        lastEvent = null
    }

    private fun finish(now: Long, reason: String): BigBiteAction {
        active = false
        lastEvent = BigBiteEvent(attempts, now - firstSeenAt, reason)
        return BigBiteAction.SUCCESS
    }

    private fun fail(now: Long, reason: String): BigBiteAction {
        active = false
        lastEvent = BigBiteEvent(attempts, now - firstSeenAt, reason)
        return BigBiteAction.FAILED
    }
}
