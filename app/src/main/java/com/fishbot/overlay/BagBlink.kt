package com.fishbot.overlay

/**
 * Pure 1 Hz blink/ring maths for the bag-full pill so the motion can be unit
 * tested without Compose. [phase] runs 0..1 over [OverlayTokens.BAG_BLINK_MS].
 */
object BagBlink {
    /** Alpha 1 -> 0.6 -> 1 with smooth (ease-in-out) triangle. */
    fun alpha(phase: Float, motion: Boolean = true): Float {
        if (!motion) return 1f
        val t = phase.coerceIn(0f, 1f)
        val triangle = if (t <= 0.5f) t * 2f else (1f - t) * 2f
        val eased = triangle * triangle * (3f - 2f * triangle)
        return 1f - (1f - OverlayTokens.BAG_BLINK_MIN_ALPHA) * eased
    }

    /** Ring grows to [OverlayTokens.BAG_RING_MAX_DP] while fading out. */
    fun ringAlpha(phase: Float, motion: Boolean = true): Float =
        if (!motion) 0f else (1f - phase.coerceIn(0f, 1f)) * OverlayTokens.BAG_RING_ALPHA

    fun ringExpandDp(phase: Float, motion: Boolean = true): Float =
        if (!motion) 0f else phase.coerceIn(0f, 1f) * OverlayTokens.BAG_RING_MAX_DP
}
