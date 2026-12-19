package com.fishbot.vision

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure-Kotlin detector over [Frame]. No Android classes so it can be unit
 * tested with the reference screenshots in docs/ref.
 */
class Detector(private val calibration: Calibration = Calibration.Default) {

    /** RESULT is checked first, because the IDLE "Mancing" button stays visible behind the popup. */
    fun detectState(
        frame: Frame,
        buttonRoi: NormRect? = null,
        panel: PanelKind? = null,
    ): GameState? {
        return when (panel ?: detectPanel(frame)) {
            PanelKind.RESULT -> GameState.RESULT
            // Panel profil tidak boleh dianggap RESULT (popup hasil) atau IDLE.
            PanelKind.PROFILE -> null
            PanelKind.NONE -> classifyButton(frame, buttonRoi)
        }
    }

    /** Orange button flash that means a fish is biting; tap now or the catch is lost. */
    fun isBite(frame: Frame, buttonRoi: NormRect? = null): Boolean {
        val points = buttonRoi?.let { gridPoints(it) } ?: calibration.statePoints
        val minHits = maxOf(4, points.size / 3)
        return points.count { point ->
            hasColorNear(
                frame = frame,
                x = (point.x * (frame.width - 1)).roundToInt(),
                y = (point.y * (frame.height - 1)).roundToInt(),
                reference = calibration.biteColor,
                tolerance = calibration.biteTolerance,
            )
        } >= minHits
    }

    /**
     * Panel krem di tengah layar. Popup hasil dan panel profil sama-sama krem,
     * jadi header biru lebar milik panel profil dicek lebih dulu.
     */
    fun detectPanel(frame: Frame): PanelKind {
        if (!hasCreamPopupBody(frame)) return PanelKind.NONE
        return if (isProfilePanel(frame)) PanelKind.PROFILE else PanelKind.RESULT
    }

    fun isResultPopup(frame: Frame): Boolean = detectPanel(frame) == PanelKind.RESULT

    /**
     * Popup hasil adalah panel krem padat di ROI tengah dengan tepi/border
     * yang kontras. Sampling 13 titik lama terlalu longgar: pasir, papan
     * dunia, banner event, atau UI krem lain bisa ikut cocok (lihat kasus
     * zoom-out peta / layar ramai). Jadi cek dua hal sekaligus:
     * 1) grid 9x7 di dalam badan popup hampir seluruhnya krem, dan
     * 2) cincin tepi ROI tidak seluruhnya krem (ada border/tepi panel).
     */
    private fun hasCreamPopupBody(frame: Frame): Boolean {
        val roi = calibration.popup.toPixels(frame.width, frame.height)
        if (roi.width < 4 || roi.height < 4) return false

        var interiorHits = 0
        var interiorTotal = 0
        for (iy in 0 until POPUP_GRID_ROWS) {
            val fy = POPUP_GRID_INSET +
                (1f - 2f * POPUP_GRID_INSET) * iy / (POPUP_GRID_ROWS - 1)
            val y = roi.top + (fy * (roi.height - 1)).roundToInt()
            for (ix in 0 until POPUP_GRID_COLS) {
                val fx = POPUP_GRID_INSET +
                    (1f - 2f * POPUP_GRID_INSET) * ix / (POPUP_GRID_COLS - 1)
                val x = roi.left + (fx * (roi.width - 1)).roundToInt()
                interiorTotal++
                if (hasColorNear(frame, x, y, calibration.creamColor, calibration.creamTolerance)) {
                    interiorHits++
                }
            }
        }
        if (interiorHits < (interiorTotal * POPUP_MIN_CREAM_FILL).roundToInt()) return false

        var edgeSamples = 0
        var edgeContrast = 0
        val edgeInset = 0.02f
        val edgeRight = roi.right - (edgeInset * (roi.width - 1)).roundToInt()
        val edgeBottom = roi.bottom - (edgeInset * (roi.height - 1)).roundToInt()
        val edgeLeft = roi.left + (edgeInset * (roi.width - 1)).roundToInt()
        val edgeTop = roi.top + (edgeInset * (roi.height - 1)).roundToInt()
        val limit = calibration.creamTolerance * calibration.creamTolerance
        for (i in 0 until POPUP_EDGE_SAMPLES) {
            val f = i.toFloat() / (POPUP_EDGE_SAMPLES - 1)
            val xL = edgeLeft + (f * (edgeRight - edgeLeft)).roundToInt()
            val xB = edgeLeft + ((1f - f) * (edgeRight - edgeLeft)).roundToInt()
            val yT = edgeTop + (f * (edgeBottom - edgeTop)).roundToInt()
            val yB = edgeTop + ((1f - f) * (edgeBottom - edgeTop)).roundToInt()
            val samples = arrayOf(
                xL to edgeTop,
                xB to edgeBottom,
                edgeLeft to yT,
                edgeRight to yB,
            )
            for ((x, y) in samples) {
                edgeSamples++
                if (distanceSq(frame.pixel(x, y), calibration.creamColor) > limit) {
                    edgeContrast++
                }
            }
        }
        return edgeSamples > 0 && edgeContrast >= (edgeSamples * POPUP_MIN_EDGE_CONTRAST).roundToInt()
    }

