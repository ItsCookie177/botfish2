package com.fishbot.vision

import com.fishbot.control.BigBiteTuning
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class BigBiteCandidate(
    val centerX: Float,
    val centerY: Float,
    val widthPx: Int,
    val heightPx: Int,
    val areaPx: Int,
    val medianHue: Int,
    val avgR: Int,
    val avgG: Int,
    val avgB: Int,
    val frameWidth: Int,
    val frameHeight: Int,
) {
    val centerXFrac: Float get() = centerX / frameWidth
    val centerYFrac: Float get() = centerY / frameHeight
    val widthFraction: Float get() = widthPx.toFloat() / frameWidth
}

data class ExcludedBigBite(
    val zone: Int,
    val centerXFrac: Float,
    val centerYFrac: Float,
    val widthPx: Int,
    val heightPx: Int,
)

/**
 * Finds the navy diamond big-fish button directly from the RGBA_8888 buffer.
 *
 * Deteksi tidak memakai template ikan: blob biru dongker di-downscale, lubang
 * ikan diisi (flood-fill dari luar bbox) supaya bentuk belah ketupat utuh
 * (~50% bounding box), lalu keempat sisi miring divalidasi punya bingkai emas.
 * Semua ukuran/toleransi relatif terhadap tinggi frame.
 */
class BigBiteDetector {
    private var gw = 0
    private var gh = 0
    private var mask = BooleanArray(0)
    private var mark = IntArray(0)
    private var markGen = 0
    private var queue = IntArray(0)
    private val excludedNow = ArrayList<ExcludedBigBite>(4)

