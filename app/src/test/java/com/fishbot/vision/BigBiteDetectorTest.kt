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
    fun normalScreenshotHasNoBigBite() {
        val (buffer, w, h) = load("BIGBITE_NORMAL.argb.gz")
        assertNull(detector.scan(buffer, 4, w * 4, w, h))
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
        return detector.scan(intBuffer(pixels), 4, w * 4, w, h)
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