    private fun isProfilePanel(frame: Frame): Boolean {
        val left = colorGridHits(
            frame,
            calibration.profileHeaderLeft,
            calibration.profileHeaderColor,
            calibration.profileHeaderTolerance,
        )
        if (left < calibration.profileHeaderMinHits) return false
        val right = colorGridHits(
            frame,
            calibration.profileHeaderRight,
            calibration.profileHeaderColor,
            calibration.profileHeaderTolerance,
        )
        return right >= calibration.profileHeaderMinHits
    }

    /** 3x3 color hits inside [roi], same sampling in the Rust port. */
    private fun colorGridHits(frame: Frame, roi: NormRect, reference: Rgb, tolerance: Float): Int {
        val left = (roi.left * (frame.width - 1)).roundToInt()
        val top = (roi.top * (frame.height - 1)).roundToInt()
        val right = (roi.right * (frame.width - 1)).roundToInt()
        val bottom = (roi.bottom * (frame.height - 1)).roundToInt()
        var hits = 0
        for (iy in 0..2) {
            val y = top + ((bottom - top) * iy / 2f).roundToInt()
            for (ix in 0..2) {
                val x = left + ((right - left) * ix / 2f).roundToInt()
                if (hasColorNear(frame, x, y, reference, tolerance)) hits++
            }
        }
        return hits
    }

    fun classifyButton(frame: Frame, buttonRoi: NormRect? = null): GameState? {
        val classes = listOf(
            GameState.IDLE to calibration.idleColor,
            GameState.WAITING to calibration.waitingColor,
            GameState.MINIGAME to calibration.minigameColor,
        )
        val points = buttonRoi?.let { gridPoints(it) } ?: calibration.statePoints
        val votes = mutableMapOf<GameState, Int>()
        for (point in points) {
            val x = (point.x * (frame.width - 1)).roundToInt()
            val y = (point.y * (frame.height - 1)).roundToInt()
            val patchVotes = mutableMapOf<GameState, Int>()
            for (dy in -1..1) {
                for (dx in -1..1) {
                    val px = (x + dx).coerceIn(0, frame.width - 1)
                    val py = (y + dy).coerceIn(0, frame.height - 1)
                    val color = frame.pixel(px, py)
                    val match = classes.minByOrNull {
                        distanceSq(color, it.second)
                    } ?: continue
                    if (distanceSq(color, match.second) <=
                        calibration.stateTolerance * calibration.stateTolerance
                    ) {
                        patchVotes[match.first] = (patchVotes[match.first] ?: 0) + 1
                    }
                }
            }
            val pointWinner = patchVotes.maxByOrNull { it.value } ?: continue
            if (pointWinner.value >= 5) {
                votes[pointWinner.key] = (votes[pointWinner.key] ?: 0) + 1
            }
        }
        val winner = votes.maxByOrNull { it.value } ?: return null
        val runnerUp = votes.filterKeys { it != winner.key }.maxOfOrNull { it.value } ?: 0
        val needed = if (buttonRoi == null) 4 else maxOf(4, points.size / 3)
        return if (winner.value >= needed && winner.value > runnerUp) winner.key else null
    }

