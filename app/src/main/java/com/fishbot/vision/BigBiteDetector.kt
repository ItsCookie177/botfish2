package com.fishbot.vision

import com.fishbot.control.BigBiteTuning
import java.nio.ByteBuffer
import java.util.Arrays
import kotlin.math.cos
import kotlin.math.sin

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
 * Finds the big-fish button directly from the RGBA_8888 image buffer. Supports
 * the legacy orange fill and the newer pale-blue circular ring.
 */
class BigBiteDetector {
    private var gw = 0
    private var gh = 0
    private var mask = BooleanArray(0)
    private var tmp = BooleanArray(0)
    private var closed = BooleanArray(0)
    private var hue = IntArray(0)
    private var hueSamples = IntArray(0)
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
        val step = BigBiteTuning.SAMPLE_STEP
        val cols = (width + step - 1) / step
        val rows = (height + step - 1) / step
        ensureBuffers(cols, rows)

        var count = 0
        var gy = 0
        while (gy < rows) {
            val rowBase = gy * step * rowStride
            var gx = 0
            while (gx < cols) {
                val p = rowBase + gx * step * pixelStride
                val r = buffer.get(p).toInt() and 0xFF
                val g = buffer.get(p + 1).toInt() and 0xFF
                val b = buffer.get(p + 2).toInt() and 0xFF
                val d = r - b
                val minSat = (BigBiteTuning.MIN_SATURATION * 100).toInt() * r
                val maxSat = (BigBiteTuning.MAX_SATURATION * 100).toInt() * r
                val q = (g - b) * BigBiteTuning.HUE_Q_DEN
                val orange = r >= BigBiteTuning.MIN_RED && g >= b && d > 0 &&
                    d * 100 in minSat..maxSat &&
                    q in BigBiteTuning.MIN_HUE_Q_NUM * d..BigBiteTuning.MAX_HUE_Q_NUM * d
                val paleBlueRing = r >= BigBiteTuning.RING_MIN_RED &&
                    g >= BigBiteTuning.RING_MIN_GREEN && b >= BigBiteTuning.RING_MIN_BLUE &&
                    b - r >= BigBiteTuning.RING_MIN_BLUE_RED &&
                    g - r >= BigBiteTuning.RING_MIN_GREEN_RED
                val ok = orange || paleBlueRing
                val i = gy * cols + gx
                mask[i] = ok
                if (ok) {
                    hue[i] = if (orange) 60 * (g - b) / d else 100
                    count++
                }
                gx++
            }
            gy++
        }
        if (count == 0) return null

        var iteration = 0
        while (iteration < BigBiteTuning.CLOSE_ITERATIONS) {
            val src = if (iteration == 0) mask else closed
            dilate(src, tmp)
            erode(tmp, closed)
            iteration++
        }

