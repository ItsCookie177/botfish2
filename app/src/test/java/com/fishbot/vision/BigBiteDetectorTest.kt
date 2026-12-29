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
import kotlin.math.abs

class BigBiteDetectorTest {
    private val detector = BigBiteDetector()

    @Test
    fun findsNewDiamondButtonInReferenceScreenshot() {
        val (buffer, w, h) = load("NEW_BIGBITE.argb.gz")
        val found = detector.scan(buffer, 4, w * 4, w, h)
        assertNotNull(found)
        found!!
        assertEquals(1280f, found.centerX, 12f)
        assertEquals(695f, found.centerY, 12f)
        val widthFrac = found.widthPx.toFloat() / h
        val heightFrac = found.heightPx.toFloat() / h
        assertTrue("widthFrac=$widthFrac", widthFrac in 0.18f..0.28f)
        assertTrue("heightFrac=$heightFrac", heightFrac in 0.18f..0.28f)
        assertTrue(abs(widthFrac - heightFrac) < 0.04f)
        val extent = found.areaPx.toFloat() / (found.widthPx * found.heightPx)
        assertTrue("extent=$extent", extent in 0.42f..0.60f)
        assertTrue(found.avgB > found.avgR)
        assertEquals(0, BigBiteTuning.zoneAt(found.centerXFrac, found.centerYFrac))
    }

    @Test
    fun frameWithoutIconHasNoBigBite() {
        val (buffer, w, h) = load("NEW_BIGBITE_NORMAL.argb.gz")
        assertNull(detector.scan(buffer, 4, w * 4, w, h))
    }

    @Test
    fun normalScreenshotHasNoBigBite() {
        val (buffer, w, h) = load("BIGBITE_NORMAL.argb.gz")
        assertNull(detector.scan(buffer, 4, w * 4, w, h))
    }

    @Test
    fun normalGameplayAndLepasHudAreNotBigBite() {
        // Frame nyata non-big-bite: tombol "Lepas"/lempar, waiting, cast, bite,
        // minigame, result/popup.
        for (name in listOf(
            "HUD_LEMPAR.argb.gz",
            "HUD_ANGKAT.argb.gz",
            "HUD_KAIL.argb.gz",
            "HUD_MENUNGGU.argb.gz",
            "HUD_SIAP.argb.gz",
            "WAITING.argb.gz",
            "CASTING.argb.gz",
            "BITE.argb.gz",
            "MINIGAME.argb.gz",
            "IDLE.argb.gz",
            "RESULT.argb.gz",
            "RESULT_NEW1.argb.gz",
            "RESULT_NEW2.argb.gz",
            "RESULT_NEW3.argb.gz",
        )) {
            val (buffer, w, h) = load(name)
            assertNull(name, detector.scan(buffer, 4, w * 4, w, h))
        }
    }

    @Test
    fun centerIsResolutionIndependent() {
        val small = scanSynthetic(1600, 720, 0.55f, 0.60f)
        val large = scanSynthetic(2400, 1080, 0.55f, 0.60f)
        assertNotNull(small)
        assertNotNull(large)
        val smallFound = small!!
        val largeFound = large!!
        assertEquals(smallFound.centerXFrac, largeFound.centerXFrac, 0.01f)
        assertEquals(smallFound.centerYFrac, largeFound.centerYFrac, 0.01f)
        assertEquals(
            smallFound.widthPx.toFloat() / smallFound.frameHeight,
            largeFound.widthPx.toFloat() / largeFound.frameHeight,
            0.02f,
        )
    }

