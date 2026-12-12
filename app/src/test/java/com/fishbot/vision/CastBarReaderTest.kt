package com.fishbot.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CastBarReaderTest {

    private val roi = PixelRect(0, 0, 9, 99)

    private fun frame(fillRows: Int, waterRows: Int = 0, grayRows: Int = 0): IntArray {
        val pixels = IntArray(10 * 100) { 0xFF20508C.toInt() }
        for (y in 0 until 100) {
            val color = when {
                y >= 100 - fillRows -> 0xFFDC3C28.toInt()
                y < waterRows -> 0xFF20508C.toInt()
                y < waterRows + grayRows -> 0xFF808080.toInt()
                else -> 0xFF20508C.toInt()
            }
            for (x in 0..9) pixels[y * 10 + x] = color
        }
        return pixels
    }

    @Test
    fun countsContiguousFillFromBottom() {
        val ratio = CastBarReader.readFromPixels(frame(fillRows = 40), 10, 100, roi, fullRows = 80f)
        assertEquals(0.5f, ratio!!, 0.01f)
    }

    @Test
    fun ignoresWaterBlueAndGray() {
        val ratio = CastBarReader.readFromPixels(
            frame(fillRows = 20, waterRows = 60, grayRows = 10),
            10,
            100,
            roi,
            fullRows = 80f,
        )
        assertEquals(0.25f, ratio!!, 0.01f)
        assertFalse(CastBarReader.isFilled(0xFF20508C.toInt()))
        assertFalse(CastBarReader.isFilled(0xFF808080.toInt()))
        assertTrue(CastBarReader.isFilled(0xFFF5C842.toInt()))
        assertTrue(CastBarReader.isFilled(0xFF3CB44B.toInt()))
    }

    @Test
    fun emptyBarIsNull() {
        assertNull(CastBarReader.readFromPixels(frame(fillRows = 0), 10, 100, roi, fullRows = 80f))
    }
}
