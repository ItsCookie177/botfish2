package com.fishbot.vision

import com.fishbot.control.BigBiteTuning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.util.zip.GZIPInputStream
import kotlin.math.roundToInt
import kotlin.math.sqrt

class BigBiteDetectorTest {
    private val detector = BigBiteDetector()

    @Test
    fun findsButtonInReferenceScreenshot() {
        val (buffer, w, h) = load("BIGBITE_BUTTON.argb.gz")
        val found = detector.scan(buffer, 4, w * 4, w, h)
        assertNotNull(found)
        found!!
        assertEquals(918f, found.centerX, 14f)
        assertEquals(337f, found.centerY, 14f)
        assertTrue(found.widthPx.toFloat() / h in 0.11f..0.21f)
        assertTrue(found.medianHue in 10..16)
        assertEquals(0, BigBiteTuning.zoneAt(found.centerXFrac, found.centerYFrac))
    }

    @Test
    fun findsNewBlueCircularButtonInReferenceScreenshot() {
        val (buffer, w, h) = load("BIGBITE_NEW_BLUE.argb.gz")
        val found = detector.scan(buffer, 4, w * 4, w, h)
        assertNotNull(found)
        found!!
        assertEquals(750f, found.centerX, 18f)
        assertEquals(224f, found.centerY, 18f)
        assertTrue(found.widthPx.toFloat() / h in 0.11f..0.21f)
    }

    @Test
    fun normalScreenshotHasNoBigBite() {
        val (buffer, w, h) = load("BIGBITE_NORMAL.argb.gz")
        assertNull(detector.scan(buffer, 4, w * 4, w, h))
    }

    @Test
    fun normalGameplayAndLepasHudAreNotBigBite() {
        // Frame nyata non-big-bite: tombol "Lepas"/lempar, waiting, cast, bite.
        for (name in listOf(
            "HUD_LEMPAR.argb.gz",
            "WAITING.argb.gz",
            "CASTING.argb.gz",
            "BITE.argb.gz",
        )) {
            val (buffer, w, h) = load(name)
            assertNull(name, detector.scan(buffer, 4, w * 4, w, h))
        }
    }

    @Test
    fun centerIsResolutionIndependent() {
        val small = scanSynthetic(1600, 720, 0.55f, 0.60f, 12f, 1f)
        val large = scanSynthetic(2400, 1080, 0.55f, 0.60f, 12f, 1f)
        assertNotNull(small)
        assertNotNull(large)
        assertEquals(small!!.centerXFrac, large!!.centerXFrac, 0.01f)
        assertEquals(small.centerYFrac, large.centerYFrac, 0.01f)
    }

    @Test
    fun findsButtonAtCaptureResolution() {
        val (buffer, w, h) = load("BIGBITE_BUTTON.argb.gz")
        val source = buffer.duplicate()
        val smallWidth = w / 2
        val smallHeight = h / 2
        val pixels = IntArray(smallWidth * smallHeight)
        for (y in 0 until smallHeight) {
            for (x in 0 until smallWidth) {
                var r = 0
                var g = 0
                var b = 0
                for (dy in 0..1) {
                    for (dx in 0..1) {
                        val p = ((y * 2 + dy) * w + (x * 2 + dx)) * 4
                        r += source.get(p).toInt() and 0xFF
                        g += source.get(p + 1).toInt() and 0xFF
                        b += source.get(p + 2).toInt() and 0xFF
                    }
                }
                pixels[y * smallWidth + x] =
                    (0xFF shl 24) or ((r / 4) shl 16) or ((g / 4) shl 8) or (b / 4)
            }
        }
        val found = detector.scan(intBuffer(pixels), 4, smallWidth * 4, smallWidth, smallHeight)
        assertNotNull(found)
        found!!
        assertEquals(460f, found.centerX, 8f)
        assertEquals(172f, found.centerY, 8f)
    }

    @Test
    fun orangeBlobWithoutFishIconIsRejected() {
        assertNull(scanSynthetic(1600, 720, 0.55f, 0.60f, 12f, 1f, withFish = false))
    }

    @Test
    fun allExclusionZoneCentersAreRejected() {
        BigBiteTuning.EXCLUSION_ZONES.forEachIndexed { index, zone ->
            val cx = (zone.left + zone.right) / 2f
            val cy = (zone.top + zone.bottom) / 2f
            assertEquals(index + 1, BigBiteTuning.zoneAt(cx, cy))
            val found = scanSynthetic(1600, 720, cx, cy, 12f, 1f)
            assertNull("zone ${index + 1} must not be tapped", found)
        }
    }

    @Test
    fun centerOutsideZoneCanStillOverlapZoneEdge() {
        val x = 0.300f
        val y = 0.400f
        val radius = BigBiteTuning.TAP_JITTER_FRACTION * 0.16f
        assertEquals(2, BigBiteTuning.zoneAt(x - radius, y))
        val found = scanSynthetic(1600, 720, x, y, 12f, 1f)
        assertNotNull(found)
    }

    @Test
    fun wrongHueIsRejected() {
        assertNull(scanSynthetic(1600, 720, 0.55f, 0.60f, 31f, 1f))
    }

