package com.fishbot.control

/** Named constants for casting bar reading, release scheduling and learning. */
object CastTuning {
    // Bar pixel classifier: warm fill (red/yellow/green) vs gray/water-blue.
    const val MIN_COLOR_LEAD = 12
    const val MIN_BRIGHTNESS = 90
    const val SAMPLE_COLUMNS = 4
    const val MIN_FILLED_ROWS = 2

    // Ratio reference: initial full track height as a fraction of the ROI.
    const val INITIAL_FULL_TRACK_RATIO = 0.83f
    const val FULL_RATIO = 0.97f
    const val PREDICTED_MIN_RATIO = 0.9f
    const val START_RATIO = 0.05f
    const val RELEASE_DEBOUNCE_MS = 30L

    // Scheduler / learner seeds.
    const val HOLD_MIN_MS = 300
    const val HOLD_MAX_MS = 2_000
    const val INITIAL_D_MS = 1_050L
    const val INITIAL_L_MS = 120L
    const val TARGET_OFFSET_MS = 60L
    const val FALLBACK_MAX_RATIO = 0.5f
    const val FALLBACK_TIMEOUT_MS = 2_500L
    const val TIMEOUT_D_FACTOR = 1.4f

    const val L_ALPHA = 0.3f
    const val D_ALPHA = 0.25f
    const val D_ALPHA_HALF = 0.125f
    const val L_MIN_MS = 0L
    const val L_MAX_MS = 400L
    const val D_MIN_MS = 600L
    const val D_MAX_MS = 2_000L
    const val D_OUTLIER_FRACTION = 0.4f

    const val PEAK_HISTORY = 10

    /** ROI height * this is used until the full track is learned. */
    fun initialFullRows(roiHeight: Int): Float =
        (roiHeight * INITIAL_FULL_TRACK_RATIO).coerceAtLeast(1f)
}
