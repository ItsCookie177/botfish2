package com.fishbot.control

enum class BigBiteResponse { STOP_AND_ALERT, TAP_THEN_STOP }

/** All tunables for the big-fish (epic+) tap button, in one place. */
object BigBiteTuning {
    /**
     * Default: deteksi ikon big fish -> ketuk di tengah ikon (konfirmasi 2
     * frame, retry tiap 500 ms maks 3x) -> setelah ikon hilang baru stop.
     */
    val BIG_BITE_ACTION: BigBiteResponse = BigBiteResponse.TAP_THEN_STOP

    // Detector: 4x downscale on both axes, one pass over the RGBA buffer.
    const val SAMPLE_STEP = 4
    const val MIN_RED = 190
    const val MIN_SATURATION = 0.45f
    const val MAX_SATURATION = 0.80f
    const val MIN_HUE_Q_NUM = 83
    const val MAX_HUE_Q_NUM = 367
    const val HUE_Q_DEN = 1_000
    const val CLOSE_ITERATIONS = 2
    const val MAX_MEDIAN_HUE = 20

    // Component shape filters, relative to the capture frame.
    const val MIN_WIDTH_FRAC_OF_HEIGHT = 0.11f
    const val MAX_WIDTH_FRAC_OF_HEIGHT = 0.21f
    const val MIN_ASPECT = 0.85f
    const val MAX_ASPECT = 1.18f
    const val MIN_EXTENT = 0.40f
    // New button: pale blue ring around a dark-blue circular face.
    const val RING_MIN_RED = 150
    const val RING_MIN_GREEN = 190
    const val RING_MIN_BLUE = 210
    const val RING_MIN_BLUE_RED = 30
    const val RING_MIN_GREEN_RED = 20
    const val MIN_RING_EXTENT = 0.08f
    const val MIN_RING_TEMPLATE_SCORE = 0.18f
    const val RING_OUTER_LUMA_MIN = 150f
    const val RING_FACE_MAX_LUMA = 125f
    const val RING_CONTRAST_MIN = 25f
    const val RING_BRIGHT_SAMPLE_MIN = 3
    const val RING_SAMPLE_COUNT = 12
    // Content check: template ikon ikan di tengah tombol (rasio terhadap bbox
    // kandidat + NCC), supaya blob oranye non-tombol tidak ikut lolos.
    const val FISH_TEMPLATE_WIDTH_FRAC = 0.759f
    const val FISH_TEMPLATE_HEIGHT_FRAC = 0.50f
    const val TEMPLATE_SEARCH_FRAC = 0.10f
    const val TEMPLATE_SAMPLE_MIN_WIDTH = 24
    const val MIN_TEMPLATE_SCORE = 0.55f
    const val FRAME_ASPECT_WARN = 16f / 9f
    const val FRAME_ASPECT_TOLERANCE = 0.02f

    // Scheduler: button lives ~1 s. Confirm 2 frame berturut-turut sebelum
    // ketuk pertama, cek ulang tiap 500 ms, maksimal 3 percobaan.
    const val CONFIRM_FRAMES = 2
    const val GONE_AREA_FRACTION = 0.30f
    const val RETRY_DELAY_MS = 500L
    const val MAX_ATTEMPTS = 3
    const val TOTAL_BUDGET_MS = 3_000L

    // Tap jitter/hold.
    const val TAP_JITTER_FRACTION = 0.10f
    const val TAP_HOLD_MIN_MS = 40L
    const val TAP_HOLD_MAX_MS = 70L

    // Getar big bite: 0,5-5 detik, langkah 0,5 detik.
    const val VIBRATE_MIN_MS = 500
    const val VIBRATE_MAX_MS = 5_000
    const val VIBRATE_STEP_MS = 500
    const val VIBRATE_DEFAULT_MS = 2_000

    fun snapVibrateMs(ms: Int): Int =
        ((ms + VIBRATE_STEP_MS / 2) / VIBRATE_STEP_MS * VIBRATE_STEP_MS)
            .coerceIn(VIBRATE_MIN_MS, VIBRATE_MAX_MS)

    data class Zone(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        fun contains(x: Float, y: Float): Boolean =
            x in left..right && y in top..bottom
    }

    /** HUD areas that must not be tapped, as fractions of the frame. */
    val EXCLUSION_ZONES: List<Zone> = listOf(
        Zone(0.000f, 0.000f, 0.375f, 0.156f),
        Zone(0.000f, 0.156f, 0.297f, 0.715f),
        Zone(0.741f, 0.000f, 1.000f, 0.128f),
        Zone(0.9375f, 0.128f, 1.000f, 0.368f),
        Zone(0.753f, 0.389f, 1.000f, 0.542f),
        Zone(0.241f, 0.757f, 0.753f, 1.000f),
        Zone(0.869f, 0.715f, 1.000f, 1.000f),
    )

    /** 1-based zone number, 0 when the point is outside every zone. */
    fun zoneAt(xFraction: Float, yFraction: Float): Int {
        EXCLUSION_ZONES.forEachIndexed { index, zone ->
            if (zone.contains(xFraction, yFraction)) return index + 1
        }
        return 0
    }
}
