package com.fishbot.vision;

import android.util.Log;

/**
 * JNI langsung untuk [FrameVisionPure.analyze] (tanpa JSON). `.so` dibangun di
 * CI untuk arm64-v8a; kalau tidak tersedia, [loaded] false dan pemanggil tetap
 * memakai jalur Kotlin.
 */
object FrameVisionNative {

    /** `libframevisionjni.so` berhasil dimuat. */
    val loaded: Boolean = try {
        System.loadLibrary("framevisionjni")
        true
    } catch (t: Throwable) {
        Log.w("FishBot", "libframevisionjni tidak tersedia: ${t.message}")
        false
    }

    /**
     * Sama persis dengan [FrameVisionPure.analyze], tapi lewat JNI langsung.
     *
     * [previousState] = ordinal state terkonfirmasi frame sebelumnya (`-1`
     * kalau belum ada), dipakai memutuskan `readBar` seperti
     * `CaptureService.onFrame`.
     */
    @JvmStatic
    external fun analyze(
        argb: IntArray,
        width: Int,
        height: Int,
        buttonRoi: DoubleArray,
        lastNonOrange: Int,
        previousState: Int,
        cal: DoubleArray,
    ): DoubleArray
}
