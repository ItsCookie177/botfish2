package com.fishbot.ui.release

import com.fishbot.vision.Calibration
import com.fishbot.vision.NormRect

/** Persentase ROI (0..100) terhadap ukuran frame; nilai disimpan di [ReleasePrefs]. */
data class Roi(val x: Float, val y: Float, val w: Float, val h: Float) {
    companion object {
        // Default identik dengan `Calibration.Default` supaya perilaku lama
        // tidak berubah saat belum ada hasil kalibrasi pengguna.
        val Popup = Roi(28.625f, 15.972f, 42.75f, 59.722f)
        val Bar = Roi(60f, 31.667f, 3.31f, 50.138f)
        val CastBar = Roi(52.78f, 43.115f, 1f, 11.683f)
        val Button = Roi(84.4f, 65f, 14.4f, 32f)
        val Bag = Roi(69.6875f, 84.0278f, 5.625f, 12.5f)
    }
}

fun Roi.toNormRect(): NormRect =
    NormRect(
        left = (x / 100f).coerceIn(0f, 1f),
        top = (y / 100f).coerceIn(0f, 1f),
        right = ((x + w) / 100f).coerceIn(0f, 1f),
        bottom = ((y + h) / 100f).coerceIn(0f, 1f),
    )

data class CalibrationRoi(
    val popup: Roi = Roi.Popup,
    val bar: Roi = Roi.Bar,
    val castBar: Roi = Roi.CastBar,
    val button: Roi = Roi.Button,
    val bag: Roi = Roi.Bag,
)

/** Terapkan ROI popup/bar/castBar yang tersimpan ke kalibrasi detektor. */
fun CalibrationRoi.toCalibration(base: Calibration = Calibration.Default): Calibration =
    base.copy(
        popup = popup.toNormRect(),
        castBar = castBar.toNormRect(),
        barTrack = bar.toNormRect(),
    )
