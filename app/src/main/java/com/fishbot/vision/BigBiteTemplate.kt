package com.fishbot.vision

import com.fishbot.control.BigBiteTuning
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Grayscale fish icon packed as [width][height] little-endian ints + 8-bit pixels. */
internal class BigBiteTemplate private constructor(
    val width: Int,
    val height: Int,
    val gray: FloatArray,
) {
    fun resized(targetWidth: Int, targetHeight: Int): FloatArray {
        if (targetWidth == width && targetHeight == height) return gray
        val out = FloatArray(targetWidth * targetHeight)
        for (y in 0 until targetHeight) {
            val sy = (y + 0.5f) * height / targetHeight - 0.5f
            val y0 = sy.toInt().coerceIn(0, height - 1)
            val y1 = (y0 + 1).coerceAtMost(height - 1)
            val fy = (sy - y0).coerceIn(0f, 1f)
            for (x in 0 until targetWidth) {
                val sx = (x + 0.5f) * width / targetWidth - 0.5f
                val x0 = sx.toInt().coerceIn(0, width - 1)
                val x1 = (x0 + 1).coerceAtMost(width - 1)
                val fx = (sx - x0).coerceIn(0f, 1f)
                val top = gray[y0 * width + x0] * (1 - fx) + gray[y0 * width + x1] * fx
                val bottom = gray[y1 * width + x0] * (1 - fx) + gray[y1 * width + x1] * fx
                out[y * targetWidth + x] = top * (1 - fy) + bottom * fy
            }
        }
        return out
    }

    companion object {
        private const val RESOURCE = "/big_bite_fish.gray"

        @Volatile private var cached: BigBiteTemplate? = null
        @Volatile private var loaded = false

        fun load(): BigBiteTemplate? {
            synchronized(this) {
                if (!loaded) {
                    cached = parse()
                    loaded = true
                }
                return cached
            }
        }

        private fun parse(): BigBiteTemplate? = runCatching {
            val stream = BigBiteTemplate::class.java.getResourceAsStream(RESOURCE)
                ?: return@runCatching null
            stream.use { input ->
                val bytes = input.readBytes()
                if (bytes.size < 8) return@runCatching null
                val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                val width = buffer.int
                val height = buffer.int
                if (width <= 0 || height <= 0 || bytes.size < 8 + width * height) {
                    return@runCatching null
                }
                val gray = FloatArray(width * height) {
                    (bytes[8 + it].toInt() and 0xFF).toFloat()
                }
                BigBiteTemplate(width, height, gray)
            }
        }.getOrNull()
    }
}

/** Normalized cross-correlation of the fish icon inside a candidate button bbox. */
internal object BigBiteTemplateMatcher {

    fun score(
        buffer: ByteBuffer,
        pixelStride: Int,
        rowStride: Int,
        frameWidth: Int,
        frameHeight: Int,
        centerX: Float,
        centerY: Float,
        widthPx: Int,
        heightPx: Int,
    ): Float {
        val template = BigBiteTemplate.load() ?: return 0f
        val targetWidth = max(
            8,
            (widthPx * BigBiteTuning.FISH_TEMPLATE_WIDTH_FRAC).roundToInt(),
        )
        val targetHeight = max(
            6,
            (heightPx * BigBiteTuning.FISH_TEMPLATE_HEIGHT_FRAC).roundToInt(),
        )
        if (targetWidth > frameWidth || targetHeight > frameHeight) return 0f
        val sampleStep =
            if (targetWidth >= BigBiteTuning.TEMPLATE_SAMPLE_MIN_WIDTH) 2 else 1
        val xs = IntArray((targetWidth + sampleStep - 1) / sampleStep) { it * sampleStep }
        val ys = IntArray((targetHeight + sampleStep - 1) / sampleStep) { it * sampleStep }
        val count = xs.size * ys.size
        if (count < 8) return 0f

        val scaled = template.resized(targetWidth, targetHeight)
        val templateValues = FloatArray(count)
        var templateSum = 0f
        var index = 0
        for (y in ys) {
            for (x in xs) {
                val value = scaled[y * targetWidth + x]
                templateValues[index++] = value
                templateSum += value
            }
        }
        val templateMean = templateSum / count
        var templateVariance = 0f
        for (value in templateValues) {
            val delta = value - templateMean
            templateVariance += delta * delta
        }
        if (templateVariance <= 1e-6f) return 0f
        val templateNorm = sqrt(templateVariance)
        for (i in templateValues.indices) {
            templateValues[i] = (templateValues[i] - templateMean) / templateNorm
        }

        val patch = FloatArray(count)
        val searchRadius = max(
            2,
            (widthPx * BigBiteTuning.TEMPLATE_SEARCH_FRAC).roundToInt(),
        )
        val baseX = (centerX - targetWidth / 2f).roundToInt()
        val baseY = (centerY - targetHeight / 2f).roundToInt()
        var best = -2f
        var oy = -searchRadius
        while (oy <= searchRadius) {
            var ox = -searchRadius
            while (ox <= searchRadius) {
                val x0 = baseX + ox
                val y0 = baseY + oy
                if (x0 >= 0 && y0 >= 0 &&
                    x0 + targetWidth <= frameWidth && y0 + targetHeight <= frameHeight
                ) {
                    var p = 0
                    var patchSum = 0f
                    for (y in ys) {
                        val row = (y0 + y) * rowStride
                        for (x in xs) {
                            val pos = row + (x0 + x) * pixelStride
                            val r = buffer.get(pos).toInt() and 0xFF
                            val g = buffer.get(pos + 1).toInt() and 0xFF
                            val b = buffer.get(pos + 2).toInt() and 0xFF
                            val luma = 0.299f * r + 0.587f * g + 0.114f * b
                            patch[p++] = luma
                            patchSum += luma
                        }
                    }
                    val patchMean = patchSum / count
                    var patchVariance = 0f
                    var dot = 0f
                    for (k in 0 until count) {
                        val delta = patch[k] - patchMean
                        patchVariance += delta * delta
                        dot += delta * templateValues[k]
                    }
                    if (patchVariance > 1e-4f) {
                        val current = dot / sqrt(patchVariance)
                        if (current > best) best = current
                    }
                }
                ox++
            }
            oy++
        }
        return best
    }
}
