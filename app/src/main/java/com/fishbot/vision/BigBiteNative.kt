package com.fishbot.vision

import android.util.Log
import java.nio.ByteBuffer

/**
 * JNI langsung untuk `BigBitePure.scan` (tanpa JSON, `ByteBuffer` dibaca lewat
 * alamat direct buffer jadi tidak ada salinan). Satu `.so` dengan
 * [FrameVisionNative] (`libframevisionjni.so`).
 */
object BigBiteNative {

    /** `libframevisionjni.so` berhasil dimuat. */
    val loaded: Boolean = try {
        System.loadLibrary("framevisionjni")
        true
    } catch (t: Throwable) {
        Log.w("FishBot", "libframevisionjni tidak tersedia untuk big bite: ${t.message}")
        false
    }

    /**
     * Susunan hasil sama dengan `BigBitePure.scan`:
     * `[found, centerX, centerY, widthPx, heightPx, areaPx, medianHue, avgR,
     * avgG, avgB, excludedCount]`, lalu 5 nilai per excluded.
     */
    @JvmStatic
    external fun scan(
        buffer: ByteBuffer,
        pixelStride: Int,
        rowStride: Int,
        width: Int,
        height: Int,
    ): DoubleArray

    /** Kandidat dari susunan [scan]; `null` saat tidak ada yang cocok. */
    fun candidateOf(fields: DoubleArray, frameWidth: Int, frameHeight: Int): BigBiteCandidate? {
        if (fields.size < BigBitePure.FIELD_COUNT || fields[0] == 0.0) return null
        return BigBiteCandidate(
            centerX = fields[1].toFloat(),
            centerY = fields[2].toFloat(),
            widthPx = fields[3].toInt(),
            heightPx = fields[4].toInt(),
            areaPx = fields[5].toInt(),
            medianHue = fields[6].toInt(),
            avgR = fields[7].toInt(),
            avgG = fields[8].toInt(),
            avgB = fields[9].toInt(),
            frameWidth = frameWidth,
            frameHeight = frameHeight,
        )
    }

    /** Daftar zona HUD yang dilewati pada frame terakhir. */
    fun excludedOf(fields: DoubleArray): List<ExcludedBigBite> {
        if (fields.size < BigBitePure.FIELD_COUNT) return emptyList()
        val count = fields[10].toInt()
        if (count <= 0) return emptyList()
        val available = (fields.size - BigBitePure.FIELD_COUNT) / BigBitePure.EXCLUDED_STRIDE
        return (0 until minOf(count, available)).map { index ->
            val base = BigBitePure.FIELD_COUNT + index * BigBitePure.EXCLUDED_STRIDE
            ExcludedBigBite(
                zone = fields[base].toInt(),
                centerXFrac = fields[base + 1].toFloat(),
                centerYFrac = fields[base + 2].toFloat(),
                widthPx = fields[base + 3].toInt(),
                heightPx = fields[base + 4].toInt(),
            )
        }
    }
}
