package com.fishbot.control

enum class BigBiteResponse { STOP_AND_ALERT, TAP_THEN_STOP }

/** All tunables for the big-fish (epic+) tap button, in one place. */
object BigBiteTuning {
    /**
     * Default: deteksi ikon big fish -> ketuk di tengah ikon (konfirmasi 2
     * frame, retry tiap 500 ms maks 3x) -> setelah ikon hilang baru stop.
     */
    val BIG_BITE_ACTION: BigBiteResponse = BigBiteResponse.TAP_THEN_STOP

    // Detector: 2x downscale on both axes, one pass over the RGBA buffer.
    const val SAMPLE_STEP = 2

    // Isi belah ketupat biru dongker, sekitar RGB(12, 27, 63).
    const val NAVY_MAX_R = 60
    const val NAVY_MAX_G = 75
    const val NAVY_MIN_B = 30
    const val NAVY_MAX_B = 125
    const val NAVY_MIN_B_MINUS_R = 15
    const val NAVY_MIN_B_MINUS_G = 10

    // Bingkai emas, sekitar RGB(250, 207, 98).
    const val GOLD_MIN_R = 150
    const val GOLD_MIN_G = 90
    const val GOLD_MAX_G = 245
    const val GOLD_MIN_B = 20
    const val GOLD_MAX_B = 165
    const val GOLD_MIN_R_MINUS_G = 10
    const val GOLD_MIN_G_MINUS_B = 20
    const val GOLD_MIN_R_MINUS_B = 55
    const val GOLD_MAX_OUT_FRAC = 0.20f
    const val GOLD_INWARD_FRAC = 0.03f
    const val GOLD_MIN_SIDE_HITS = 4

    val GOLD_SAMPLE_T = floatArrayOf(0.25f, 0.375f, 0.5f, 0.625f, 0.75f)

    // Bentuk belah ketupat, relatif terhadap tinggi frame (ikon ~0.24*h).
    const val MIN_DIAMOND_FRAC_OF_HEIGHT = 0.15f
    const val MAX_DIAMOND_FRAC_OF_HEIGHT = 0.34f
    const val MIN_ASPECT = 0.82f
    const val MAX_ASPECT = 1.22f
    // Setelah lubang ikan ditutup, belah ketupat mengisi ~50% bbox.
    const val MIN_DIAMOND_EXTENT = 0.38f
    const val MAX_DIAMOND_EXTENT = 0.62f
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
