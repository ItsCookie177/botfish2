package com.fishbot.control

import com.fishbot.vision.BarReading

/**
 * Keeps the minigame box on the fish by holding/releasing the Tarik button.
 * Units are capture-frame pixels; y grows downward, so holding moves the box up.
 */
class Controller(
    private val lookaheadMs: Float = 150f,
    private val deadzone: Float = 10f,
    private val velocityAlpha: Float = 0.6f,
) {
    private var lastCenter = Float.NaN
    private var lastTime = 0L
    private var velocity = 0f

    var holding = false
        private set

    fun update(bar: BarReading, now: Long): Boolean {
        val center = (bar.boxTop + bar.boxBottom) / 2f
        val dt = (now - lastTime).toFloat()
        velocity = if (!lastCenter.isNaN() && dt in 1f..600f) {
            val raw = (center - lastCenter) / dt
            velocityAlpha * velocity + (1f - velocityAlpha) * raw
        } else {
            0f
        }
        lastCenter = center
        lastTime = now

        val fish = bar.fishY ?: return holding
        // ponytail: linear velocity only, no gravity/acceleration model. Add the
        // model if the box overshoots the fish in the recording.
        val error = fish - (center + velocity * lookaheadMs)
        if (error > deadzone) {
            holding = false
        } else if (error < -deadzone) {
            holding = true
        }
        return holding
    }

    fun reset() {
        lastCenter = Float.NaN
        lastTime = 0L
        velocity = 0f
        holding = false
    }
}
