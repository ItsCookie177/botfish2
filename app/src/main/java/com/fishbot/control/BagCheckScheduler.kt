package com.fishbot.control

/** One place for the bag-check tuning shared by service and tests. */
object BagCheckPolicy {
    /** Let the game settle before reading the bag. */
    const val SETTLE_MS = 300L
    /** A full/not-full decision needs this many agreeing frames... */
    const val CONFIRM_FRAMES = 2
    /** ...inside this window; otherwise the reading is stale. */
    const val CONFIRM_WINDOW_MS = 500L
}

enum class BagCheckOutcome { NONE, WAITING, FULL, NOT_FULL, UNREADABLE }

/**
 * Runs a short bag check before the bot throws bait. The service arms it on
 * the IDLE entry and suppresses the cast tap until the check completes.
 */
class BagCheckScheduler(
    private val settleMs: Long = BagCheckPolicy.SETTLE_MS,
    private val confirmFrames: Int = BagCheckPolicy.CONFIRM_FRAMES,
    private val confirmWindowMs: Long = BagCheckPolicy.CONFIRM_WINDOW_MS,
) {
    private var armedAt = -1L
    private var firstReadingAt = -1L
    private var firstFull = false
    private var readings = 0

    /** True while a check is waiting for its settle delay/frames. */
    val pending: Boolean get() = armedAt >= 0L

    fun reset() = clearCheck()

    /** Clears the armed check. */
    fun abort() = clearCheck()

    /** Arms a check before the next cast; repeated calls keep one check. */
    fun arm(now: Long) {
        if (pending) return
        armedAt = now + settleMs
        firstReadingAt = -1L
        firstFull = false
        readings = 0
    }

    /**
     * Feed one freshly detected bag reading. [readable] is false when the
     * template cannot be matched at all. Returns FULL only after enough
     * agreeing frames.
     */
    fun onFrame(now: Long, full: Boolean, readable: Boolean): BagCheckOutcome {
        if (armedAt < 0L) return BagCheckOutcome.NONE
        if (now < armedAt) return BagCheckOutcome.WAITING
        if (!readable) {
            clearCheck()
            return BagCheckOutcome.UNREADABLE
        }
        if (firstReadingAt < 0L) {
            firstReadingAt = now
            firstFull = full
            readings = 1
            return BagCheckOutcome.WAITING
        }
        if (now - firstReadingAt > confirmWindowMs) {
            clearCheck()
            return BagCheckOutcome.UNREADABLE
        }
        if (full != firstFull) {
            clearCheck()
            return BagCheckOutcome.NOT_FULL
        }
        readings++
        if (readings < confirmFrames) return BagCheckOutcome.WAITING
        clearCheck()
        return if (full) BagCheckOutcome.FULL else BagCheckOutcome.NOT_FULL
    }

    private fun clearCheck() {
        armedAt = -1L
        firstReadingAt = -1L
        firstFull = false
        readings = 0
    }
}
