package com.fishbot.control

/**
 * Decides when to release the casting button from the power bar fill ratio.
 * Pure logic, no Android classes.
 *
 * Release when: fill has been at/above the threshold for releaseDelayMs
 * (including a bar that jumps straight to full), predicted full minus latency
 * (adaptive), or maxHoldMs. maxHoldMs forces a release so a bar that never
 * fills cannot hang the bot.
 */
class CastController(
    private val threshold: Float = 0.92f,
    private val releaseDelayMs: Long = 60,
    private val maxHoldMs: Long = 4_000,
    private val adaptive: Boolean = true,
    private val latencyMs: Long = 120,
) {
    enum class Action { NONE, RELEASE }

    var startedAt = -1L
        private set
    var lastFill: Float? = null
        private set
    var reason: String? = null
        private set

    private var aboveSince = -1L
    private var releaseAt = -1L
    private var prevFill = -1f
    private var prevAt = 0L
    private var rate = 0f
    private var samples = 0

    fun start(now: Long) {
        startedAt = now
        aboveSince = -1L
        releaseAt = -1L
        prevFill = -1f
        prevAt = 0L
        rate = 0f
        samples = 0
        lastFill = null
        reason = null
    }

    fun update(fill: Float?, now: Long): Action {
        if (startedAt < 0) start(now)
        lastFill = fill

        if (fill != null) {
            if (prevFill >= 0) {
                val dt = now - prevAt
                if (dt >= 80 && fill > prevFill) {
                    val instant = (fill - prevFill) * 1000f / dt
                    rate = if (samples == 0) instant else rate * 0.6f + instant * 0.4f
                    samples++
                }
            }
            prevFill = fill
            prevAt = now

            if (adaptive && samples >= 3 && rate > 0.01f) {
                val eta = (1f - fill) * 1000f / rate
                if (eta <= latencyMs + releaseDelayMs) return release("prediksi eta=${eta.toInt()}ms")
            }
            if (fill >= threshold) {
                if (aboveSince < 0) {
                    aboveSince = now
                    releaseAt = now + releaseDelayMs
                }
                if (now >= releaseAt) return release("threshold ${"%.2f".format(fill)}")
            } else {
                aboveSince = -1L
                releaseAt = -1L
            }
        }

        if (now - startedAt >= maxHoldMs) return release("max hold ${now - startedAt}ms")
        return Action.NONE
    }

    fun reset() {
        startedAt = -1L
        aboveSince = -1L
        releaseAt = -1L
        prevFill = -1f
        prevAt = 0L
        rate = 0f
        samples = 0
    }

    private fun release(why: String): Action {
        reason = why
        return Action.RELEASE
    }
}
