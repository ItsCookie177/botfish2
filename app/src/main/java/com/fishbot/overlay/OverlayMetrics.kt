package com.fishbot.overlay

import kotlin.math.min

/**
 * Geometri yang dipakai bersama oleh Compose dan uji tampilan.
 * Semua nilai px; pemanggil mengonversi dp -> px lewat density.
 */
object OverlayMetrics {

    /** Margin total (kiri+kanan / atas+bawah) panel terhadap layar. */
    const val PANEL_MARGIN_DP = OverlayTokens.PANEL_SCREEN_MARGIN_DP.toFloat()

    /** Lebar panel yang diminta, dibatasi ukuran minimum/maksimum dan sisa layar. */
    fun panelWidthDp(
        screenWidthDp: Float,
        requestedDp: Float = OverlayTokens.PANEL_WIDTH_DP.toFloat(),
    ): Float = clampPanel(
        screenWidthDp,
        requestedDp,
        OverlayTokens.PANEL_WIDTH_MIN_DP.toFloat(),
        OverlayTokens.PANEL_WIDTH_MAX_DP.toFloat(),
    )

    fun panelHeightDp(
        screenHeightDp: Float,
        requestedDp: Float = OverlayTokens.PANEL_HEIGHT_DP.toFloat(),
    ): Float = clampPanel(
        screenHeightDp,
        requestedDp,
        OverlayTokens.PANEL_HEIGHT_MIN_DP.toFloat(),
        OverlayTokens.PANEL_HEIGHT_MAX_DP.toFloat(),
    )

    /** Faktor skala UI dari persen; dipakai untuk isi panel, pil, dan menu Mode. */
    fun uiScaleFactor(percent: Int): Float =
        percent.coerceIn(OverlayTokens.UI_SCALE_MIN, OverlayTokens.UI_SCALE_MAX) / 100f

    /** Lebar sidebar: 30% panel, dijepit 132..168 dp. */
    fun sidebarWidthDp(panelWidthDp: Float): Float =
        (panelWidthDp * OverlayTokens.PANEL_SIDEBAR_FRACTION).coerceIn(
            OverlayTokens.PANEL_SIDEBAR_MIN_DP.toFloat(),
            OverlayTokens.PANEL_SIDEBAR_MAX_DP.toFloat(),
        )

    private fun clampPanel(screenDp: Float, requestedDp: Float, minDp: Float, maxDp: Float): Float {
        val room = (screenDp - PANEL_MARGIN_DP).coerceAtLeast(1f)
        val upper = min(maxDp, room)
        val lower = min(minDp, upper)
        return requestedDp.coerceIn(lower, upper)
    }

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