    @Test
    fun findsButtonAtCaptureResolution() {
        val (buffer, w, h) = load("NEW_BIGBITE.argb.gz")
        val source = buffer.duplicate()
        val factor = 3
        val smallWidth = w / factor
        val smallHeight = h / factor
        val pixels = IntArray(smallWidth * smallHeight)
        for (y in 0 until smallHeight) {
            for (x in 0 until smallWidth) {
                var r = 0
                var g = 0
                var b = 0
                for (dy in 0 until factor) {
                    for (dx in 0 until factor) {
                        val p = ((y * factor + dy) * w + (x * factor + dx)) * 4
                        r += source.get(p).toInt() and 0xFF
                        g += source.get(p + 1).toInt() and 0xFF
                        b += source.get(p + 2).toInt() and 0xFF
                    }
                }
                val n = factor * factor
                pixels[y * smallWidth + x] =
                    (0xFF shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
            }
        }
        val found = detector.scan(
            intBuffer(pixels),
            4,
            smallWidth * 4,
            smallWidth,
            smallHeight,
        )
        assertNotNull(found)
        found!!
        assertEquals(1280f / factor, found.centerX, 6f)
        assertEquals(695f / factor, found.centerY, 6f)
    }

    @Test
    fun fishInsideMayHaveAnyColor() {
        for (fishColor in listOf(
            0xFFF4F1E8.toInt(),
            0xFFFF9A3C.toInt(),
            0xFF38C6FF.toInt(),
            0xFF1E1E1E.toInt(),
        )) {
            assertNotNull(
                "fishColor=${Integer.toHexString(fishColor)}",
                scanSynthetic(1600, 720, 0.55f, 0.60f, fishColor = fishColor),
            )
        }
    }

    @Test
    fun diamondWithoutGoldFrameIsRejected() {
        assertNull(scanSynthetic(1600, 720, 0.55f, 0.60f, withGold = false))
    }

    @Test
    fun wrongFillColorIsRejected() {
        assertNull(
            scanSynthetic(
                1600,
                720,
                0.55f,
                0.60f,
                fillColor = 0xFF287FA5.toInt(),
            ),
        )
    }

    @Test
    fun roundBlobIsRejected() {
        val w = 1600
        val h = 720
        val pixels = IntArray(w * h) { WATER }
        val cx = 0.55f * w
        val cy = 0.60f * h
        val radius = h * 0.11f
        for (y in 0 until h) {
            for (x in 0 until w) {
                val dx = x - cx
                val dy = y - cy
                if (dx * dx + dy * dy <= radius * radius) {
                    pixels[y * w + x] = GOLD
                }
            }
        }
        assertNull(detector.scan(intBuffer(pixels), 4, w * 4, w, h))
    }

    @Test
    fun allExclusionZoneCentersAreRejected() {
        BigBiteTuning.EXCLUSION_ZONES.forEachIndexed { index, zone ->
            val cx = (zone.left + zone.right) / 2f
            val cy = (zone.top + zone.bottom) / 2f
            assertEquals(index + 1, BigBiteTuning.zoneAt(cx, cy))
            val found = scanSynthetic(1600, 720, cx, cy)
            assertNull("zone ${index + 1} must not be tapped", found)
        }
    }

    @Test
    fun centerOutsideZoneCanStillOverlapZoneEdge() {
        val x = 0.300f
        val y = 0.400f
        val radius = BigBiteTuning.TAP_JITTER_FRACTION * 0.22f
        assertEquals(2, BigBiteTuning.zoneAt(x - radius, y))
        val found = scanSynthetic(1600, 720, x, y)
        assertNotNull(found)
    }

    @Test
    fun wrongSizeIsRejected() {
        assertNull(scanSynthetic(1600, 720, 0.55f, 0.60f, sizeScale = 0.5f))
        assertNull(scanSynthetic(1600, 720, 0.55f, 0.60f, sizeScale = 1.7f))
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
        sizeScale: Float = 1f,
        withGold: Boolean = true,
        fillColor: Int = NAVY,
        fishColor: Int = 0xFFF4F1E8.toInt(),
    ): BigBiteCandidate? {
        val pixels = IntArray(w * h) { WATER }
        val centerX = cx * w
        val centerY = cy * h
        // Ikon referensi: bbox biru dongker ~0.217*h, emas luar ~0.24*h.
        val rx = h * 0.1085f * sizeScale
        val ry = rx
        val outer = 1.12f
        for (y in 0 until h) {
            for (x in 0 until w) {
                val dx = abs(x - centerX)
                val dy = abs(y - centerY)
                val d = dx / rx + dy / ry
                if (d <= 1f) {
                    val fish = dx < rx * 0.34f && dy < ry * 0.34f
                    pixels[y * w + x] = if (fish) fishColor else fillColor
                } else if (withGold && d <= outer) {
                    pixels[y * w + x] = GOLD
                }
            }
        }
        return detector.scan(intBuffer(pixels), 4, w * 4, w, h)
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

    private companion object {
        val WATER = 0xFF2880A5.toInt()
        val NAVY = 0xFF0C1B3F.toInt()
        val GOLD = 0xFFFACF62.toInt()
    }
}
