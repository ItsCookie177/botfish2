package com.fishbot.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class RootTouchDeviceTest {

    private val geteventOutput = """
add device 1: /dev/input/event1
  name:     "mtk-kpd"
  events:
    KEY (0001): 0072
  input props:
    <none>
add device 5: /dev/input/event4
  name:     "fts_ts"
  events:
    KEY (0001): 0011  0012  0016  0018  001f  0026  002c  002e
                002f  0032  0067  0069  006a  006c  0074  008f
                014a
    ABS (0003): 002f  : value 0, min 0, max 9, fuzz 0, flat 0, resolution 0
                0030  : value 0, min 0, max 255, fuzz 0, flat 0, resolution 0
                0035  : value 0, min 0, max 719, fuzz 0, flat 0, resolution 0
                0036  : value 0, min 0, max 1599, fuzz 0, flat 0, resolution 0
                0039  : value 0, min 0, max 65535, fuzz 0, flat 0, resolution 0
  input props:
    INPUT_PROP_DIRECT
add device 6: /dev/input/event5
  name:     "fts_ts,pen"
  events:
    KEY (0001): 0140  014a  014b  014c
    ABS (0003): 0000  : value 0, min 0, max 7199, fuzz 0, flat 0, resolution 0
                0001  : value 0, min 0, max 15999, fuzz 0, flat 0, resolution 0
  input props:
    INPUT_PROP_DIRECT
add device 7: /dev/input/event6
  name:     "uinput_nav"
  events:
    KEY (0001): 0067  0069  006a  006c  0072  0073  00d9
  input props:
    <none>
""".trimIndent()

    @Test
    fun picksTheDirectMultitouchPanel() {
        val device = TouchDeviceParser.parse(geteventOutput)
        assertNotNull(device)
        assertEquals("/dev/input/event4", device!!.path)
        assertEquals("fts_ts", device.name)
        assertEquals(719, device.maxX)
        assertEquals(1599, device.maxY)
        assertEquals(true, device.hasBtnTouch)
    }

    @Test
    fun ignoresPenDeviceEvenWhenItLooksLikeMultitouch() {
        val withPenAxes = geteventOutput
            .replace(
                "                0001  : value 0, min 0, max 15999, fuzz 0, flat 0, resolution 0",
                "                0001  : value 0, min 0, max 15999, fuzz 0, flat 0, resolution 0\n" +
                    "                0035  : value 0, min 0, max 7199, fuzz 0, flat 0, resolution 0\n" +
                    "                0036  : value 0, min 0, max 15999, fuzz 0, flat 0, resolution 0",
            )
        val device = TouchDeviceParser.parse(withPenAxes)
        assertEquals("/dev/input/event4", device?.path)
    }

    @Test
    fun returnsNullWhenNoDirectPanelExists() {
        assertNull(TouchDeviceParser.parse(geteventOutput.replace("INPUT_PROP_DIRECT", "")))
    }

    @Test
    fun mapsPortraitOneToOne() {
        assertEquals(0 to 0, map(0f, 0f, 720, 1600, 0))
        assertEquals(719 to 1599, map(719f, 1599f, 720, 1600, 0))
        assertEquals(360 to 800, map(360f, 800f, 720, 1600, 0))
    }

    @Test
    fun mapsLandscapeRotation90() {
        assertEquals(719 to 0, map(0f, 0f, 1600, 720, 1))
        assertEquals(719 to 1599, map(1599f, 0f, 1600, 720, 1))
        assertEquals(0 to 0, map(0f, 719f, 1600, 720, 1))
        assertEquals(0 to 1599, map(1599f, 719f, 1600, 720, 1))
        assertEquals(359 to 800, map(800f, 360f, 1600, 720, 1))
    }

    @Test
    fun mapsRotation180() {
        assertEquals(719 to 1599, map(0f, 0f, 720, 1600, 2))
        assertEquals(0 to 0, map(719f, 1599f, 720, 1600, 2))
    }

    @Test
    fun mapsLandscapeRotation270() {
        assertEquals(0 to 1599, map(0f, 0f, 1600, 720, 3))
        assertEquals(0 to 0, map(1599f, 0f, 1600, 720, 3))
        assertEquals(719 to 1599, map(0f, 719f, 1600, 720, 3))
        assertEquals(719 to 0, map(1599f, 719f, 1600, 720, 3))
    }

    @Test
    fun scalesWhenScreenDiffersFromPanel() {
        assertEquals(719 to 1599, map(1079f, 2399f, 1080, 2400, 0))
        assertEquals(0 to 0, map(0f, 0f, 1080, 2400, 0))
    }

    @Test
    fun clampsOutOfRangeCoordinates() {
        assertEquals(719 to 1599, map(5000f, 5000f, 720, 1600, 0))
        assertEquals(0 to 0, map(-50f, -50f, 720, 1600, 0))
    }

    @Test
    fun downBatchHasTypeBSequence() {
        val encoder = RawTouchEncoder()
        val bytes = encoder.down(123, 456)
        assertEquals(7 * RawTouchEncoder.EVENT_SIZE, bytes.size)

        val events = decode(bytes)
        assertEquals(Triple(3, 0x2f, 0), events[0])
        assertEquals(Triple(3, 0x39, 1), events[1])
        assertEquals(Triple(3, 0x35, 123), events[2])
        assertEquals(Triple(3, 0x36, 456), events[3])
        assertEquals(Triple(3, 0x30, 5), events[4])
        assertEquals(Triple(1, 0x14a, 1), events[5])
        assertEquals(Triple(0, 0, 0), events[6])

        assertEquals(2, decode(encoder.down(0, 0))[1].third)
    }

    @Test
    fun upBatchReleasesTrackingId() {
        val encoder = RawTouchEncoder()
        val bytes = encoder.up()
        assertEquals(5 * RawTouchEncoder.EVENT_SIZE, bytes.size)

        val events = decode(bytes)
        assertEquals(Triple(3, 0x2f, 0), events[0])
        assertEquals(Triple(3, 0x30, 0), events[1])
        assertEquals(Triple(3, 0x39, -1), events[2])
        assertEquals(Triple(1, 0x14a, 0), events[3])
        assertEquals(Triple(0, 0, 0), events[4])
    }

    private fun map(x: Float, y: Float, w: Int, h: Int, rot: Int): Pair<Int, Int> =
        RawTouchMapper.map(x, y, w, h, rot, maxX = 719, maxY = 1599)

    private fun decode(bytes: ByteArray): List<Triple<Int, Int, Int>> {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val result = mutableListOf<Triple<Int, Int, Int>>()
        while (buffer.remaining() >= RawTouchEncoder.EVENT_SIZE) {
            buffer.long
            buffer.long
            val type = buffer.short.toInt() and 0xFFFF
            val code = buffer.short.toInt() and 0xFFFF
            val value = buffer.int
            result += Triple(type, code, value)
        }
        return result
    }
}
