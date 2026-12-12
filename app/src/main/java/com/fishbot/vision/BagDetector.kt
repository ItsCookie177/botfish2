package com.fishbot.vision

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Mencari tombol tas (kotak krem di hotbar kanan) di frame yang sudah upright.
 * Dipakai tombol "Deteksi HUD Tas" di overlay, analog dengan [ButtonDetector].
 */
object BagDetector {

    private const val SEARCH_LEFT = 0.5f
    private const val SEARCH_TOP = 0.72f
    private const val MIN_DIAMETER_RATIO = 0.06f
    private const val MAX_DIAMETER_RATIO = 0.22f
    private const val ASPECT_MIN = 0.7f
    private const val ASPECT_MAX = 1.4f
    private const val EXTENT_MIN = 0.4f
    private const val MARGIN_RATIO = 0.08f

    fun detect(frame: Frame): NormRect? {
        val w = frame.width
        val h = frame.height
        val left = (w * SEARCH_LEFT).toInt()
        val top = (h * SEARCH_TOP).toInt()
        val mask = BooleanArray(w * h)
        for (y in top until h) {
            for (x in left until w) {
                mask[y * w + x] = isCream(frame.pixel(x, y))
            }
        }
        val minDiameter = h * MIN_DIAMETER_RATIO
        val maxDiameter = h * MAX_DIAMETER_RATIO

        var best: Component? = null
        var bestScore = 0f
        val seen = BooleanArray(w * h)
        val stack = IntArray(w * h)
        for (i in mask.indices) {
            if (!mask[i] || seen[i]) continue
            var size = 0
            var minX = w
            var minY = h
            var maxX = 0
            var maxY = 0
            stack[0] = i
            var count = 1
            seen[i] = true
            while (count > 0) {
                val index = stack[--count]
                val x = index % w
                val y = index / w
                size++
                if (x < minX) minX = x
                if (y < minY) minY = y
                if (x > maxX) maxX = x
                if (y > maxY) maxY = y
                if (x > 0 && mask[index - 1] && !seen[index - 1]) {
                    seen[index - 1] = true
                    stack[count++] = index - 1
                }
                if (x < w - 1 && mask[index + 1] && !seen[index + 1]) {
                    seen[index + 1] = true
                    stack[count++] = index + 1
                }
                if (y > 0 && mask[index - w] && !seen[index - w]) {
                    seen[index - w] = true
                    stack[count++] = index - w
                }
                if (y < h - 1 && mask[index + w] && !seen[index + w]) {
                    seen[index + w] = true
                    stack[count++] = index + w
                }
            }
            val cw = maxX - minX + 1
            val ch = maxY - minY + 1
            val diameter = max(cw, ch).toFloat()
            val aspect = cw.toFloat() / ch.toFloat()
            val extent = size.toFloat() / (cw * ch).toFloat()
            if (diameter < minDiameter || diameter > maxDiameter) continue
            if (aspect < ASPECT_MIN || aspect > ASPECT_MAX) continue
            if (extent < EXTENT_MIN) continue
            val roundness = 1f - abs(1f - aspect)
            val score = extent * roundness * sqrt(size.toFloat())
            if (score > bestScore) {
                bestScore = score
                best = Component(minX, minY, maxX, maxY)
            }
        }
        val component = best ?: return null
        val marginX = component.width * MARGIN_RATIO
        val marginY = component.height * MARGIN_RATIO
        return NormRect(
            left = ((component.left - marginX) / w).coerceIn(0f, 1f),
            top = ((component.top - marginY) / h).coerceIn(0f, 1f),
            right = ((component.right + marginX) / w).coerceIn(0f, 1f),
            bottom = ((component.bottom + marginY) / h).coerceIn(0f, 1f),
        )
    }

    private fun isCream(argb: Int): Boolean {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return r > 235 && g > 228 && b > 200 && b < 245 && abs(r - g) < 20
    }

    private data class Component(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
    ) {
        val width: Float get() = right - left + 1f
        val height: Float get() = bottom - top + 1f
    }
}
