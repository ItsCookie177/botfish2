package com.fishbot.vision

import java.nio.ByteBuffer
import java.util.Base64

/**
 * Adapter tipis untuk port Rust: [BigBiteDetector.scan] dengan parameter
 * primitif supaya bisa direkam rust-anything. `ByteArray` belum bisa lewat
 * wire Java, jadi isi buffer dikirim sebagai base64.
 *
 * Keluaran satu `DoubleArray`:
 * `[found, centerX, centerY, widthPx, heightPx, areaPx, medianHue, avgR, avgG,
 * avgB, excludedCount]`, lalu `excludedCount` blok berisi 5 nilai
 * `[zone, centerXFrac, centerYFrac, widthPx, heightPx]`. `frameWidth` /
 * `frameHeight` kandidat sama dengan `width` / `height` masukan, jadi tidak
 * ikut dikirim.
 */
object BigBitePure {

    /** Jumlah nilai tetap sebelum daftar excluded. */
    const val FIELD_COUNT = 11

    /** Panjang satu blok excluded. */
    const val EXCLUDED_STRIDE = 5

    @JvmStatic
    fun scan(
        bytesBase64: String,
        pixelStride: Int,
        rowStride: Int,
        width: Int,
        height: Int,
    ): DoubleArray {
        val bytes = Base64.getDecoder().decode(bytesBase64)
        val detector = BigBiteDetector()
        val best = detector.scan(ByteBuffer.wrap(bytes), pixelStride, rowStride, width, height)
        val excluded = detector.excludedSnapshot()
        val out = DoubleArray(FIELD_COUNT + EXCLUDED_STRIDE * excluded.size)
        if (best != null) {
            out[0] = 1.0
            out[1] = best.centerX.toDouble()
            out[2] = best.centerY.toDouble()
            out[3] = best.widthPx.toDouble()
            out[4] = best.heightPx.toDouble()
            out[5] = best.areaPx.toDouble()
            out[6] = best.medianHue.toDouble()
            out[7] = best.avgR.toDouble()
            out[8] = best.avgG.toDouble()
            out[9] = best.avgB.toDouble()
        }
        out[10] = excluded.size.toDouble()
        excluded.forEachIndexed { index, zone ->
            val base = FIELD_COUNT + index * EXCLUDED_STRIDE
            out[base] = zone.zone.toDouble()
            out[base + 1] = zone.centerXFrac.toDouble()
            out[base + 2] = zone.centerYFrac.toDouble()
            out[base + 3] = zone.widthPx.toDouble()
            out[base + 4] = zone.heightPx.toDouble()
        }
        return out
    }
}