    /** 3x3 grid inside the calibrated button ROI, inset so the border is skipped. */
    private fun gridPoints(roi: NormRect): List<NormPoint> {
        val insetX = (roi.right - roi.left) * 0.15f
        val insetY = (roi.bottom - roi.top) * 0.15f
        val left = roi.left + insetX
        val right = roi.right - insetX
        val top = roi.top + insetY
        val bottom = roi.bottom - insetY
        val points = ArrayList<NormPoint>(9)
        for (iy in 0..2) {
            for (ix in 0..2) {
                points.add(
                    NormPoint(
                        x = left + (right - left) * ix / 2f,
                        y = top + (bottom - top) * iy / 2f,
                    ),
                )
            }
        }
        return points
    }

    /**
     * Only meaningful while the minigame is visible. The box and fish are found
     * by their green-excess relative to the track's median, so a weather/event
     * tint that recolours the whole bar (docs/ref/bar-minigame-cuaca.png) cancels
     * out instead of breaking a fixed RGB threshold.
     */
    fun readBar(frame: Frame): BarReading? {
        val roi = calibration.barTrack.toPixels(frame.width, frame.height)
        // Skip the frame/border columns so a tinted border cannot skew the rows.
        val colInset = (roi.width * calibration.barColumnInset).toInt()
        val left = roi.left + colInset
        val right = roi.right - colInset
        if (right <= left) return null

        val rows = roi.height
        val rowL = FloatArray(rows)
        val rowG = FloatArray(rows)
        val columns = (right - left + 1).toFloat()
        for (i in 0 until rows) {
            val y = roi.top + i
            var sumL = 0f
            var sumG = 0f
            for (x in left..right) {
                val color = frame.pixel(x, y)
                sumL += luma(color)
                sumG += greenExcess(color)
            }
            rowL[i] = sumL / columns
            rowG[i] = sumG / columns
        }
        val medianL = median(rowL)
        val medianG = median(rowG)

        val boxFlags = BooleanArray(rows) { i ->
            rowL[i] > medianL + calibration.boxLumaMargin &&
                rowG[i] > medianG + calibration.boxGreenMargin
        }
        val fishFlags = BooleanArray(rows) { i ->
            rowL[i] < medianL - calibration.fishLumaMargin &&
                rowG[i] < medianG - calibration.fishGreenMargin
        }

        val boxFirst = boxFlags.indexOfFirst { it }
        if (boxFirst < 0) return null
        val boxLast = boxFlags.indexOfLast { it }
        val boxSpan = boxLast - boxFirst + 1
        if (boxSpan < roi.height * calibration.minBoxSpanRatio) return null
        val boxConfidence = boxFlags.count { it }.toFloat() / boxSpan
        if (boxConfidence < calibration.minBoxConfidence) return null

        // The fish is one contiguous dark blob; the box can wrap around it, so
        // the box keeps its full first..last extent while the fish uses its run.
        var fishStart = -1
        var fishLen = 0
        var runStart = -1
        for (i in 0..rows) {
            if (i < rows && fishFlags[i]) {
                if (runStart < 0) runStart = i
            } else if (runStart >= 0) {
                val len = i - runStart
                if (len > fishLen) {
                    fishLen = len
                    fishStart = runStart
                }
                runStart = -1
            }
        }

        return BarReading(
            boxTop = roi.top + boxFirst,
            boxBottom = roi.top + boxLast,
            fishY = if (fishLen > 0) roi.top + fishStart + (fishLen - 1) / 2 else null,
            boxConfidence = boxConfidence,
            // ponytail: a contiguous run is either the fish or nothing, so the
            // only honest confidence is presence. Add a margin score if needed.
            fishConfidence = if (fishLen > 0) 1f else 0f,
        )
    }

    private fun median(values: FloatArray): Float {
        val sorted = values.sortedArray()
        return sorted[sorted.size / 2]
    }

    private fun greenExcess(argb: Int): Float {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return g - (r + b) * 0.5f
    }

    /**
     * Fill ratio (0..1) of the casting power bar. The fill rises from the
     * bottom, so the top edge of the orange pixels gives the level. Null when
     * the bar is not visible or empty.
     */
    fun readCastFill(frame: Frame): Float? {
        val roi = calibration.castBar.toPixels(frame.width, frame.height)
        val limit = calibration.castFillTolerance * calibration.castFillTolerance
        val minColumns = max(1, (roi.width * calibration.castMinColumnsRatio).toInt())

        var fillTop = -1
        var fillBottom = -1
        for (y in roi.top..roi.bottom) {
            var hits = 0
            for (x in roi.left..roi.right) {
                if (distanceSq(frame.pixel(x, y), calibration.castFillColor) <= limit) hits++
            }
            if (hits >= minColumns) {
                if (fillTop < 0) fillTop = y
                fillBottom = y
            }
        }
        if (fillTop < 0) return null
        if (fillBottom - fillTop + 1 < roi.height * calibration.castMinFillRatio) return null
        val ratio = (roi.bottom - fillTop + 1).toFloat() / roi.height
        return ratio.coerceIn(0f, 1f)
    }

