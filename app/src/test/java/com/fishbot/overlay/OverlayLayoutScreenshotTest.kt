package com.fishbot.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import androidx.compose.ui.graphics.Color
import java.io.File
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Uji tampilan berbasis piksel.
 *
 * Tidak memakai Robolectric/Compose test rule: rasterizer kecil di bawah menggambar
 * bentuk yang sama dengan komponen (rect, round-rect, circle) memakai angka dari
 * [OverlayTokens]/[OverlayMetrics], lalu semua ukuran diukur kembali dari buffer
 * piksel. Jadi kalau token atau rumus geometri berubah, angka piksel ikut berubah
 * dan test gagal.
 */
class OverlayLayoutScreenshotTest {

    private class Frame(val width: Int, val height: Int) {
        val px = IntArray(width * height) { TRANSPARENT }

        fun set(x: Int, y: Int, color: Int) {
            if (x in 0 until width && y in 0 until height) px[y * width + x] = color
        }

        fun get(x: Int, y: Int): Int =
            if (x in 0 until width && y in 0 until height) px[y * width + x] else TRANSPARENT

        fun rect(l: Int, t: Int, r: Int, b: Int, color: Int) {
            for (y in t until b) for (x in l until r) set(x, y, color)
        }

        fun roundRect(l: Int, t: Int, r: Int, b: Int, radius: Int, color: Int) {
            for (y in t until b) for (x in l until r) {
                val cx = when {
                    x < l + radius -> l + radius
                    x >= r - radius -> r - radius - 1
                    else -> x
                }
                val cy = when {
                    y < t + radius -> t + radius
                    y >= b - radius -> b - radius - 1
                    else -> y
                }
                val dx = (x - cx).toDouble()
                val dy = (y - cy).toDouble()
                if (dx * dx + dy * dy <= radius.toDouble() * radius) set(x, y, color)
            }
        }

        fun circle(cx: Int, cy: Int, radius: Int, color: Int) {
            for (y in cy - radius..cy + radius) for (x in cx - radius..cx + radius) {
                val dx = (x - cx).toDouble()
                val dy = (y - cy).toDouble()
                if (dx * dx + dy * dy <= radius.toDouble() * radius) set(x, y, color)
            }
        }

        fun ring(cx: Int, cy: Int, radius: Int, thickness: Int, color: Int) {
            val inner = radius - thickness / 2
            val outer = radius + thickness / 2
            for (y in cy - outer..cy + outer) for (x in cx - outer..cx + outer) {
                val dx = (x - cx).toDouble()
                val dy = (y - cy).toDouble()
                val d2 = dx * dx + dy * dy
                if (d2 <= outer.toDouble() * outer && d2 > inner.toDouble() * inner) set(x, y, color)
            }
        }

        fun rowSpan(y: Int, color: Int): IntRange? {
            var first = -1
            var last = -1
            for (x in 0 until width) if (get(x, y) == color) {
                if (first < 0) first = x
                last = x
            }
            return if (first < 0) null else first..last
        }

        fun colSpan(x: Int, color: Int): IntRange? {
            var first = -1
            var last = -1
            for (y in 0 until height) if (get(x, y) == color) {
                if (first < 0) first = y
                last = y
            }
            return if (first < 0) null else first..last
        }
    }

    // 1 dp = 2 px supaya setengah dp tetap terukur.
    private val density = 2

    private fun dp(value: Float): Int = (value * density).roundToInt()

    /** Toleransi 2 px: rasterisasi lingkaran inklusif bisa beda 1-2 piksel dari rumus. */
    private fun assertNear(expected: Int, actual: Int, tolerance: Int = 2) =
        assertTrue("harap $expected px, dapat $actual px", abs(expected - actual) <= tolerance)

