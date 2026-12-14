package com.fishbot.vision

/**
 * Adapter tipis untuk port Rust. Parameter primitif (tanpa Frame/Calibration)
 * supaya bisa direkam rust-anything, perilakunya sama persis dengan
 * [Detector.readBar].
 */
object BarDetectPure {

    /**
     * Hasil: [boxTop, boxBottom, fishY, boxConfidence, fishConfidence].
     * fishY = -1.0 saat tidak ada ikan. Array kosong saat bar tidak terbaca
     * (padanan `null` dari [Detector.readBar]); binding JNI rust-anything
     * belum bisa meneruskan `null` untuk tipe array.
     */
    @JvmStatic
    fun readBar(
        argb: IntArray,
        width: Int,
        height: Int,
        barLeft: Float,
        barTop: Float,
        barRight: Float,
        barBottom: Float,
        columnInset: Float,
        boxLumaMargin: Float,
        boxGreenMargin: Float,
        fishLumaMargin: Float,
        fishGreenMargin: Float,
        minBoxSpanRatio: Float,
        minBoxConfidence: Float,
    ): DoubleArray {
        val frame = Frame(width, height, argb)
        val calibration = Calibration.Default.copy(
            barTrack = NormRect(barLeft, barTop, barRight, barBottom),
            barColumnInset = columnInset,
            boxLumaMargin = boxLumaMargin,
            boxGreenMargin = boxGreenMargin,
            fishLumaMargin = fishLumaMargin,
            fishGreenMargin = fishGreenMargin,
            minBoxSpanRatio = minBoxSpanRatio,
            minBoxConfidence = minBoxConfidence,
        )
        val bar = Detector(calibration).readBar(frame) ?: return doubleArrayOf()
        return doubleArrayOf(
            bar.boxTop.toDouble(),
            bar.boxBottom.toDouble(),
            (bar.fishY ?: -1).toDouble(),
            bar.boxConfidence.toDouble(),
            bar.fishConfidence.toDouble(),
        )
    }
}