    fun scan(
        buffer: ByteBuffer,
        pixelStride: Int,
        rowStride: Int,
        width: Int,
        height: Int,
    ): BigBiteCandidate? {
        excludedNow.clear()
        if (width <= 0 || height <= 0 || pixelStride <= 0 || rowStride <= 0) return null
        val step = BigBiteTuning.SAMPLE_STEP
        val cols = (width + step - 1) / step
        val rows = (height + step - 1) / step
        ensureBuffers(cols, rows)

        var count = 0
        var gy = 0
        while (gy < rows) {
            val y = gy * step
            val rowBase = y * rowStride
            var gx = 0
            while (gx < cols) {
                val p = rowBase + gx * step * pixelStride
                val r = buffer.get(p).toInt() and 0xFF
                val g = buffer.get(p + 1).toInt() and 0xFF
                val b = buffer.get(p + 2).toInt() and 0xFF
                val ok = isNavy(r, g, b)
                val i = gy * cols + gx
                mask[i] = ok
                if (ok) count++
                gx++
            }
            gy++
        }
        if (count == 0) return null

        val minSize = height * BigBiteTuning.MIN_DIAMOND_FRAC_OF_HEIGHT
        val maxSize = height * BigBiteTuning.MAX_DIAMOND_FRAC_OF_HEIGHT
        var best: BigBiteCandidate? = null
        var bestAspectError = Float.MAX_VALUE
        var bestArea = 0

        var scanGy = 0
        while (scanGy < rows) {
            var gx = 0
            while (gx < cols) {
                val start = scanGy * cols + gx
                if (!mask[start]) {
                    gx++
                    continue
                }
                // BFS komponen biru dongker; mask dipakai sebagai visited.
                mask[start] = false
                var head = 0
                var tail = 0
                queue[tail++] = start
                var minGx = gx
                var maxGx = gx
                var minGy = scanGy
                var maxGy = scanGy
                var area = 0
                var sumR = 0
                var sumG = 0
                var sumB = 0
                while (head < tail) {
                    val cell = queue[head++]
                    val cx = cell % cols
                    val cy = cell / cols
                    if (cx < minGx) minGx = cx
                    if (cx > maxGx) maxGx = cx
                    if (cy < minGy) minGy = cy
                    if (cy > maxGy) maxGy = cy
                    area++
                    val p = cy * step * rowStride + cx * step * pixelStride
                    sumR += buffer.get(p).toInt() and 0xFF
                    sumG += buffer.get(p + 1).toInt() and 0xFF
                    sumB += buffer.get(p + 2).toInt() and 0xFF
                    if (cx > 0) {
                        val n = cell - 1
                        if (mask[n]) {
                            mask[n] = false
                            queue[tail++] = n
                        }
                    }
                    if (cx + 1 < cols) {
                        val n = cell + 1
                        if (mask[n]) {
                            mask[n] = false
                            queue[tail++] = n
                        }
                    }
                    if (cy > 0) {
                        val n = cell - cols
                        if (mask[n]) {
                            mask[n] = false
                            queue[tail++] = n
                        }
                    }
                    if (cy + 1 < rows) {
                        val n = cell + cols
                        if (mask[n]) {
                            mask[n] = false
                            queue[tail++] = n
                        }
                    }
                }

                val widthPx = (maxGx - minGx + 1) * step
                val heightPx = (maxGy - minGy + 1) * step
                if (widthPx < minSize || widthPx > maxSize ||
                    heightPx < minSize || heightPx > maxSize
                ) {
                    gx++
                    continue
                }
                val aspect = widthPx.toFloat() / heightPx
                if (aspect < BigBiteTuning.MIN_ASPECT || aspect > BigBiteTuning.MAX_ASPECT) {
                    gx++
                    continue
                }

                // Tutup lubang (ikan/aksen) dengan flood-fill dari tepi bbox,
                // supaya extent dihitung dari belah ketupat utuh (~0.5).
                markGen += 2
                if (markGen > Int.MAX_VALUE - 4) {
                    mark.fill(0)
                    markGen = 2
                }
                val compStamp = markGen
                val outStamp = markGen + 1
                var k = 0
                while (k < tail) {
                    mark[queue[k]] = compStamp
                    k++
                }
                var outHead = 0
                var outTail = 0
                var x = minGx
                while (x <= maxGx) {
                    val top = minGy * cols + x
                    if (mark[top] != compStamp && mark[top] != outStamp) {
                        mark[top] = outStamp
                        queue[outTail++] = top
                    }
                    val bottom = maxGy * cols + x
                    if (mark[bottom] != compStamp && mark[bottom] != outStamp) {
                        mark[bottom] = outStamp
                        queue[outTail++] = bottom
                    }
                    x++
                }
                var y = minGy
                while (y <= maxGy) {
                    val left = y * cols + minGx
                    if (mark[left] != compStamp && mark[left] != outStamp) {
                        mark[left] = outStamp
                        queue[outTail++] = left
                    }
                    val right = y * cols + maxGx
                    if (mark[right] != compStamp && mark[right] != outStamp) {
                        mark[right] = outStamp
                        queue[outTail++] = right
                    }
                    y++
                }
                while (outHead < outTail) {
                    val cell = queue[outHead++]
                    val cx = cell % cols
                    val cy = cell / cols
                    if (cx > minGx) {
                        val n = cell - 1
                        if (mark[n] != compStamp && mark[n] != outStamp) {
                            mark[n] = outStamp
                            queue[outTail++] = n
                        }
                    }
                    if (cx < maxGx) {
                        val n = cell + 1
                        if (mark[n] != compStamp && mark[n] != outStamp) {
                            mark[n] = outStamp
                            queue[outTail++] = n
                        }
                    }
                    if (cy > minGy) {
                        val n = cell - cols
                        if (mark[n] != compStamp && mark[n] != outStamp) {
                            mark[n] = outStamp
                            queue[outTail++] = n
                        }
                    }
                    if (cy < maxGy) {
                        val n = cell + cols
                        if (mark[n] != compStamp && mark[n] != outStamp) {
                            mark[n] = outStamp
                            queue[outTail++] = n
                        }
                    }
                }

                val bboxCells = (maxGx - minGx + 1) * (maxGy - minGy + 1)
                val filledCells = bboxCells - outTail
                val extent = filledCells.toFloat() / bboxCells
                if (extent < BigBiteTuning.MIN_DIAMOND_EXTENT ||
                    extent > BigBiteTuning.MAX_DIAMOND_EXTENT
                ) {
                    gx++
                    continue
                }

                val centerX = minGx * step + widthPx / 2f
                val centerY = minGy * step + heightPx / 2f
                val zone = BigBiteTuning.zoneAt(centerX / width, centerY / height)
                if (zone != 0) {
                    if (excludedNow.size < 16) {
                        excludedNow.add(
                            ExcludedBigBite(
                                zone = zone,
                                centerXFrac = centerX / width,
                                centerYFrac = centerY / height,
                                widthPx = widthPx,
                                heightPx = heightPx,
                            ),
                        )
                    }
                    gx++
                    continue
                }

                if (!hasGoldFrame(
                        buffer = buffer,
                        pixelStride = pixelStride,
                        rowStride = rowStride,
                        width = width,
                        height = height,
                        centerX = centerX,
                        centerY = centerY,
                        widthPx = widthPx,
                        heightPx = heightPx,
                    )
                ) {
                    gx++
                    continue
                }

                val aspectError = abs(1f - aspect)
                val areaPx = filledCells * step * step
                if (aspectError < bestAspectError - 0.01f ||
                    (abs(aspectError - bestAspectError) <= 0.01f && areaPx > bestArea)
                ) {
                    bestAspectError = aspectError
                    bestArea = areaPx
                    val avgR = sumR / area
                    val avgG = sumG / area
                    val avgB = sumB / area
                    best = BigBiteCandidate(
                        centerX = centerX,
                        centerY = centerY,
                        widthPx = widthPx,
                        heightPx = heightPx,
                        areaPx = areaPx,
                        medianHue = blueHue(avgR, avgG, avgB),
                        avgR = avgR,
                        avgG = avgG,
                        avgB = avgB,
                        frameWidth = width,
                        frameHeight = height,
                    )
                }
                gx++
            }
            scanGy++
        }
        return best
    }