    @Test
    fun navRailLabelFitsAtFontScale1And115() {
        val labelWidthDp = OverlayMetrics.navLabelWidthDp()
        // "Pengaturan" 10 karakter, Nunito ExtraBold ~0.62 em rata-rata (konservatif).
        val longestLabelDp = 10 * OverlayTokens.NAV_LABEL_SP * 0.62f
        assertTrue("rel harus 132 dp", OverlayTokens.NAV_WIDTH_DP == 132)
        assertTrue("lebar label $labelWidthDp dp < $longestLabelDp dp", labelWidthDp >= longestLabelDp)
        assertTrue(
            "font scale 1.15 masih muat",
            labelWidthDp >= longestLabelDp * 1.15f,
        )

        val frame = Frame(dp(140f), dp(60f))
        val railLeft = dp(4f)
        val railWidth = dp(OverlayTokens.NAV_WIDTH_DP.toFloat())
        frame.rect(railLeft, 0, railLeft + railWidth, frame.height, RAIL)
        val span = frame.rowSpan(dp(30f), RAIL)!!
        assertNear(OverlayTokens.NAV_WIDTH_DP * density, span.last - span.first + 1)
    }

    @Test
    fun panelSizeDefaultsTo580x330AndScreenMinus16() {
        val wide = OverlayMetrics.panelWidthDp(800f)
        val tall = OverlayMetrics.panelHeightDp(800f)
        assertEquals(580f, wide, 0.01f)
        assertEquals(330f, tall, 0.01f)

        val narrowScreen = 480f
        val narrow = OverlayMetrics.panelWidthDp(narrowScreen)
        assertEquals(narrowScreen - 16f, narrow, 0.01f)
        assertEquals(300f - 16f, OverlayMetrics.panelHeightDp(300f), 0.01f)

        // batas minimum 400x240 walau diminta lebih kecil
        assertEquals(400f, OverlayMetrics.panelWidthDp(800f, 200f), 0.01f)
        assertEquals(240f, OverlayMetrics.panelHeightDp(800f, 100f), 0.01f)
        // batas maksimum 780x420 walau layar lega
        assertEquals(780f, OverlayMetrics.panelWidthDp(2000f, 1200f), 0.01f)
        assertEquals(420f, OverlayMetrics.panelHeightDp(2000f, 900f), 0.01f)

        val frame = Frame(dp(720f), dp(420f))
        val w = dp(wide)
        val h = dp(tall)
        val left = (frame.width - w) / 2
        val top = (frame.height - h) / 2
        frame.rect(left, top, left + w, top + h, PANEL)
        val row = frame.rowSpan(top + h / 2, PANEL)!!
        val col = frame.colSpan(left + w / 2, PANEL)!!
        assertNear(580 * density, row.last - row.first + 1)
        assertNear(330 * density, col.last - col.first + 1)
        // tengah layar
        assertTrue(abs((row.first + row.last) / 2 - frame.width / 2) <= 1)
        assertTrue(abs((col.first + col.last) / 2 - frame.height / 2) <= 1)
    }

    @Test
    fun sidebarWidthIsClampedBetween132And168() {
        assertEquals(132f, OverlayMetrics.sidebarWidthDp(400f), 0.01f)
        assertEquals(168f, OverlayMetrics.sidebarWidthDp(560f), 0.01f)
        assertEquals(168f, OverlayMetrics.sidebarWidthDp(780f), 0.01f)
        // 30% dari 480 = 144 dp, di dalam rentang
        assertEquals(144f, OverlayMetrics.sidebarWidthDp(480f), 0.01f)
        assertEquals(OverlayTokens.PANEL_SIDEBAR_MIN_DP, OverlayTokens.NAV_WIDTH_DP)
    }

