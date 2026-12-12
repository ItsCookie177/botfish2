package com.fishbot.vision

import com.fishbot.control.CastTuning
import java.nio.ByteBuffer

/**
 * Fill ratio of the vertical casting power bar, read directly from an
 * ImageReader plane. Frames are RGBA_8888 with a possible row padding; the ROI
 * is sampled in a few centre columns and scanned from the bottom up.
 */
object CastBarReader {

    fun read(
        buffer: ByteBuffer,
        pixelStride: Int,
        rowStride: Int,
        roi: PixelRect,
        fullRows: Float,
        columns: Int = CastTuning.SAMPLE_COLUMNS,
    ): Float? {
        val stride = if (pixelStride > 0) pixelStride else 4
        return readRatio(roi, fullRows, columns) { x, y ->
            val index = y * rowStride + x * stride
            val r = buffer.get(index).toInt() and 0xFF
            val g = buffer.get(index + 1).toInt() and 0xFF
            val b = buffer.get(index + 2).toInt() and 0xFF
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    fun readFromPixels(
        pixels: IntArray,
        width: Int,
        height: Int,
        roi: PixelRect,
        fullRows: Float,
        columns: Int = CastTuning.SAMPLE_COLUMNS,
    ): Float? = readRatio(roi, fullRows, columns) { x, y ->
        pixels[y * width + x]
    }

    fun isFilled(argb: Int): Boolean {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val leading = if (r > g) r else g
        return leading - b > CastTuning.MIN_COLOR_LEAD && leading > CastTuning.MIN_BRIGHTNESS
    }

    private inline fun readRatio(
        roi: PixelRect,
        fullRows: Float,
        columns: Int,
        pixel: (Int, Int) -> Int,
    ): Float? {
        val cols = columns.coerceAtLeast(1)
        val xs = IntArray(cols) { i ->
            (roi.left + (i + 0.5f) * roi.width / cols).toInt()
                .coerceIn(roi.left, roi.right)
        }
        var filled = 0
        for (y in roi.bottom downTo roi.top) {
            var hit = false
            for (x in xs) {
                if (isFilled(pixel(x, y))) {
                    hit = true
                    break
                }
            }
            if (hit) filled++ else if (filled > 0) break
        }
        if (filled < CastTuning.MIN_FILLED_ROWS) return null
        return (filled / fullRows.coerceAtLeast(1f)).coerceIn(0f, 1f)
    }
}