        var best: BigBiteCandidate? = null
        var bestAspectError = Float.MAX_VALUE
        var bestArea = 0
        var i = 0
        while (i < closed.size) {
            if (!closed[i]) {
                i++
                continue
            }
            closed[i] = false
            var head = 0
            var tail = 0
            queue[tail++] = i
            var minGx = i % cols
            var maxGx = minGx
            var minGy = i / cols
            var maxGy = minGy
            var area = 0
            var sumR = 0
            var sumG = 0
            var sumB = 0
            var hueCount = 0
            while (head < tail) {
                val cell = queue[head++]
                val cx = cell % cols
                val cy = cell / cols
                if (cx < minGx) minGx = cx
                if (cx > maxGx) maxGx = cx
                if (cy < minGy) minGy = cy
                if (cy > maxGy) maxGy = cy
                area++
                hueSamples[hueCount++] = hue[cell]
                val p = cy * step * rowStride + cx * step * pixelStride
                sumR += buffer.get(p).toInt() and 0xFF
                sumG += buffer.get(p + 1).toInt() and 0xFF
                sumB += buffer.get(p + 2).toInt() and 0xFF
                if (cx > 0) enqueue(cell - 1, tail).also { tail = it }
                if (cx + 1 < cols) enqueue(cell + 1, tail).also { tail = it }
                if (cy > 0) enqueue(cell - cols, tail).also { tail = it }
                if (cy + 1 < rows) enqueue(cell + cols, tail).also { tail = it }
            }

            val widthPx = (maxGx - minGx + 1) * step
            val heightPx = (maxGy - minGy + 1) * step
            if (widthPx < height * BigBiteTuning.MIN_WIDTH_FRAC_OF_HEIGHT ||
                widthPx > height * BigBiteTuning.MAX_WIDTH_FRAC_OF_HEIGHT
            ) {
                i++
                continue
            }
            val aspect = widthPx.toFloat() / heightPx
            if (aspect < BigBiteTuning.MIN_ASPECT || aspect > BigBiteTuning.MAX_ASPECT) {
                i++
                continue
            }
            val bboxArea = (maxGx - minGx + 1) * (maxGy - minGy + 1)
            val extent = area.toFloat() / bboxArea
            Arrays.sort(hueSamples, 0, hueCount)
            val isPaleBlueRing = hueSamples[hueCount / 2] >= 100
            if (extent < if (isPaleBlueRing) BigBiteTuning.MIN_RING_EXTENT else BigBiteTuning.MIN_EXTENT) {
                i++
                continue
            }

            val medianHue = hueSamples[hueCount / 2]
            if (!isPaleBlueRing && medianHue > BigBiteTuning.MAX_MEDIAN_HUE) {
                i++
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
                i++
                continue
            }

            val templateScore = BigBiteTemplateMatcher.score(
                buffer = buffer,
                pixelStride = pixelStride,
                rowStride = rowStride,
                frameWidth = width,
                frameHeight = height,
                centerX = centerX,
                centerY = centerY,
                widthPx = widthPx,
                heightPx = heightPx,
            )
            if (isPaleBlueRing && !hasBlueRingFace(
                    buffer,
                    pixelStride,
                    rowStride,
                    centerX,
                    centerY,
                    widthPx,
                )
            ) {
                i++
                continue
            }
            val minTemplateScore = if (isPaleBlueRing) {
                BigBiteTuning.MIN_RING_TEMPLATE_SCORE
            } else {
                BigBiteTuning.MIN_TEMPLATE_SCORE
            }
            if (templateScore < minTemplateScore) {
                i++
                continue
            }

            val aspectError = kotlin.math.abs(1f - aspect)
            val areaPx = area * step * step
            if (aspectError < bestAspectError - 0.01f ||
                (kotlin.math.abs(aspectError - bestAspectError) <= 0.01f && areaPx > bestArea)
            ) {
                bestAspectError = aspectError
                bestArea = areaPx
                best = BigBiteCandidate(
                    centerX = centerX,
                    centerY = centerY,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    areaPx = areaPx,
                    medianHue = medianHue,
                    avgR = sumR / area,
                    avgG = sumG / area,
                    avgB = sumB / area,
                    frameWidth = width,
                    frameHeight = height,
                )
            }
            i++
        }
        return best
    }

    fun excludedSnapshot(): List<ExcludedBigBite> = excludedNow.toList()

    private fun hasBlueRingFace(
        buffer: ByteBuffer,
        pixelStride: Int,
        rowStride: Int,
        centerX: Float,
        centerY: Float,
        diameterPx: Int,
    ): Boolean {
        val outerRadius = diameterPx * 0.45f
        val faceRadius = diameterPx * 0.30f
        var outerBright = 0
        var contrast = 0f
        var sample = 0
        while (sample < BigBiteTuning.RING_SAMPLE_COUNT) {
            val angle = sample * (2f * Math.PI.toFloat() / BigBiteTuning.RING_SAMPLE_COUNT)
            val outer = lumaAt(
                buffer,
                pixelStride,
                rowStride,
                (centerX + cos(angle) * outerRadius).toInt(),
                (centerY + sin(angle) * outerRadius).toInt(),
            )
            val face = lumaAt(
                buffer,
                pixelStride,
                rowStride,
                (centerX + cos(angle) * faceRadius).toInt(),
                (centerY + sin(angle) * faceRadius).toInt(),
            )
            if (outer >= BigBiteTuning.RING_OUTER_LUMA_MIN) outerBright++
            contrast += outer - face
            sample++
        }
        return outerBright >= BigBiteTuning.RING_SAMPLE_COUNT * 2 / 3 &&
            contrast / BigBiteTuning.RING_SAMPLE_COUNT >= BigBiteTuning.RING_CONTRAST_MIN
    }

    private fun lumaAt(buffer: ByteBuffer, pixelStride: Int, rowStride: Int, x: Int, y: Int): Float {
        if (x < 0 || y < 0) return 0f
        val p = y * rowStride + x * pixelStride
        if (p < 0 || p + 2 >= buffer.limit()) return 0f
        val r = buffer.get(p).toInt() and 0xFF
        val g = buffer.get(p + 1).toInt() and 0xFF
        val b = buffer.get(p + 2).toInt() and 0xFF
        return 0.299f * r + 0.587f * g + 0.114f * b
    }

    private fun enqueue(cell: Int, tail: Int): Int {
        if (closed[cell]) {
            closed[cell] = false
            queue[tail] = cell
            return tail + 1
        }
        return tail
    }

    private fun ensureBuffers(cols: Int, rows: Int) {
        val size = cols * rows
        if (cols == gw && rows == gh && size == mask.size) return
        gw = cols
        gh = rows
        mask = BooleanArray(size)
        tmp = BooleanArray(size)
        closed = BooleanArray(size)
        hue = IntArray(size)
        hueSamples = IntArray(size)
        queue = IntArray(size)
    }

    private fun dilate(src: BooleanArray, dst: BooleanArray) {
        var y = 0
        while (y < gh) {
            var x = 0
            while (x < gw) {
                var any = false
                var dy = -1
                while (dy <= 1 && !any) {
                    val yy = y + dy
                    if (yy in 0 until gh) {
                        var dx = -1
                        while (dx <= 1) {
                            val xx = x + dx
                            if (xx in 0 until gw && src[yy * gw + xx]) {
                                any = true
                                break
                            }
                            dx++
                        }
                    }
                    dy++
                }
                dst[y * gw + x] = any
                x++
            }
            y++
        }
    }

    private fun erode(src: BooleanArray, dst: BooleanArray) {
        var y = 0
        while (y < gh) {
            var x = 0
            while (x < gw) {
                var all = true
                var dy = -1
                while (dy <= 1 && all) {
                    val yy = y + dy
                    if (yy !in 0 until gh) {
                        all = false
                    } else {
                        var dx = -1
                        while (dx <= 1) {
                            val xx = x + dx
                            if (xx !in 0 until gw || !src[yy * gw + xx]) {
                                all = false
                                break
                            }
                            dx++
                        }
                    }
                    dy++
                }
                dst[y * gw + x] = all
                x++
            }
            y++
        }
    }
}