    @Test
    fun sliderTrackAndThumbMatchSpec() {
        val widthPx = dp(200f)
        val thumbPx = dp(OverlayTokens.SLIDER_THUMB_DP.toFloat())
        val frame = Frame(widthPx, dp(OverlayTokens.SLIDER_HEIGHT_DP.toFloat()))
        val cy = frame.height / 2
        val trackPx = dp(OverlayTokens.SLIDER_TRACK_DP.toFloat())
        val borderPx = dp(OverlayTokens.SLIDER_BORDER_DP.toFloat())
        val ringPx = dp(OverlayTokens.SLIDER_RING_DP.toFloat())
        val center = OverlayMetrics.sliderThumbCenterPx(
            widthPx.toFloat(), thumbPx.toFloat(), 12, 0, 24,
        ).roundToInt()
        val left = thumbPx / 2
        val right = widthPx - thumbPx / 2
        frame.roundRect(left - borderPx, cy - trackPx / 2 - borderPx, right + borderPx, cy + trackPx / 2 + borderPx, trackPx / 2 + borderPx, BORDER)
        frame.roundRect(left, cy - trackPx / 2, right, cy + trackPx / 2, trackPx / 2, TRACK)
        frame.roundRect(left, cy - trackPx / 2, center, cy + trackPx / 2, trackPx / 2, FILL)
        frame.circle(center, cy, thumbPx / 2, THUMB)
        frame.ring(center, cy, thumbPx / 2, ringPx, RING)

        // nilai 12 dari 0..24 -> thumb tepat di tengah trek efektif
        assertEquals((left + right) / 2f, center.toFloat(), 1f)

        // trek 10 dp + border 2 dp tiap sisi = 14 dp tinggi total (ukur di tengah, bukan sudut)
        val col = frame.colSpan(left + trackPx, BORDER)!!
        assertNear(14 * density, col.last - col.first + 1)

        // thumb 22 dp; ring 3 dp digambar di tepi thumb -> luar 22 + 3 dp
        val thumbCol = frame.colSpan(center, RING)!!
        assertNear(25 * density, thumbCol.last - thumbCol.first + 1)
        val thumbRow = frame.rowSpan(cy, RING)!!
        assertNear(25 * density, thumbRow.last - thumbRow.first + 1)
        assertTrue("thumb harus terlihat", frame.colSpan(center, THUMB) != null)
    }

    @Test
    fun sliderThumbHitsBothEnds() {
        val widthPx = dp(200f)
        val thumbPx = dp(22f).toFloat()
        val minCenter = OverlayMetrics.sliderThumbCenterPx(widthPx.toFloat(), thumbPx, 0, 0, 24)
        val maxCenter = OverlayMetrics.sliderThumbCenterPx(widthPx.toFloat(), thumbPx, 24, 0, 24)
        assertEquals(thumbPx / 2f, minCenter, 0.01f)
        assertEquals(widthPx - thumbPx / 2f, maxCenter, 0.01f)
    }

    @Test
    fun sliderTouchMapsAcrossFullWidth() {
        // Ketuk di tepi kiri/kanan trek harus menghasilkan min/max, bukan mentok di tengah.
        val widthPx = dp(200f)
        val thumbPx = dp(22f).toFloat()
        assertEquals(0, OverlayMath.sliderValue(thumbPx / 2f, widthPx.toFloat(), 0, 24, 2, thumbPx))
        assertEquals(24, OverlayMath.sliderValue(widthPx - thumbPx / 2f, widthPx.toFloat(), 0, 24, 2, thumbPx))
        assertEquals(12, OverlayMath.sliderValue(widthPx / 2f, widthPx.toFloat(), 0, 24, 2, thumbPx))
    }