    fun excludedSnapshot(): List<ExcludedBigBite> = excludedNow.toList()

    private fun ensureBuffers(cols: Int, rows: Int) {
        val size = cols * rows
        if (cols == gw && rows == gh && size == mask.size) return
        gw = cols
        gh = rows
        mask = BooleanArray(size)
        mark = IntArray(size)
        queue = IntArray(size)
        markGen = 0
    }

    private fun isNavy(r: Int, g: Int, b: Int): Boolean =
        r <= BigBiteTuning.NAVY_MAX_R &&
            g <= BigBiteTuning.NAVY_MAX_G &&
            b in BigBiteTuning.NAVY_MIN_B..BigBiteTuning.NAVY_MAX_B &&
            b - r >= BigBiteTuning.NAVY_MIN_B_MINUS_R &&
            b - g >= BigBiteTuning.NAVY_MIN_B_MINUS_G

    private fun isGold(r: Int, g: Int, b: Int): Boolean =
        r >= BigBiteTuning.GOLD_MIN_R &&
            g in BigBiteTuning.GOLD_MIN_G..BigBiteTuning.GOLD_MAX_G &&
            b in BigBiteTuning.GOLD_MIN_B..BigBiteTuning.GOLD_MAX_B &&
            r - g >= BigBiteTuning.GOLD_MIN_R_MINUS_G &&
            g - b >= BigBiteTuning.GOLD_MIN_G_MINUS_B &&
            r - b >= BigBiteTuning.GOLD_MIN_R_MINUS_B

    private fun hasGoldFrame(
        buffer: ByteBuffer,
        pixelStride: Int,
        rowStride: Int,
        width: Int,
        height: Int,
        centerX: Float,
        centerY: Float,
        widthPx: Int,
        heightPx: Int,
    ): Boolean {
        val rx = widthPx * 0.5f
        val ry = heightPx * 0.5f
        val minR = kotlin.math.min(rx, ry)
        if (minR < 4f) return false
        val maxOut = max(4, (BigBiteTuning.GOLD_MAX_OUT_FRAC * minR).toInt())
        val inward = max(2, (BigBiteTuning.GOLD_INWARD_FRAC * minR).toInt())
        val ts = BigBiteTuning.GOLD_SAMPLE_T
        for (side in 0 until 4) {
            val sx = if (side == 0 || side == 1) 1 else -1
            val sy = if (side == 0 || side == 3) -1 else 1
            var hits = 0
            var ti = 0
            while (ti < ts.size) {
                val t = ts[ti]
                val denom = max(1f, sqrt((t * rx) * (t * rx) + ((1f - t) * ry) * ((1f - t) * ry)))
                var found = false
                var ni = -inward
                while (ni <= maxOut && !found) {
                    val n = 1f + ni / denom
                    val x = (centerX + sx * t * rx * n).roundToInt()
                    val y = (centerY + sy * (1f - t) * ry * n).roundToInt()
                    if (x in 0 until width && y in 0 until height) {
                        val p = y * rowStride + x * pixelStride
                        val r = buffer.get(p).toInt() and 0xFF
                        val g = buffer.get(p + 1).toInt() and 0xFF
                        val b = buffer.get(p + 2).toInt() and 0xFF
                        if (isGold(r, g, b)) found = true
                    }
                    ni++
                }
                if (found) hits++
                ti++
            }
            if (hits < BigBiteTuning.GOLD_MIN_SIDE_HITS) return false
        }
        return true
    }

    private fun blueHue(r: Int, g: Int, b: Int): Int {
        val maxC = max(r, max(g, b))
        val minC = kotlin.math.min(r, kotlin.math.min(g, b))
        val delta = maxC - minC
        if (delta <= 0) return 0
        val h = when (maxC) {
            r -> 60f * (((g - b).toFloat() / delta) % 6f)
            g -> 60f * (((b - r).toFloat() / delta) + 2f)
            else -> 60f * (((r - g).toFloat() / delta) + 4f)
        }
        return ((h % 360f + 360f) % 360f).toInt()
    }
}
