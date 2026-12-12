package com.fishbot.control

/** Values learned across casts; persisted so the next session starts warm. */
data class CastLearning(
    val durationMs: Long = CastTuning.INITIAL_D_MS,
    val latencyMs: Long = CastTuning.INITIAL_L_MS,
    val fullRows: Float = 0f,
    val peaks: List<Float> = emptyList(),
) {
    val trackRows: Float
        get() = if (peaks.isEmpty()) fullRows else median(peaks)

    fun withLatency(measuredMs: Long): CastLearning {
        val next = latencyMs + CastTuning.L_ALPHA * (measuredMs - latencyMs).toFloat()
        return copy(
            latencyMs = next.toLong().coerceIn(CastTuning.L_MIN_MS, CastTuning.L_MAX_MS),
        )
    }

    fun withDuration(observedMs: Long, halfWeight: Boolean): CastLearning {
        val current = durationMs.toFloat()
        val observed = observedMs.toFloat()
        if (observed <= 0f) return this
        if (kotlin.math.abs(observed - current) > current * CastTuning.D_OUTLIER_FRACTION) {
            return this
        }
        val alpha = if (halfWeight) CastTuning.D_ALPHA_HALF else CastTuning.D_ALPHA
        val next = current + alpha * (observed - current)
        return copy(
            durationMs = next.toLong().coerceIn(CastTuning.D_MIN_MS, CastTuning.D_MAX_MS),
        )
    }

    fun withPeak(peakRows: Float): CastLearning {
        if (peakRows <= 0f) return this
        val next = (peaks + peakRows).takeLast(CastTuning.PEAK_HISTORY)
        return copy(peaks = next, fullRows = if (fullRows > 0f) fullRows else median(next))
    }

    companion object {
        fun median(values: List<Float>): Float {
            if (values.isEmpty()) return 0f
            val sorted = values.sorted()
            val mid = sorted.size / 2
            return if (sorted.size % 2 == 1) {
                sorted[mid]
            } else {
                (sorted[mid - 1] + sorted[mid]) / 2f
            }
        }
    }
}