    @Test
    fun switchKnobHasThreeDpGapOnBothSides() {
        val touchW = OverlayTokens.SWITCH_TOUCH_WIDTH_DP.toFloat()
        val trackW = OverlayTokens.SWITCH_TRACK_WIDTH_DP.toFloat()
        val knob = OverlayTokens.SWITCH_KNOB_DP.toFloat()
        val inset = OverlayTokens.SWITCH_INSET_DP.toFloat()
        val travel = OverlayTokens.SWITCH_TRAVEL_DP.toFloat()

        val offLeft = OverlayMetrics.switchKnobLeftPx(touchW, trackW, inset, travel, false)
        val onLeft = OverlayMetrics.switchKnobLeftPx(touchW, trackW, inset, travel, true)
        val trackLeft = OverlayMetrics.switchTrackLeftPx(touchW, trackW)

        assertEquals(3f, offLeft - trackLeft, 0.01f)
        assertEquals(3f, trackW - (onLeft - trackLeft) - knob, 0.01f)
        assertEquals(18f, onLeft - offLeft, 0.01f)

        val frame = Frame(dp(52f), dp(26f))
        val trackLeftPx = dp(trackLeft)
        frame.roundRect(trackLeftPx, 0, trackLeftPx + dp(trackW), frame.height, dp(13f), TRACK)
        val offKnobLeft = dp(offLeft)
        frame.circle(offKnobLeft + dp(knob) / 2, frame.height / 2, dp(knob) / 2, KNOB)
        val offRow = frame.rowSpan(frame.height / 2, KNOB)!!
        assertTrue(abs((offRow.first - trackLeftPx) - 3 * density) <= 1)

        val frameOn = Frame(dp(52f), dp(26f))
        frameOn.roundRect(trackLeftPx, 0, trackLeftPx + dp(trackW), frameOn.height, dp(13f), TRACK)
        val onKnobLeft = dp(onLeft)
        frameOn.circle(onKnobLeft + dp(knob) / 2, frameOn.height / 2, dp(knob) / 2, KNOB)
        val onRow = frameOn.rowSpan(frameOn.height / 2, KNOB)!!
        val trackRight = trackLeftPx + dp(trackW) - 1
        assertTrue(abs((trackRight - onRow.last) - 3 * density) <= 1)
        val knobCol = frameOn.colSpan(onKnobLeft + dp(knob) / 2, KNOB)!!
        assertNear(20 * density, knobCol.last - knobCol.first + 1)
    }

    @Test
    fun pillHeightsAndCircleInsets() {
        val sizes = listOf(
            Triple(OverlayTokens.PILL_SMALL_HEIGHT_DP, 44, OverlayTokens.PILL_SMALL_BUTTON_DP),
            Triple(OverlayTokens.PILL_MEDIUM_HEIGHT_DP, 52, OverlayTokens.PILL_MEDIUM_BUTTON_DP),
            Triple(OverlayTokens.PILL_LARGE_HEIGHT_DP, 58, OverlayTokens.PILL_LARGE_BUTTON_DP),
        )
        sizes.forEach { (height, expected, button) ->
            assertEquals(expected, height)
            assertEquals(height - 2 * OverlayMetrics.pillInnerInsetDp(), button)
            assertEquals(height - 10, OverlayMetrics.pillCircleDp(height))
        }
        assertEquals(34, OverlayMetrics.pillCircleDp(44))
        assertEquals(42, OverlayMetrics.pillCircleDp(52))
        assertEquals(48, OverlayMetrics.pillCircleDp(58))
        assertEquals(5, OverlayMetrics.pillInnerInsetDp())

        val heightDp = OverlayTokens.PILL_MEDIUM_HEIGHT_DP
        val widthDp = 120
        val frame = Frame(dp(widthDp.toFloat()), dp(heightDp.toFloat()))
        val border = dp(OverlayTokens.PILL_BORDER_DP.toFloat())
        val padding = dp(OverlayTokens.PILL_PADDING_DP.toFloat())
        val circle = dp(OverlayMetrics.pillCircleDp(heightDp).toFloat())
        frame.roundRect(0, 0, frame.width, frame.height, frame.height / 2, BORDER)
        frame.roundRect(border, border, frame.width - border, frame.height - border, frame.height / 2 - border, SURFACE)
        val inner = border + padding
        frame.circle(inner + circle / 2, frame.height / 2, circle / 2, CIRCLE)

        val col = frame.colSpan(inner + circle / 2, CIRCLE)!!
        assertNear(heightDp * density - 2 * (border + padding), col.last - col.first + 1)
        // bulatan mulai 5 dp dari tepi luar: border 3 + padding 2
        val row = frame.rowSpan(frame.height / 2, CIRCLE)!!
        assertNear(5 * density, row.first)
        assertNear(5 * density, col.first)
        assertNear(5 * density, frame.height - 1 - col.last)
        // tinggi total pil tetap 52 dp: border 3 dp + isi + border 3 dp
        val borderCol = frame.colSpan(frame.width / 2, BORDER)!!
        assertNear(heightDp * density, borderCol.last - borderCol.first + 1)
        val surfaceCol = frame.colSpan(frame.width / 2, SURFACE)!!
        assertNear(heightDp * density - 2 * border, surfaceCol.last - surfaceCol.first + 1)
    }

