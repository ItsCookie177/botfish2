package com.fishbot.vision

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Mencari tombol lempar biru di frame yang sudah upright. Dipakai tombol
 * "Deteksi HUD" di overlay.
 */
object ButtonDetector {

    private const val HUE_MIN = 200f
    private const val HUE_MAX = 232f
    private const val SAT_MIN = 0.55f
    private const val VAL_MIN = 0.35f
    private const val MIN_DIAMETER_RATIO = 0.10f
    private const val MAX_DIAMETER_RATIO = 0.35f
    private const val ASPECT_MIN = 0.85f
    private const val ASPECT_MAX = 1.18f
    private const val EXTENT_MIN = 0.45f
    private const val MARGIN_RATIO = 0.08f
    private const val SEARCH_LEFT = 0.55f
    private const val SEARCH_TOP = 0.45f

    fun detect(frame: Frame): NormRect? {
        val w = frame.width
        val h = frame.height
        val mask = BooleanArray(w * h)
        val left = (w * SEARCH_LEFT).toInt()
        val top = (h * SEARCH_TOP).toInt()
        for (y in top until h) {
            for (x in left until w) {
                mask[y * w + x] = isButtonBlue(frame.pixel(x, y))
            }
        }
        close(mask, w, h, iterations = 2)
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

    private fun close(mask: BooleanArray, w: Int, h: Int, iterations: Int) {
        repeat(iterations) {
            val dilated = BooleanArray(mask.size)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val i = y * w + x
                    if (!mask[i]) continue
                    for (dy in -1..1) {
                        val yy = y + dy
                        if (yy !in 0 until h) continue
                        for (dx in -1..1) {
                            val xx = x + dx
                            if (xx in 0 until w) dilated[yy * w + xx] = true
                        }
                    }
                }
            }
            val eroded = BooleanArray(mask.size)
            for (y in 1 until h - 1) {
                for (x in 1 until w - 1) {
                    var all = true
                    for (dy in -1..1) {
                        for (dx in -1..1) {
                            if (!dilated[(y + dy) * w + (x + dx)]) {
                                all = false
                                break
                            }
                        }
                        if (!all) break
                    }
                    if (all) eroded[y * w + x] = true
                }
            }
            eroded.copyInto(mask)
        }
    }

    private fun isButtonBlue(argb: Int): Boolean {
        val r = (argb shr 16 and 0xFF) / 255f
        val g = (argb shr 8 and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val max = max(r, max(g, b))
        val min = min(r, min(g, b))
        val delta = max - min
        if (max < VAL_MIN || delta < 0.01f) return false
        val sat = delta / max
        if (sat < SAT_MIN) return false
        val hue = when (max) {
            r -> 60f * (((g - b) / delta) % 6f)
            g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        return hue in HUE_MIN..HUE_MAX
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
