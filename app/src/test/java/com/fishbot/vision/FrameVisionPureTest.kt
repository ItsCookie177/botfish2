package com.fishbot.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.util.zip.GZIPInputStream

class FrameVisionPureTest {

    private val cal = FrameVisionPure.calOf(Calibration.Default)

    @Test
    fun calibrationLayoutHas63Values() {
        assertEquals(63, cal.size)
    }

    @Test
    fun analyzeReturnsPanelCodeForResult() {
        val frame = frame("RESULT")
        val out = FrameVisionPure.analyze(
            frame.argb,
            frame.width,
            frame.height,
            DoubleArray(0),
            -1,
            -1,
            cal,
        )
        assertEquals(8, out.size)
        assertEquals(GameState.RESULT.ordinal.toDouble(), out[0], 0.0)
        assertEquals(PanelKind.RESULT.ordinal.toDouble(), out[7], 0.0)
    }

    @Test
    fun analyzeReturnsProfilePanelWithoutResultState() {
        for (name in listOf("PROFILE_NEW1", "PROFILE_NEW2", "PROFILE_NEW3", "PROFILE_NEW4")) {
            val frame = frame(name)
            val out = FrameVisionPure.analyze(
                frame.argb,
                frame.width,
                frame.height,
                DoubleArray(0),
                -1,
                -1,
                cal,
            )
            assertEquals(name, 8, out.size)
            assertEquals(name, -1.0, out[0], 0.0)
            assertEquals(
                name,
                PanelKind.PROFILE.ordinal.toDouble(),
                out[7],
                0.0,
            )
        }
    }

    @Test
    fun analyzeRejectsLegacyProfileLayout() {
        val frame = frame("PROFILE")
        val out = FrameVisionPure.analyze(
            frame.argb,
            frame.width,
            frame.height,
            DoubleArray(0),
            -1,
            -1,
            cal,
        )
        assertEquals(PanelKind.NONE.ordinal.toDouble(), out[7], 0.0)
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
