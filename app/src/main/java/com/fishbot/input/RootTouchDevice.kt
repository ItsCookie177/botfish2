package com.fishbot.input

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

data class TouchDeviceInfo(
    val path: String,
    val name: String,
    val maxX: Int,
    val maxY: Int,
    val hasBtnTouch: Boolean,
)

/**
 * Parser for `getevent -p`. Picks a direct multitouch panel and ignores stylus
 * ("pen") devices. Axis ranges are read from the same output, never hardcoded.
 */
object TouchDeviceParser {

    private val deviceHeader = Regex("""^add device \d+:\s*(\S+)\s*$""")
    private val deviceName = Regex("""name:\s*"?([^"\n]+)"?""")
    private val absValue = Regex(
        """([0-9a-fA-F]{4})\s*:\s*value\s+(-?\d+),\s*min\s+(-?\d+),\s*max\s+(-?\d+)""",
    )

    fun parse(output: String): TouchDeviceInfo? {
        val blocks = splitDevices(output)
        return blocks.mapNotNull(::parseBlock)
            .filter { !it.name.contains("pen", ignoreCase = true) }
            .maxByOrNull { it.maxX.toLong() * it.maxY.toLong() }
    }

    private fun splitDevices(output: String): List<List<String>> {
        val blocks = mutableListOf<MutableList<String>>()
        for (line in output.lineSequence()) {
            if (deviceHeader.matches(line)) {
                blocks += mutableListOf(line)
            } else if (blocks.isNotEmpty()) {
                blocks.last() += line
            }
        }
        return blocks
    }

    private fun parseBlock(lines: List<String>): TouchDeviceInfo? {
        val path = deviceHeader.matchEntire(lines.first())?.groupValues?.get(1) ?: return null
        val text = lines.joinToString("\n")
        val name = deviceName.find(text)?.groupValues?.get(1)?.trim() ?: return null
        if (!text.contains("INPUT_PROP_DIRECT")) return null

        var maxX: Int? = null
        var maxY: Int? = null
        for (match in absValue.findAll(text)) {
            val code = match.groupValues[1].toInt(16)
            val max = match.groupValues[4].toInt()
            when (code) {
                ABS_MT_POSITION_X -> maxX = max
                ABS_MT_POSITION_Y -> maxY = max
            }
        }
        if (maxX == null || maxY == null || maxX <= 0 || maxY <= 0) return null

        val hasBtnTouch = text.contains("014a", ignoreCase = true)

        return TouchDeviceInfo(
            path = path,
            name = name,
            maxX = maxX,
            maxY = maxY,
            hasBtnTouch = hasBtnTouch,
        )
    }

    private const val ABS_MT_POSITION_X = 0x35
    private const val ABS_MT_POSITION_Y = 0x36
}

/**
 * Converts current-orientation screen coordinates into raw panel coordinates.
 * Panel is assumed to be in its native (usually portrait) orientation.
 */
object RawTouchMapper {

    fun map(
        x: Float,
        y: Float,
        screenWidth: Int,
        screenHeight: Int,
        rotation: Int,
        maxX: Int,
        maxY: Int,
    ): Pair<Int, Int> {
        val rot = ((rotation % 4) + 4) % 4
        val landscape = rot == 1 || rot == 3

        val xAxisMax = if (landscape) maxY else maxX
        val yAxisMax = if (landscape) maxX else maxY

        val sx = scale(x, screenWidth, xAxisMax)
        val sy = scale(y, screenHeight, yAxisMax)

        val rawX: Int
        val rawY: Int
        when (rot) {
            1 -> {
                rawX = maxX - sy
                rawY = sx
            }
            2 -> {
                rawX = maxX - sx
                rawY = maxY - sy
            }
            3 -> {
                rawX = sy
                rawY = maxY - sx
            }
            else -> {
                rawX = sx
                rawY = sy
            }
        }
        return rawX.coerceIn(0, maxX) to rawY.coerceIn(0, maxY)
    }

    private fun scale(value: Float, screenSize: Int, axisMax: Int): Int {
        if (screenSize <= 1) return 0
        val fraction = (value / (screenSize - 1)).coerceIn(0f, 1f)
        return (fraction * axisMax).roundToInt()
    }
}

/**
 * Builds Linux `input_event` structs (24 bytes on 64-bit) for protocol type B.
 */
class RawTouchEncoder {

    private var trackingId = 0

    fun down(rawX: Int, rawY: Int): ByteArray {
        trackingId = if (trackingId >= 0xFFFF) 1 else trackingId + 1
        val buffer = newBuffer(7)
        put(buffer, EV_ABS, ABS_MT_SLOT, 0)
        put(buffer, EV_ABS, ABS_MT_TRACKING_ID, trackingId)
        put(buffer, EV_ABS, ABS_MT_POSITION_X, rawX)
        put(buffer, EV_ABS, ABS_MT_POSITION_Y, rawY)
        put(buffer, EV_ABS, ABS_MT_TOUCH_MAJOR, 5)
        put(buffer, EV_KEY, BTN_TOUCH, 1)
        put(buffer, EV_SYN, SYN_REPORT, 0)
        return buffer.array()
    }

    fun up(): ByteArray {
        val buffer = newBuffer(5)
        put(buffer, EV_ABS, ABS_MT_SLOT, 0)
        put(buffer, EV_ABS, ABS_MT_TOUCH_MAJOR, 0)
        put(buffer, EV_ABS, ABS_MT_TRACKING_ID, -1)
        put(buffer, EV_KEY, BTN_TOUCH, 0)
        put(buffer, EV_SYN, SYN_REPORT, 0)
        return buffer.array()
    }

    private fun newBuffer(events: Int): ByteBuffer =
        ByteBuffer.allocate(events * EVENT_SIZE).order(ByteOrder.LITTLE_ENDIAN)

    private fun put(buffer: ByteBuffer, type: Int, code: Int, value: Int) {
        buffer.putLong(0L)
        buffer.putLong(0L)
        buffer.putShort(type.toShort())
        buffer.putShort(code.toShort())
        buffer.putInt(value)
    }

    companion object {
        const val EVENT_SIZE = 24

        const val EV_SYN = 0x00
        const val EV_KEY = 0x01
        const val EV_ABS = 0x03

        const val SYN_REPORT = 0x00
        const val ABS_MT_SLOT = 0x2f
        const val ABS_MT_TOUCH_MAJOR = 0x30
        const val ABS_MT_POSITION_X = 0x35
        const val ABS_MT_POSITION_Y = 0x36
        const val ABS_MT_TRACKING_ID = 0x39
        const val BTN_TOUCH = 0x14a
    }
}
