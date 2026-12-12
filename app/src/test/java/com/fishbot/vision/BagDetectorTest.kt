package com.fishbot.vision

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.util.zip.GZIPInputStream

class BagDetectorTest {

    private val detector = Detector()

    @Test
    fun fullBagFixtureIsPositive() {
        val reading = detector.readBag(frame("bag-full"))
        assertTrue("border=${reading.borderRatio}", reading.borderRatio > 0.18f)
        assertTrue("template=${reading.templateScore}", reading.templateScore > 0.72f)
        assertTrue(detector.isBagFull(frame("bag-full")))
    }

    @Test
    fun normalBagFixtureIsNegative() {
        val reading = detector.readBag(frame("bag-normal"))
        assertFalse("border=${reading.borderRatio}", reading.isFull(Calibration.Default))
    }

    @Test
    fun idleScreenshotDoesNotLookLikeFullBag() {
        assertFalse(detector.isBagFull(frame("IDLE")))
    }

    @Test
    fun templateResourceIsPackaged() {
        assertNotNull(BagTemplate.load())
    }

    @Test
    fun detectsBagButtonFromIdleFixture() {
        val rect = BagDetector.detect(frame("IDLE"))
        assertNotNull(rect)
        val r = rect!!
        assertTrue("left=${r.left}", r.left in 0.66f..0.72f)
        assertTrue("right=${r.right}", r.right in 0.73f..0.79f)
        assertTrue("top=${r.top}", r.top in 0.81f..0.87f)
        assertTrue("bottom=${r.bottom}", r.bottom in 0.92f..0.99f)
    }

    @Test
    fun detectsBagButtonWhenFull() {
        assertNotNull(BagDetector.detect(frame("bag-full")))
    }

    @Test
    fun bagScanCostPerFrame() {
        val fixture = frame("bag-full")
        repeat(5) { detector.readBag(fixture) }
        val runs = 30
        val started = System.nanoTime()
        repeat(runs) { detector.readBag(fixture) }
        val avgMs = (System.nanoTime() - started) / 1_000_000.0 / runs
        println("bag scan average = %.3f ms/frame".format(avgMs))
        assertTrue("scan terlalu lambat: $avgMs ms", avgMs < 250.0)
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
