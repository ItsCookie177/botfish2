package com.fishbot.vision

import android.util.Log

/**
 * JNI langsung untuk [BarDetectPure.readBar]: hanya membaca track minigame
 * dari `IntArray` tanpa deteksi panel/HUD penuh. Satu `.so` dengan
 * [FrameVisionNative] dan [BigBiteNative] (`libframevisionjni.so`).
 */
object BarDetectNative {

    /** `libframevisionjni.so` berhasil dimuat. */
    val loaded: Boolean = try {
        System.loadLibrary("framevisionjni")
        true
    } catch (t: Throwable) {
        Log.w("FishBot", "libframevisionjni tidak tersedia untuk bar: ${t.message}")
        false
    }

    /**
     * Hasil: `[boxTop, boxBottom, fishY, boxConfidence, fishConfidence]`.
     * Array kosong saat bar tidak terbaca.
     */
    @JvmStatic
    external fun readBarNative(
        argb: IntArray,
        width: Int,
        height: Int,
        barLeft: Double,
        barTop: Double,
        barRight: Double,
        barBottom: Double,
        columnInset: Double,
        boxLumaMargin: Double,
        boxGreenMargin: Double,
        fishLumaMargin: Double,
        fishGreenMargin: Double,
        minBoxSpanRatio: Double,
        minBoxConfidence: Double,
    ): DoubleArray

    fun readBar(frame: Frame, calibration: Calibration): BarReading? {
        val track = calibration.barTrack
        val out = readBarNative(
            frame.argb,
            frame.width,
            frame.height,
            track.left.toDouble(),
            track.top.toDouble(),
            track.right.toDouble(),
            track.bottom.toDouble(),
            calibration.barColumnInset.toDouble(),
            calibration.boxLumaMargin.toDouble(),
            calibration.boxGreenMargin.toDouble(),
            calibration.fishLumaMargin.toDouble(),
            calibration.fishGreenMargin.toDouble(),
            calibration.minBoxSpanRatio.toDouble(),
            calibration.minBoxConfidence.toDouble(),
        )
        if (out.size < 5) return null
        return BarReading(
            boxTop = out[0].toInt(),
            boxBottom = out[1].toInt(),
            fishY = out[2].takeIf { it >= 0.0 }?.toInt(),
            boxConfidence = out[3].toFloat(),
            fishConfidence = out[4].toFloat(),
        )
    }
}