    /**
     * Bag full = red-orange ring around the bag button AND the "Penuh" label
     * template at the bottom. Two independent cues keep random red badges
     * elsewhere on the screen from stopping the bot.
     */
    fun readBag(frame: Frame, bagRoi: NormRect? = null): BagReading {
        val roi = (bagRoi ?: calibration.bag).toPixels(frame.width, frame.height)
        val band = max(2, (minOf(roi.width, roi.height) * 0.12f).toInt())
        val limit = calibration.bagBorderTolerance * calibration.bagBorderTolerance
        var ringPixels = 0
        var borderHits = 0
        for (y in roi.top..roi.bottom) {
            for (x in roi.left..roi.right) {
                val onRing = x - roi.left < band || roi.right - x < band ||
                    y - roi.top < band || roi.bottom - y < band
                if (!onRing) continue
                ringPixels++
                if (distanceSq(frame.pixel(x, y), calibration.bagBorderColor) <= limit) {
                    borderHits++
                }
            }
        }
        val borderRatio = if (ringPixels == 0) 0f else borderHits.toFloat() / ringPixels
        val template = BagTemplate.load()
        val score = if (template == null) {
            0f
        } else {
            TemplateMatcher.bestScore(
                frame = frame,
                template = template,
                left = roi.left,
                top = roi.top,
                right = roi.right,
                bottom = roi.bottom,
            )
        }
        return BagReading(borderRatio, score)
    }

    fun isBagFull(frame: Frame): Boolean = readBag(frame).isFull(calibration)

    fun isBagFull(reading: BagReading): Boolean = reading.isFull(calibration)

    private fun hasColorNear(
        frame: Frame,
        x: Int,
        y: Int,
        reference: Rgb,
        tolerance: Float,
    ): Boolean {
        val limit = tolerance * tolerance
        for (dy in -1..1) {
            for (dx in -1..1) {
                val px = (x + dx).coerceIn(0, frame.width - 1)
                val py = (y + dy).coerceIn(0, frame.height - 1)
                if (distanceSq(frame.pixel(px, py), reference) <= limit) return true
            }
        }
        return false
    }

    private fun distanceSq(argb: Int, reference: Rgb): Float {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val dr = (r - reference.r).toFloat()
        val dg = (g - reference.g).toFloat()
        val db = (b - reference.b).toFloat()
        return dr * dr + dg * dg + db * db
    }

    private fun luma(argb: Int): Float {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return 0.299f * r + 0.587f * g + 0.114f * b
    }

    private companion object {
        const val POPUP_GRID_COLS = 9
        const val POPUP_GRID_ROWS = 7
        const val POPUP_GRID_INSET = 0.08f

        /** Minimal 55% dari 63 titik grid badan popup harus krem. */
        const val POPUP_MIN_CREAM_FILL = 0.55f

        /** Minimal 20% sampel tepi ROI harus berbeda dari krem (border). */
        const val POPUP_MIN_EDGE_CONTRAST = 0.20f
        const val POPUP_EDGE_SAMPLES = 20
    }
}

/** Requires several matching frames before accepting a state change. */
class StateStabilizer(private val framesRequired: Int = 3) {

    private var confirmed: GameState? = null
    private var candidate: GameState? = null
    private var candidateCount = 0

    fun update(raw: GameState?): GameState? {
        if (raw == null) {
            candidate = null
            candidateCount = 0
            return confirmed
        }
        if (raw == confirmed) {
            candidate = null
            candidateCount = 0
            return confirmed
        }
        if (raw == candidate) {
            candidateCount++
        } else {
            candidate = raw
            candidateCount = 1
        }
        if (candidateCount >= framesRequired) {
            confirmed = raw
            candidate = null
            candidateCount = 0
        }
        return confirmed
    }

    fun reset() {
        confirmed = null
        candidate = null
        candidateCount = 0
    }
}