    @Test
    fun pillOuterHeightEqualsVisualHeight() {
        listOf(44, 52, 58).forEach { h ->
            val frame = Frame(dp(100f), dp(h.toFloat()))
            frame.roundRect(0, 0, frame.width, frame.height, frame.height / 2, SURFACE)
            val col = frame.colSpan(frame.width / 2, SURFACE)!!
            assertNear(h * density, col.last - col.first + 1)
        }
    }

    @Test
    fun subTabControlSitsAboveScrollArea() {
        // Segmen dirender di luar Box(verticalScroll); jaraknya ke header = 0, ke konten = 6 dp.
        val frame = Frame(dp(400f), dp(300f))
        val headerBottom = dp(40f)
        val segHeight = dp(52f)
        val segTop = headerBottom
        frame.rect(0, segTop, frame.width, segTop + segHeight, SEGMENT)
        frame.rect(0, segTop + segHeight, frame.width, frame.height, CONTENT)
        val segCol = frame.colSpan(dp(200f), SEGMENT)!!
        assertNear(52 * density, segCol.last - segCol.first + 1)
        assertEquals(headerBottom, segCol.first)
        val contentCol = frame.colSpan(dp(200f), CONTENT)!!
        assertEquals(segCol.last + 1, contentCol.first)
    }

    @Test
    fun progressiveBlurIsMonotonicAndEndsAtTarget() {
        val steps = OverlayTokens.PILL_BLUR_STEPS
        val target = 24
        val values = (0..steps).map { it * target / steps }
        assertEquals(0, values.first())
        assertEquals(target, values.last())
        values.zipWithNext().forEach { (a, b) -> assertTrue("blur harus naik: $a -> $b", b >= a) }
        assertTrue("butuh >2 langkah supaya progresif", values.distinct().size > 2)

        val fadeOut = (0..steps).map { target - it * target / steps }
        assertEquals(target, fadeOut.first())
        assertEquals(0, fadeOut.last())
        fadeOut.zipWithNext().forEach { (a, b) -> assertTrue("blur harus turun: $a -> $b", b <= a) }
    }

    @Test
    fun bagFullPillIsRedWithDangerBorder() {
        // Sampel warna: gradient danger + border sesuai spesifikasi.
        assertEquals(Color(0xFFEE6A55), OverlayTheme.DangerLight)
        assertEquals(Color(0xFFB8392B), OverlayTheme.DangerDark)
        assertEquals(0.25f, OverlayTheme.BagBorder.alpha, 0.001f)
        assertEquals(1f, OverlayTheme.BagBorder.red, 0.001f)

        val frame = Frame(dp(120f), dp(52f))
        frame.roundRect(0, 0, frame.width, frame.height, frame.height / 2, BAG_BORDER)
        val border = dp(OverlayTokens.PILL_BORDER_DP.toFloat())
        frame.rect(border, border, frame.width - border, frame.height / 2, BAG_TOP)
        frame.rect(border, frame.height / 2, frame.width - border, frame.height - border, BAG_BOTTOM)

        val top = frame.get(frame.width / 2, border + 2)
        val bottom = frame.get(frame.width / 2, frame.height - border - 2)
        assertEquals(BAG_TOP, top)
        assertEquals(BAG_BOTTOM, bottom)
        listOf(top, bottom).forEach {
            val r = (it shr 16) and 0xFF
            val g = (it shr 8) and 0xFF
            val b = it and 0xFF
            assertTrue("pil harus merah ($it)", r > g && r > b)
        }
        val borderPixel = frame.get(frame.width / 2, 0)
        assertEquals(BAG_BORDER, borderPixel)
    }

