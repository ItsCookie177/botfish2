package com.fishbot.vision

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.util.zip.GZIPInputStream

class ButtonDetectorTest {

    @Test
    fun findsBlueCastButtonInIdleReference() {
        val rect = ButtonDetector.detect(frame("IDLE"))
        assertNotNull("tombol biru tidak terdeteksi", rect)
        val r = rect!!
        assertTrue("x=${r.left}", r.left in 0.80f..0.95f)
        assertTrue("y=${r.top}", r.top in 0.65f..0.85f)
        assertTrue("w=${r.right - r.left}", (r.right - r.left) in 0.08f..0.22f)
        assertTrue("h=${r.bottom - r.top}", (r.bottom - r.top) in 0.20f..0.40f)
    }

    @Test
    fun findsSyntheticCircle() {
        val pixels = IntArray(200 * 100) { 0xFF203040.toInt() }
        for (y in 72..88) {
            for (x in 150..166) {
                if ((x - 158) * (x - 158) + (y - 80) * (y - 80) <= 64) {
                    pixels[y * 200 + x] = 0xFF0B70D8.toInt()
                }
            }
        }
        val rect = ButtonDetector.detect(Frame(200, 100, pixels))
        assertNotNull(rect)
        val r = rect!!
        assertTrue("left=${r.left}", r.left < 0.80f)
        assertTrue("right=${r.right}", r.right > 0.78f)
        assertTrue("top=${r.top}", r.top < 0.75f)
        assertTrue("bottom=${r.bottom}", r.bottom > 0.78f)
    }

    @Test
    fun ignoresFrameWithoutButton() {
        val frame = Frame(120, 60, IntArray(120 * 60) { 0xFF203040.toInt() })
        assertNull(ButtonDetector.detect(frame))
    }

    private fun frame(name: String): Frame {
        val resource = "/ref/$name.argb.gz"
        val stream = javaClass.getResourceAsStream(resource)
        assertNotNull("fixture tidak ada: $resource", stream)
        DataInputStream(GZIPInputStream(BufferedInputStream(stream!!))).use { input ->
            val width = input.readInt()
            val height = input.readInt()
            val pixels = IntArray(width * height) { input.readInt() }
            return Frame(width, height, pixels)
        }
    }
}
