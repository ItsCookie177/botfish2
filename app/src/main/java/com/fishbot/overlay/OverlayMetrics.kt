package com.fishbot.overlay

import kotlin.math.min

/**
 * Geometri yang dipakai bersama oleh Compose dan uji tampilan.
 * Semua nilai px; pemanggil mengonversi dp -> px lewat density.
 */
object OverlayMetrics {

    /** Margin total (kiri+kanan / atas+bawah) panel terhadap layar. */
    const val PANEL_MARGIN_DP = 24f

    fun panelWidthDp(screenWidthDp: Float): Float =
        min(OverlayTokens.PANEL_WIDTH_DP.toFloat(), (screenWidthDp - PANEL_MARGIN_DP).coerceAtLeast(1f))

    fun panelHeightDp(screenHeightDp: Float): Float =
        min(OverlayTokens.PANEL_HEIGHT_DP.toFloat(), (screenHeightDp - PANEL_MARGIN_DP).coerceAtLeast(1f))

    /** Lebar efektif untuk teks item rel navigasi. */
    fun navLabelWidthDp(): Float =
        OverlayTokens.NAV_WIDTH_DP.toFloat() -
            2 * OverlayTokens.NAV_ITEM_PADDING_DP -
            OverlayTokens.NAV_ICON_DP -
            OverlayTokens.NAV_ICON_GAP_DP

    fun sliderFraction(value: Int, min: Int, max: Int): Float =
        ((value - min).toFloat() / (max - min)).coerceIn(0f, 1f)

    /** Lebar trek efektif: lebar total dikurangi diameter thumb. */
    fun sliderTrackWidthPx(widthPx: Float, thumbPx: Float): Float =
        (widthPx - thumbPx).coerceAtLeast(1f)

    /** Titik tengah thumb; 0 -> setengah thumb dari kiri, 1 -> setengah thumb dari kanan. */
    fun sliderThumbCenterPx(widthPx: Float, thumbPx: Float, value: Int, min: Int, max: Int): Float =
        thumbPx / 2f + sliderFraction(value, min, max) * sliderTrackWidthPx(widthPx, thumbPx)

    fun switchTrackLeftPx(touchWidthPx: Float, trackWidthPx: Float): Float =
        (touchWidthPx - trackWidthPx) / 2f

    /** Tepi kiri knob relatif kotak sentuh; jarak ke tepi trek = inset (3 dp) saat OFF dan ON. */
    fun switchKnobLeftPx(
        touchWidthPx: Float,
        trackWidthPx: Float,
        insetPx: Float,
        travelPx: Float,
        checked: Boolean,
    ): Float = switchTrackLeftPx(touchWidthPx, trackWidthPx) + insetPx + if (checked) travelPx else 0f

    /** Sisa ruang di kanan knob saat ON, diukur dari tepi trek. */
    fun switchRightGapPx(
        trackWidthPx: Float,
        knobPx: Float,
        insetPx: Float,
        travelPx: Float,
    ): Float = trackWidthPx - (insetPx + travelPx + knobPx)

    /** Inset bulatan pil dari tepi luar: border + padding. */
    fun pillInnerInsetDp(): Int = OverlayTokens.PILL_BORDER_DP + OverlayTokens.PILL_PADDING_DP

    /** Diameter bulatan harus mengisi tinggi pil dikurangi inset dua sisi. */
    fun pillCircleDp(heightDp: Int): Int = heightDp - 2 * pillInnerInsetDp()
}