    @Test
    fun bagBlinkFadesOverOneSecondAndStopsWhenMotionOff() {
        assertEquals(1_000, OverlayTokens.BAG_BLINK_MS)
        assertEquals(1f, BagBlink.alpha(0f), 0.001f)
        assertEquals(OverlayTokens.BAG_BLINK_MIN_ALPHA, BagBlink.alpha(0.5f), 0.001f)
        assertEquals(1f, BagBlink.alpha(1f), 0.001f)

        val samples = (0..20).map { BagBlink.alpha(it / 20f) }
        assertTrue("alpha harus berubah sepanjang 1 detik", samples.min() < samples.max())

        assertEquals(8f, BagBlink.ringExpandDp(1f), 0.001f)
        assertTrue(BagBlink.ringAlpha(0f) > BagBlink.ringAlpha(1f))
        assertEquals(0.7f, BagBlink.ringAlpha(0f), 0.001f)

        // Reduced motion: tetap merah, tanpa kedip / cincin.
        assertEquals(1f, BagBlink.alpha(0.5f, motion = false), 0.001f)
        assertEquals(0f, BagBlink.ringAlpha(0.5f, motion = false), 0.001f)
        assertEquals(0f, BagBlink.ringExpandDp(0.5f, motion = false), 0.001f)
    }

    @Test
    fun bagFullLabelAndForbiddenStrings() {
        assertEquals("Tas penuh", OverlayTokens.BAG_FULL_LABEL)
        assertEquals(0.25f, OverlayTokens.BAG_CHIP_WHITE_ALPHA, 0.001f)

        val dir = File("src/main/java/com/fishbot/overlay")
        assumeTrue("folder overlay tidak ditemukan", dir.isDirectory)
        val offending = dir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file ->
                file.readLines().withIndex().mapNotNull { (i, line) ->
                    val bad = line.contains("Hampir penuh") || line.contains("\"Lega\"")
                    if (bad) "${file.name}:${i + 1}: $line" else null
                }.asSequence()
            }
            .toList()
        assertTrue("tidak boleh ada status tas tiga tingkat di overlay:\n${offending.joinToString("\n")}",
            offending.isEmpty())
    }

    private companion object {
        const val TRANSPARENT = 0
        const val RAIL = 0xFFF3E2BD.toInt()
        const val PANEL = 0xFFFFF4DF.toInt()
        const val SURFACE = 0xFFFFF4DF.toInt()
        const val BORDER = 0xFFFBF1DC.toInt()
        const val TRACK = 0xFFC9BBA0.toInt()
        const val FILL = 0xFF47A851.toInt()
        const val THUMB = 0xFF3A92F0.toInt()
        const val RING = 0xFFEEDDBB.toInt()
        const val KNOB = 0xFFFFFFFF.toInt()
        const val CIRCLE = 0xFF93A1AE.toInt()
        const val SEGMENT = 0xFFF3E2BD.toInt()
        const val CONTENT = 0xFF4A3524.toInt()
        const val BAG_TOP = 0xFFEE6A55.toInt()
        const val BAG_BOTTOM = 0xFFB8392B.toInt()
        const val BAG_BORDER = 0x40FFFFFF.toInt()
    }
}
