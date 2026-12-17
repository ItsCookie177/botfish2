package com.fishbot.vision

import kotlin.math.abs

/**
 * Konversi koordinat frame MediaProjection (hasil downscale [com.fishbot.capture.CaptureEngine])
 * ke koordinat layar asli pada orientasi sekarang.
 *
 * CaptureEngine mencerminkan seluruh layar, jadi frame tidak di-crop dan
 * [originX]/[originY] = 0. Offset itu tetap disediakan untuk frame yang
 * dipotong ROI: koordinat detektor diukur dari awal ROI, sedangkan layar
 * diukur dari awal frame penuh.
 *
 * [usable] false berarti frame berasal dari orientasi/aspect yang berbeda
 * dengan layar (mis. frame terakhir sebelum rotasi), sehingga titiknya tidak
 * boleh dipakai untuk tap.
 */
data class FrameMap(
    val frameWidth: Int,
    val frameHeight: Int,
    val screenWidth: Int,
    val screenHeight: Int,
    val originX: Int = 0,
    val originY: Int = 0,
) {
    val scaleX: Float get() = screenWidth.toFloat() / frameWidth

    val scaleY: Float get() = screenHeight.toFloat() / frameHeight

    val orientationMatches: Boolean
        get() = frameWidth > 0 && frameHeight > 0 && screenWidth > 0 && screenHeight > 0 &&
            (frameWidth >= frameHeight) == (screenWidth >= screenHeight)

    /** Selisih relatif aspect frame vs layar; besar saat rotasi belum sinkron. */
    val aspectError: Float
        get() {
            if (frameWidth <= 0 || frameHeight <= 0 || screenWidth <= 0 || screenHeight <= 0) {
                return Float.MAX_VALUE
            }
            val frameAspect = frameWidth.toFloat() / frameHeight
            val screenAspect = screenWidth.toFloat() / screenHeight
            return abs(frameAspect - screenAspect) / screenAspect
        }

    val usable: Boolean get() = orientationMatches && aspectError <= ASPECT_TOLERANCE

    fun toScreenX(frameX: Float): Float =
        ((frameX + originX) * scaleX).coerceIn(0f, (screenWidth - 1).toFloat())

    fun toScreenY(frameY: Float): Float =
        ((frameY + originY) * scaleY).coerceIn(0f, (screenHeight - 1).toFloat())

    companion object {
        /** Toleransi aspect; pembulatan lebar/tinggi capture masih jauh di bawah ini. */
        const val ASPECT_TOLERANCE = 0.05f
    }
}