    @Test
    fun wrongSizeIsRejected() {
        assertNull(scanSynthetic(1600, 720, 0.55f, 0.60f, 12f, 0.5f))
        assertNull(scanSynthetic(1600, 720, 0.55f, 0.60f, 12f, 1.5f))
    }

    @Test
    fun exclusionUnionIsAbout47Percent() {
        var hit = 0
        val steps = 400
        for (y in 0 until steps) {
            for (x in 0 until steps) {
                if (BigBiteTuning.zoneAt(x / steps.toFloat(), y / steps.toFloat()) != 0) hit++
            }
        }
        val ratio = hit.toFloat() / (steps * steps)
        assertEquals(0.4727f, ratio, 0.01f)
    }

    private fun scanSynthetic(
        w: Int,
        h: Int,
        cx: Float,
        cy: Float,
        hue: Float,
        sizeScale: Float,
        withFish: Boolean = true,
    ): BigBiteCandidate? {
        val pixels = IntArray(w * h) { 0xFF0C1824.toInt() }
        val radius = h * 0.08f * sizeScale
        val (r, g, b) = hsv(hue, 0.57f, 0.94f)
        val color = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        val centerX = cx * w
        val centerY = cy * h
        for (y in 0 until h) {
            for (x in 0 until w) {
                val dx = x - centerX
                val dy = y - centerY
                if (sqrt(dx * dx + dy * dy) <= radius) pixels[y * w + x] = color
            }
        }
        if (withFish) paintFish(pixels, w, h, centerX, centerY, radius)
        return detector.scan(intBuffer(pixels), 4, w * 4, w, h)
    }

    private fun paintFish(pixels: IntArray, w: Int, h: Int, cx: Float, cy: Float, radius: Float) {
        val (templateWidth, templateHeight, gray) = template()
        val diameter = radius * 2f
        val targetWidth = maxOf(
            8,
            (diameter * BigBiteTuning.FISH_TEMPLATE_WIDTH_FRAC).roundToInt(),
        )
        val targetHeight = maxOf(
            6,
            (diameter * BigBiteTuning.FISH_TEMPLATE_HEIGHT_FRAC).roundToInt(),
        )
        val left = (cx - targetWidth / 2f).roundToInt()
        val top = (cy - targetHeight / 2f).roundToInt()
        for (y in 0 until targetHeight) {
            val sy = (y + 0.5f) * templateHeight / targetHeight - 0.5f
            val y0 = sy.toInt().coerceIn(0, templateHeight - 1)
            val y1 = (y0 + 1).coerceAtMost(templateHeight - 1)
            val fy = (sy - y0).coerceIn(0f, 1f)
            for (x in 0 until targetWidth) {
                val sx = (x + 0.5f) * templateWidth / targetWidth - 0.5f
                val x0 = sx.toInt().coerceIn(0, templateWidth - 1)
                val x1 = (x0 + 1).coerceAtMost(templateWidth - 1)
                val fx = (sx - x0).coerceIn(0f, 1f)
                val topValue =
                    gray[y0 * templateWidth + x0] * (1 - fx) + gray[y0 * templateWidth + x1] * fx
                val bottomValue =
                    gray[y1 * templateWidth + x0] * (1 - fx) + gray[y1 * templateWidth + x1] * fx
                val value = (topValue * (1 - fy) + bottomValue * fy).toInt().coerceIn(0, 255)
                val px = left + x
                val py = top + y
                if (px in 0 until w && py in 0 until h) {
                    pixels[py * w + px] = (0xFF shl 24) or (value shl 16) or (value shl 8) or value
                }
            }
        }
    }

    private fun template(): Triple<Int, Int, IntArray> {
        val bytes = javaClass.getResourceAsStream("/big_bite_fish.gray")!!
            .use { it.readBytes() }
        val buffer = ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val width = buffer.int
        val height = buffer.int
        val gray = IntArray(width * height) { bytes[8 + it].toInt() and 0xFF }
        return Triple(width, height, gray)
    }

    private fun hsv(h: Float, s: Float, v: Float): Triple<Int, Int, Int> {
        val c = v * s
        val x = c * (1 - kotlin.math.abs((h / 60f) % 2f - 1f))
        val m = v - c
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Triple(
            ((r1 + m) * 255).toInt(),
            ((g1 + m) * 255).toInt(),
            ((b1 + m) * 255).toInt(),
        )
    }

    private fun intBuffer(pixels: IntArray): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(pixels.size * 4)
        pixels.forEach { argb ->
            buffer.put((argb ushr 16 and 0xFF).toByte())
            buffer.put((argb ushr 8 and 0xFF).toByte())
            buffer.put((argb and 0xFF).toByte())
            buffer.put(0xFF.toByte())
        }
        buffer.rewind()
        return buffer
    }

    private fun load(name: String): Triple<ByteBuffer, Int, Int> {
        val resource = "/ref/$name"
        val stream = javaClass.getResourceAsStream(resource)
        assertNotNull("fixture tidak ada: $resource", stream)
        DataInputStream(GZIPInputStream(BufferedInputStream(stream!!))).use { input ->
            val width = input.readInt()
            val height = input.readInt()
            val pixels = IntArray(width * height) { input.readInt() }
            return Triple(intBuffer(pixels), width, height)
        }
    }
}
