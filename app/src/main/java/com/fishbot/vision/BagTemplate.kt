package com.fishbot.vision

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Grayscale template packed as [width][height] little-endian ints + 8-bit pixels. */
class BagTemplate private constructor(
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
        @Volatile private var cached: BagTemplate? = null
        @Volatile private var loaded = false

        fun load(): BagTemplate? {
            synchronized(this) {
                if (!loaded) {
                    cached = parse()
                    loaded = true
                }
                return cached
            }
        }

        private fun parse(): BagTemplate? = runCatching {
            val stream = BagTemplate::class.java.getResourceAsStream("/bag_template.gray")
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
                    (bytes[8 + it].toInt() and 0xFF) / 255f
                }
                BagTemplate(width, height, gray)
            }
        }.getOrNull()
    }
}

data class BagReading(
    val borderRatio: Float,
    val templateScore: Float,
) {
    fun isFull(calibration: Calibration): Boolean =
        borderRatio >= calibration.bagBorderMinRatio &&
            templateScore >= calibration.bagTemplateMinScore
}

/** Template match helper kept separate so Detector stays readable. */
internal object TemplateMatcher {

    fun bestScore(
        frame: Frame,
        template: BagTemplate,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ): Float {
        val roiWidth = right - left + 1
        val roiHeight = bottom - top + 1
        if (roiWidth < 8 || roiHeight < 6) return 0f
        val targetWidth = max(6, (roiWidth * 0.68f).roundToInt())
        val targetHeight = max(4, (roiHeight * 0.336f).roundToInt())
        if (targetWidth > roiWidth || targetHeight > roiHeight) return 0f

        val raw = template.resized(targetWidth, targetHeight)
        val mean = raw.average().toFloat()
        var variance = 0f
        for (v in raw) variance += (v - mean) * (v - mean)
        if (variance <= 1e-6f) return 0f
        val norm = sqrt(variance)
        val normalized = FloatArray(raw.size) { (raw[it] - mean) / norm }

        val startX = left + (roiWidth * 0.03f).toInt()
        val startY = top + (roiHeight * 0.45f).toInt()
        val endX = (right - targetWidth + 1).coerceAtLeast(startX)
        val endY = (bottom - targetHeight + 1).coerceAtLeast(startY)

        var best = 0f
        var sum = 0f
        var sumSq = 0f
        for (y in startY..endY) {
            for (x in startX..endX) {
                sum = 0f
                sumSq = 0f
                for (j in 0 until targetHeight) {
                    val row = (y + j) * frame.width
                    for (i in 0 until targetWidth) {
                        val v = luma(frame.argb[row + x + i])
                        sum += v
                        sumSq += v * v
                    }
                }
                val count = targetWidth * targetHeight
                val patchMean = sum / count
                val patchVar = sumSq - 2f * patchMean * sum + count * patchMean * patchMean
                if (patchVar <= 1e-4f) continue
                var dot = 0f
                for (j in 0 until targetHeight) {
                    val row = (y + j) * frame.width
                    val trow = j * targetWidth
                    for (i in 0 until targetWidth) {
                        val v = luma(frame.argb[row + x + i]) - patchMean
                        dot += v * normalized[trow + i]
                    }
                }
                val score = dot / sqrt(patchVar)
                if (score > best) best = score
            }
        }
        return best
    }

    fun luma(argb: Int): Float {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return 0.299f * r + 0.587f * g + 0.114f * b
    }
}
