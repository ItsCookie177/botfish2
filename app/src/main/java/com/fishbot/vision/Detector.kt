package com.fishbot.vision

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import java.util.Arrays

/** Bounding box tombol-tombol jangkar panel profil yang terdeteksi. */
data class ProfileHit(
    val blue: PixelRect,
    val lainnya: PixelRect,
    val tambah: PixelRect,
    val ajak: PixelRect,
)

/**
 * Pure-Kotlin detector over [Frame]. No Android classes so it can be unit
 * tested with the reference screenshots in docs/ref.
 *
 * Scratch buffer dipakai ulang tiap frame; satu instance hanya untuk satu
 * thread (thread capture).
 */
class Detector(private val calibration: Calibration = Calibration.Default) {

    private var profileMask = BooleanArray(0)
    private var maskScratch = BooleanArray(0)
    private var seenScratch = BooleanArray(0)
    private var stackScratch = IntArray(0)
    private var rowLScratch = FloatArray(0)
    private var rowGScratch = FloatArray(0)
    private var sortScratch = FloatArray(0)

    private fun profileMaskFor(size: Int): BooleanArray {
        if (profileMask.size < size) profileMask = BooleanArray(size)
        Arrays.fill(profileMask, 0, size, false)
        return profileMask
    }

    private fun maskFor(size: Int): BooleanArray {
        if (maskScratch.size < size) maskScratch = BooleanArray(size)
        Arrays.fill(maskScratch, 0, size, false)
        return maskScratch
    }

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
     * Panel modal di tengah layar. Profil dicek lebih dulu lewat cascade
     * tombol (tanpa bergantung header/statistik/kartu), lalu layout profil
     * lama ditolak, sisanya baru popup hasil berbasis badan krem.
     */
    fun detectPanel(frame: Frame): PanelKind {
        if (detectProfile(frame) != null) return PanelKind.PROFILE
        if (isLegacyProfilePanel(frame)) return PanelKind.NONE
        if (!hasCreamPopupBody(frame)) return PanelKind.NONE
        return PanelKind.RESULT
    }

    fun isResultPopup(frame: Frame): Boolean = detectPanel(frame) == PanelKind.RESULT

    /**
     * Cascade ringan panel profil baru: jangkar biru "Lihat profil", lalu
     * tombol krem "Lainnya" di kanannya (diverifikasi lewat border tan karena
     * fill krem tombol nyaris sama dengan badan panel), lalu pasangan krem
     * "Tambah teman | Ajak Duel" di atas baris bawah. Semua jarak/ukuran
     * dihitung relatif terhadap tinggi jangkar biru dan lebar konten.
     */
    fun detectProfile(frame: Frame): ProfileHit? {
        val w = frame.width
        val h = frame.height
        val stride = PROFILE_DOWNSCALE
        val dw = w / stride
        val dh = h / stride
        if (dw <= 0 || dh <= 0) return null

        val blueLimit = calibration.profileBlueTolerance * calibration.profileBlueTolerance
        val altLimit = calibration.profileBlueAltTolerance * calibration.profileBlueAltTolerance
        val downMask = profileMaskFor(dw * dh)
        for (yy in 0 until dh) {
            val sy = yy * stride
            for (xx in 0 until dw) {
                val sx = xx * stride
                val px = frame.pixel(sx, sy)
                if (distanceSq(px, calibration.profileBlueColor) <= blueLimit ||
                    distanceSq(px, calibration.profileBlueAltColor) <= altLimit
                ) {
                    downMask[yy * dw + xx] = true
                }
            }
        }
        val downComponents = components(downMask, dw, dh, MIN_BLUE_DOWN_PIXELS)
        for (comp in downComponents) {
            val mappedLeft = comp.left * stride
            val mappedTop = comp.top * stride
            val mappedRight = comp.right * stride + stride - 1
            val mappedBottom = comp.bottom * stride + stride - 1
            val mappedWidth = mappedRight - mappedLeft + 1
            val mappedHeight = mappedBottom - mappedTop + 1
            if (mappedWidth < PROFILE_MIN_BLUE_WIDTH * w ||
                mappedWidth > PROFILE_MAX_BLUE_WIDTH * w ||
                mappedHeight < PROFILE_MIN_BLUE_HEIGHT * h ||
                mappedHeight > PROFILE_MAX_BLUE_HEIGHT * h ||
                mappedWidth.toFloat() / mappedHeight < PROFILE_MIN_BLUE_ASPECT
            ) {
                continue
            }
            val mappedCenterY = (mappedTop + mappedBottom) / 2f
            if (mappedCenterY < PROFILE_MIN_BLUE_CENTER_Y * h ||
                mappedCenterY > PROFILE_MAX_BLUE_CENTER_Y * h
            ) {
                continue
            }
            if (comp.fill < PROFILE_MIN_BLUE_DOWN_FILL) continue

            val refineLeft = max(0, mappedLeft - stride)
            val refineTop = max(0, mappedTop - stride)
            val refineRight = minOf(w - 1, mappedRight + stride)
            val refineBottom = minOf(h - 1, mappedBottom + stride)
            val refined = colorComponents(
                frame = frame,
                left = refineLeft,
                top = refineTop,
                right = refineRight,
                bottom = refineBottom,
                reference = calibration.profileBlueColor,
                limit = blueLimit,
                minPixels = MIN_BLUE_REFINE_PIXELS,
                altReference = calibration.profileBlueAltColor,
                altLimit = altLimit,
            )
            for (blue in refined) {
                if (blue.width < PROFILE_MIN_BLUE_WIDTH * w ||
                    blue.width > PROFILE_MAX_BLUE_WIDTH * w ||
                    blue.height < PROFILE_MIN_BLUE_HEIGHT * h ||
                    blue.height > PROFILE_MAX_BLUE_HEIGHT * h ||
                    blue.width.toFloat() / blue.height < PROFILE_MIN_BLUE_ASPECT ||
                    blue.fill < PROFILE_MIN_BLUE_FILL
                ) {
                    continue
                }
                val anchorCenterY = (blue.top + blue.bottom) / 2f
                if (anchorCenterY < PROFILE_MIN_BLUE_CENTER_Y * h ||
                    anchorCenterY > PROFILE_MAX_BLUE_CENTER_Y * h
                ) {
                    continue
                }
                val lainnya = findProfileLainnya(frame, blue) ?: continue
                val pair = findProfileUpperPair(frame, blue, lainnya) ?: continue
                return ProfileHit(
                    blue = blue.toPixelRect(),
                    lainnya = lainnya.toPixelRect(),
                    tambah = pair.first.toPixelRect(),
                    ajak = pair.second.toPixelRect(),
                )
            }
        }
        return null
    }

    /** Titik scrim aman di atas tengah popup, relatif terhadap bbox popup. */
    fun profileClosePoint(frame: Frame, hit: ProfileHit): NormPoint {
        val contentCenterX = (hit.blue.left + hit.lainnya.right) * 0.5f
        val popupTop = findProfilePopupTop(frame, hit)
        val yPx = if (popupTop != null) {
            max(1f, popupTop * 0.5f)
        } else {
            val popupHeight = hit.blue.height.toFloat()
            val bottomEstimate = hit.blue.bottom + 0.27f * popupHeight
            val topEstimate = (frame.height - 1) - bottomEstimate
            max(1f, topEstimate * 0.5f)
        }
        val nx = (contentCenterX / (frame.width - 1)).coerceIn(0f, 1f)
        val ny = (yPx / (frame.height - 1)).coerceIn(0f, 1f)
        return NormPoint(nx, ny)
    }

    /** Fallback kedua: pusat tombol X dialog utama di kanan atas, dideteksi dari warna maroon gelapnya. */
    fun profileCloseButtonPoint(frame: Frame): NormPoint? {
        val w = frame.width
        val h = frame.height
        val limit = calibration.profileCloseTolerance * calibration.profileCloseTolerance
        val left = (0.85f * w).toInt()
        val right = w - 1
        val top = (0.01f * h).toInt()
        val bottom = (0.18f * h).toInt()
        val components = colorComponents(
            frame = frame,
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            reference = calibration.profileCloseColor,
            limit = limit,
            minPixels = MIN_CLOSE_PIXELS,
        )
        for (component in components) {
            if (component.width < 0.025f * w || component.width > 0.08f * w) continue
            if (component.height < 0.06f * h || component.height > 0.14f * h) continue
            val aspect = component.width.toFloat() / component.height
            if (aspect < 0.65f || aspect > 1.5f) continue
            if (component.fill < MIN_CLOSE_FILL) continue
            val cx = (component.left + component.right) * 0.5f
            val cy = (component.top + component.bottom) * 0.5f
            return NormPoint(
                x = (cx / (w - 1)).coerceIn(0f, 1f),
                y = (cy / (h - 1)).coerceIn(0f, 1f),
            )
        }
        return null
    }

    private fun findProfileLainnya(frame: Frame, blue: Component): Component? {
        val height = blue.height.toFloat()
        val limit = calibration.profileTanTolerance * calibration.profileTanTolerance
        val components = colorComponents(
            frame = frame,
            left = blue.right + (0.02f * height).toInt(),
            top = blue.top - (0.35f * height).toInt(),
            right = blue.right + (3.4f * height).toInt(),
            bottom = blue.bottom + (0.35f * height).toInt(),
            reference = calibration.profileTanColor,
            limit = limit,
            minPixels = MIN_TAN_PIXELS,
        )
        val blueCenterY = (blue.top + blue.bottom) * 0.5f
        for (component in components) {
            if (component.width < 2.0f * height || component.width > 3.1f * height) continue
            if (component.height < 0.78f * height || component.height > 1.30f * height) continue
            val gap = component.left - blue.right
            if (gap < 0.05f * height || gap > 0.45f * height) continue
            val centerY = (component.top + component.bottom) * 0.5f
            if (abs(centerY - blueCenterY) > 0.18f * height) continue
            return component
        }
        return null
    }

    private fun findProfileUpperPair(
        frame: Frame,
        blue: Component,
        lainnya: Component,
    ): Pair<Component, Component>? {
        val height = blue.height.toFloat()
        val contentWidth = lainnya.right - blue.left + 1
        val limit = calibration.profileTanTolerance * calibration.profileTanTolerance
        val candidates = colorComponents(
            frame = frame,
            left = blue.left - (0.15f * height).toInt(),
            top = blue.top - (2.2f * height).toInt(),
            right = lainnya.right + (0.15f * height).toInt(),
            bottom = blue.top - (0.02f * height).toInt(),
            reference = calibration.profileTanColor,
            limit = limit,
            minPixels = MIN_UPPER_TAN_PIXELS,
        ).filter { component ->
            val leftMin = blue.left - 0.15f * height
            val rightMax = lainnya.right + 0.15f * height
            val verticalGap = blue.top - component.bottom
            component.width >= 0.32f * contentWidth &&
                component.width <= 0.53f * contentWidth &&
                component.height >= 0.65f * height &&
                component.height <= 1.30f * height &&
                component.bottom < blue.top &&
                component.left >= leftMin &&
                component.left <= rightMax &&
                component.right >= leftMin &&
                component.right <= rightMax &&
                verticalGap >= 0.04f * height &&
                verticalGap <= 2.1f * height
        }
        for (leftButton in candidates) {
            for (rightButton in candidates) {
                if (leftButton === rightButton || leftButton.left >= rightButton.left) continue
                val gap = rightButton.left - leftButton.right - 1
                if (gap < 0.05f * height || gap > 0.45f * height) continue
                if (abs(leftButton.top - rightButton.top) > 0.20f * height ||
                    abs(leftButton.bottom - rightButton.bottom) > 0.20f * height ||
                    abs(leftButton.left - blue.left) > 0.12f * height ||
                    abs(rightButton.right - lainnya.right) > 0.12f * height
                ) {
                    continue
                }
                return leftButton to rightButton
            }
        }
        return null
    }

    private fun findProfilePopupTop(frame: Frame, hit: ProfileHit): Int? {
        val contentLeft = hit.blue.left
        val contentRight = hit.lainnya.right
        if (contentRight <= contentLeft) return null
        val inset = (contentRight - contentLeft) * 0.05f
        val xStart = contentLeft + inset
        val xEnd = contentRight - inset
        val limit = calibration.profileTanTolerance * calibration.profileTanTolerance
        for (y in 0 until hit.blue.top) {
            var hits = 0
            for (i in 0..8) {
                val x = (xStart + (xEnd - xStart) * i / 8f)
                    .toInt()
                    .coerceIn(0, frame.width - 1)
                if (distanceSq(frame.pixel(x, y), calibration.profileTanColor) <= limit) {
                    hits++
                }
            }
            if (hits >= PROFILE_TOP_MIN_HITS) return y
        }
        return null
    }

    /** Connected components on a mask with 4-neighbour flood fill. */
    private fun components(
        mask: BooleanArray,
        width: Int,
        height: Int,
        minPixels: Int,
    ): List<Component> {
        val size = mask.size
        if (seenScratch.size < size) seenScratch = BooleanArray(size)
        if (stackScratch.size < size) stackScratch = IntArray(size)
        val seen = seenScratch
        val stack = stackScratch
        Arrays.fill(seen, 0, size, false)
        val result = ArrayList<Component>()
        for (y in 0 until height) {
            for (x in 0 until width) {
                val start = y * width + x
                if (!mask[start] || seen[start]) continue
                var top = 0
                stack[top++] = start
                seen[start] = true
                var count = 0
                var minX = x
                var maxX = x
                var minY = y
                var maxY = y
                while (top > 0) {
                    val index = stack[--top]
                    count++
                    val cy = index / width
                    val cx = index - cy * width
                    if (cx < minX) minX = cx
                    if (cx > maxX) maxX = cx
                    if (cy < minY) minY = cy
                    if (cy > maxY) maxY = cy
                    if (cx > 0) {
                        val next = index - 1
                        if (mask[next] && !seen[next]) {
                            seen[next] = true
                            stack[top++] = next
                        }
                    }
                    if (cx + 1 < width) {
                        val next = index + 1
                        if (mask[next] && !seen[next]) {
                            seen[next] = true
                            stack[top++] = next
                        }
                    }
                    if (cy > 0) {
                        val next = index - width
                        if (mask[next] && !seen[next]) {
                            seen[next] = true
                            stack[top++] = next
                        }
                    }
                    if (cy + 1 < height) {
                        val next = index + width
                        if (mask[next] && !seen[next]) {
                            seen[next] = true
                            stack[top++] = next
                        }
                    }
                }
                if (count >= minPixels) {
                    result.add(Component(count, minX, minY, maxX, maxY))
                }
            }
        }
        return result.sortedWith(compareByDescending { it.pixels })
    }

    private fun colorComponents(
        frame: Frame,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        reference: Rgb,
        limit: Float,
        minPixels: Int,
        altReference: Rgb? = null,
        altLimit: Float = 0f,
    ): List<Component> {
        val x0 = left.coerceIn(0, frame.width - 1)
        val y0 = top.coerceIn(0, frame.height - 1)
        val x1 = right.coerceIn(0, frame.width - 1)
        val y1 = bottom.coerceIn(0, frame.height - 1)
        if (x0 > x1 || y0 > y1) return emptyList()
        val rw = x1 - x0 + 1
        val rh = y1 - y0 + 1
        val mask = maskFor(rw * rh)
        for (yy in 0 until rh) {
            val row = (y0 + yy) * frame.width + x0
            for (xx in 0 until rw) {
                val px = frame.argb[row + xx]
                if (distanceSq(px, reference) <= limit ||
                    (altReference != null && distanceSq(px, altReference) <= altLimit)
                ) {
                    mask[yy * rw + xx] = true
                }
            }
        }
        return components(mask, rw, rh, minPixels).map { component ->
            Component(
                pixels = component.pixels,
                left = x0 + component.left,
                top = y0 + component.top,
                right = x0 + component.right,
                bottom = y0 + component.bottom,
            )
        }
    }

    private data class Component(
        val pixels: Int,
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
    ) {
        val width: Int get() = right - left + 1
        val height: Int get() = bottom - top + 1
        val fill: Float get() = pixels.toFloat() / (width * height)
        fun toPixelRect(): PixelRect = PixelRect(left, top, right, bottom)
    }

    /**
     * Kartu hasil = panel krem besar di tengah (warna outline bebas). Skor
     * gabungan, bukan satu sinyal:
     * 1) rasio krem di badan dalam (outline & pil diabaikan lewat inset),
     * 2) teks "Tap untuk menutup" di pita bawah kartu (baris gelap di atas
     *    latar krem),
     * 3) pil rarity membulat berwarna di pita tepi atas kartu.
     */
    private fun hasCreamPopupBody(frame: Frame): Boolean {
        val roi = calibration.popup.toPixels(frame.width, frame.height)
        if (roi.width < 8 || roi.height < 8) return false
        val rw = (roi.right - roi.left).toFloat()
        val rh = (roi.bottom - roi.top).toFloat()
        val creamLimit = calibration.creamTolerance * calibration.creamTolerance
        fun creamAt(x: Int, y: Int): Boolean =
            distanceSq(frame.pixel(x, y), calibration.creamColor) <= creamLimit
        fun sampleX(frac: Float): Int =
            (roi.left + frac * rw).roundToInt().coerceIn(0, frame.width - 1)
        fun sampleY(frac: Float): Int =
            (roi.top + frac * rh).roundToInt().coerceIn(0, frame.height - 1)

        // Badan krem: inset kiri/kanan 7%, atas 12% (lewati outline + pil),
        // bawah 6% (lewati outline bawah).
        var creamHits = 0
        var creamTotal = 0
        val bx0 = 0.07f
        val bx1 = 1f - 0.07f
        val by0 = 0.12f
        val by1 = 1f - 0.06f
        for (iy in 0 until POPUP_BODY_ROWS) {
            val y = sampleY(by0 + (by1 - by0) * (iy + 0.5f) / POPUP_BODY_ROWS)
            for (ix in 0 until POPUP_BODY_COLS) {
                val x = sampleX(bx0 + (bx1 - bx0) * (ix + 0.5f) / POPUP_BODY_COLS)
                creamTotal++
                if (creamAt(x, y)) creamHits++
            }
        }
        val creamRatio = creamHits.toFloat() / maxOf(1, creamTotal)
        if (creamRatio < POPUP_MIN_CREAM_RATIO) return false

        // Teks "Tap untuk menutup": baris berisi teks gelap di atas krem.
        var textRows = 0
        val tx0 = 0.24f
        val tx1 = 1f - 0.24f
        val ty0 = 0.78f
        val ty1 = 1f - 0.02f
        for (iy in 0 until POPUP_TEXT_ROWS) {
            val y = sampleY(ty0 + (ty1 - ty0) * (iy + 0.5f) / POPUP_TEXT_ROWS)
            var creamRow = 0
            var darkRow = 0
            for (ix in 0 until POPUP_TEXT_COLS) {
                val x = sampleX(tx0 + (tx1 - tx0) * (ix + 0.5f) / POPUP_TEXT_COLS)
                val argb = frame.pixel(x, y)
                if (distanceSq(argb, calibration.creamColor) <= creamLimit) {
                    creamRow++
                } else if (luma(argb) < POPUP_TEXT_DARK_LUMA) {
                    darkRow++
                }
            }
            if (creamRow >= POPUP_TEXT_COLS * 0.25f && darkRow >= 2) textRows++
        }
        val textNorm = minOf(1f, textRows / 4f)

        // Pil rarity membulat yang menempel di tepi atas kartu.
        var bestRun = 0
        var run = 0
        val px0 = 0.22f
        val px1 = 1f - 0.22f
        val py0 = -0.22f
        val py1 = 0.04f
        for (iy in 0 until POPUP_PILL_ROWS) {
            val y = sampleY(py0 + (py1 - py0) * (iy + 0.5f) / POPUP_PILL_ROWS)
            var colored = 0
            for (ix in 0 until POPUP_PILL_COLS) {
                val x = sampleX(px0 + (px1 - px0) * (ix + 0.5f) / POPUP_PILL_COLS)
                val argb = frame.pixel(x, y)
                if (distanceSq(argb, calibration.creamColor) <= creamLimit) continue
                val r = ((argb ushr 16) and 0xFF) / 255f
                val g = ((argb ushr 8) and 0xFF) / 255f
                val b = (argb and 0xFF) / 255f
                val mx = maxOf(r, g, b)
                val mn = minOf(r, g, b)
                val sat = if (mx <= 0f) 0f else (mx - mn) / mx
                if (sat > 0.22f && mx > 0.35f) colored++
            }
            if (colored >= POPUP_PILL_COLS * 0.5f) {
                run++
                if (run > bestRun) bestRun = run
            } else {
                run = 0
            }
        }
        val pillNorm = minOf(1f, bestRun / 4f)

        val support = maxOf(textNorm, pillNorm)
        if (support < POPUP_MIN_SUPPORT) return false
        val creamNorm = ((creamRatio - POPUP_MIN_CREAM_RATIO) /
            (1f - POPUP_MIN_CREAM_RATIO)).coerceIn(0f, 1f)
        val score = POPUP_CREAM_WEIGHT * creamNorm + (1f - POPUP_CREAM_WEIGHT) * support
        return score >= POPUP_MIN_SCORE
    }

    /**
     * Klasifikasi 5 tampilan tombol HUD aksi (docs/ref/HUD-color-sequence.jpg)
     * dari warna HSV dominan di lingkaran tombol + massa terang di pusat:
     * - SIAP: biru, ring krem, ikon pancing + teks + busur ungu/oranye;
     * - LEMPAR: oranye ("Lepas!");
     * - KAIL: biru polos dengan tiga titik putih kecil, tanpa busur;
     * - MENUNGGU: abu-abu ("Angkat");
     * - ANGKAT: salmon/merah muda ("Strike!").
     */
    fun classifyHud(frame: Frame, buttonRoi: NormRect? = null): HudButton? {
        val roi = (buttonRoi ?: HUD_DEFAULT_BUTTON_ROI).toPixels(frame.width, frame.height)
        if (roi.width < 6 || roi.height < 6) return null
        val cx = (roi.left + roi.right) * 0.5f
        val cy = (roi.top + roi.bottom) * 0.5f
        val radius = minOf(roi.width, roi.height) * 0.5f
        if (radius <= 0f) return null
        val outer = radius * 0.95f
        val center = radius * 0.45f
        val arcInner = radius * 0.5f
        val outerSq = outer * outer
        val centerSq = center * center
        val arcInnerSq = arcInner * arcInner
        val arcTop = -radius * 0.15f
        val step = maxOf(1f, radius / HUD_SAMPLE_DIV)

        var total = 0
        var white = 0
        var grey = 0
        var blue = 0
        var orange = 0
        var salmon = 0
        var centerTotal = 0
        var centerLight = 0
        var arcTotal = 0
        var arcColored = 0

        var x = cx - radius
        while (x <= cx + radius) {
            val px = x.roundToInt().coerceIn(0, frame.width - 1)
            var y = cy - radius
            while (y <= cy + radius) {
                val py = y.roundToInt().coerceIn(0, frame.height - 1)
                val dx = x - cx
                val dy = y - cy
                val dSq = dx * dx + dy * dy
                if (dSq <= outerSq) {
                    val argb = frame.pixel(px, py)
                    val r = ((argb ushr 16) and 0xFF) / 255f
                    val g = ((argb ushr 8) and 0xFF) / 255f
                    val b = (argb and 0xFF) / 255f
                    val mx = maxOf(r, g, b)
                    val mn = minOf(r, g, b)
                    val delta = mx - mn
                    val sat = if (mx <= 0f) 0f else delta / mx
                    val value = mx
                    val rawHue = if (delta <= 0f) {
                        0f
                    } else if (mx == r) {
                        60f * (((g - b) / delta) % 6f)
                    } else if (mx == g) {
                        60f * ((b - r) / delta + 2f)
                    } else {
                        60f * ((r - g) / delta + 4f)
                    }
                    val hue = if (rawHue < 0f) rawHue + 360f else rawHue
                    total++
                    when {
                        sat < 0.15f && value > 0.80f -> white++
                        sat <= 0.22f && value > 0.25f -> grey++
                        hue in 195f..235f && sat > 0.40f && value > 0.30f -> blue++
                        hue >= 20f && hue <= 48f && sat > 0.35f && value > 0.70f -> orange++
                        hue >= 4f && hue < 20f && sat > 0.25f && value > 0.65f -> salmon++
                    }
                    if (dSq <= centerSq) {
                        centerTotal++
                        if (sat < 0.22f && value > 0.78f) centerLight++
                    }
                    if (dy < arcTop && dSq >= arcInnerSq && dSq <= outerSq) {
                        arcTotal++
                        val purple = hue in 250f..335f && sat > 0.25f && value > 0.30f
                        val warm = hue in 15f..50f && sat > 0.40f && value > 0.60f
                        if (purple || warm) arcColored++
                    }
                }
                y += step
            }
            x += step
        }
        if (total == 0) return null
        val count = total.toFloat()
        val orangeFrac = orange / count
        val salmonFrac = salmon / count
        val blueFrac = blue / count
        val greyFill = (grey + white) / count
        val centerFrac = if (centerTotal > 0) centerLight / centerTotal.toFloat() else 0f
        val arcFrac = if (arcTotal > 0) arcColored / arcTotal.toFloat() else 0f
        return when {
            orangeFrac >= HUD_MIN_COLOR -> HudButton.LEMPAR
            salmonFrac >= HUD_MIN_COLOR -> HudButton.ANGKAT
            greyFill >= HUD_MIN_COLOR && greyFill >= blueFrac -> HudButton.MENUNGGU
            blueFrac >= HUD_MIN_BLUE -> {
                if (centerFrac >= HUD_SIAP_MIN_CENTER || arcFrac >= HUD_SIAP_MIN_ARC) {
                    HudButton.SIAP
                } else {
                    HudButton.KAIL
                }
            }
            else -> null
        }
    }

    private fun isLegacyProfilePanel(frame: Frame): Boolean {
        val left = colorGridHits(
            frame,
            calibration.legacyProfileHeaderLeft,
            calibration.legacyProfileHeaderColor,
            calibration.legacyProfileHeaderTolerance,
        )
        if (left < calibration.legacyProfileHeaderMinHits) return false
        val right = colorGridHits(
            frame,
            calibration.legacyProfileHeaderRight,
            calibration.legacyProfileHeaderColor,
            calibration.legacyProfileHeaderTolerance,
        )
        return right >= calibration.legacyProfileHeaderMinHits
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
        if (rowLScratch.size < rows) {
            rowLScratch = FloatArray(rows)
            rowGScratch = FloatArray(rows)
            sortScratch = FloatArray(rows)
        }
        val rowL = rowLScratch
        val rowG = rowGScratch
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
        val medianL = median(rowL, rows)
        val medianG = median(rowG, rows)

        var boxFirst = -1
        var boxLast = -1
        var boxCount = 0
        var fishRunStart = -1
        var fishBestStart = -1
        var fishBestLen = 0
        for (i in 0 until rows) {
            val l = rowL[i]
            val g = rowG[i]
            if (l > medianL + calibration.boxLumaMargin &&
                g > medianG + calibration.boxGreenMargin
            ) {
                boxCount++
                if (boxFirst < 0) boxFirst = i
                boxLast = i
            }
            if (l < medianL - calibration.fishLumaMargin &&
                g < medianG - calibration.fishGreenMargin
            ) {
                if (fishRunStart < 0) fishRunStart = i
            } else if (fishRunStart >= 0) {
                val len = i - fishRunStart
                if (len > fishBestLen) {
                    fishBestLen = len
                    fishBestStart = fishRunStart
                }
                fishRunStart = -1
            }
        }
        if (fishRunStart >= 0) {
            val len = rows - fishRunStart
            if (len > fishBestLen) {
                fishBestLen = len
                fishBestStart = fishRunStart
            }
        }

        if (boxFirst < 0) return null
        val boxSpan = boxLast - boxFirst + 1
        if (boxSpan < roi.height * calibration.minBoxSpanRatio) return null
        val boxConfidence = boxCount.toFloat() / boxSpan
        if (boxConfidence < calibration.minBoxConfidence) return null

        // The fish is one contiguous dark blob; the box can wrap around it, so
        // the box keeps its full first..last extent while the fish uses its run.
        return BarReading(
            boxTop = roi.top + boxFirst,
            boxBottom = roi.top + boxLast,
            fishY = if (fishBestLen > 0) {
                roi.top + fishBestStart + (fishBestLen - 1) / 2
            } else {
                null
            },
            boxConfidence = boxConfidence,
            // ponytail: a contiguous run is either the fish or nothing, so the
            // only honest confidence is presence. Add a margin score if needed.
            fishConfidence = if (fishBestLen > 0) 1f else 0f,
        )
    }

    private fun median(values: FloatArray, size: Int): Float {
        if (sortScratch.size < size) sortScratch = FloatArray(size)
        System.arraycopy(values, 0, sortScratch, 0, size)
        Arrays.sort(sortScratch, 0, size)
        return sortScratch[size / 2]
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
        const val POPUP_BODY_COLS = 40
        const val POPUP_BODY_ROWS = 28
        /** Minimal 40% badan dalam kartu (setelah inset outline/pil) krem. */
        const val POPUP_MIN_CREAM_RATIO = 0.40f
        const val POPUP_TEXT_ROWS = 14
        const val POPUP_TEXT_COLS = 56
        const val POPUP_TEXT_DARK_LUMA = 170f
        const val POPUP_PILL_ROWS = 12
        const val POPUP_PILL_COLS = 40
        /** Minimal dukungan teks/pil (0..1) supaya kartu krem polos ditolak. */
        const val POPUP_MIN_SUPPORT = 0.25f
        const val POPUP_CREAM_WEIGHT = 0.65f
        const val POPUP_MIN_SCORE = 0.45f

        val HUD_DEFAULT_BUTTON_ROI = NormRect(0.844f, 0.65f, 0.988f, 0.97f)
        const val HUD_SAMPLE_DIV = 36f
        const val HUD_MIN_COLOR = 0.35f
        const val HUD_MIN_BLUE = 0.40f
        const val HUD_SIAP_MIN_CENTER = 0.045f
        const val HUD_SIAP_MIN_ARC = 0.08f

        // Cascade panel profil; semua rasio relatif terhadap frame/jangkar.
        const val PROFILE_DOWNSCALE = 4
        const val MIN_BLUE_DOWN_PIXELS = 15
        const val MIN_BLUE_REFINE_PIXELS = 5
        const val PROFILE_MIN_BLUE_WIDTH = 0.30f
        const val PROFILE_MAX_BLUE_WIDTH = 0.75f
        const val PROFILE_MIN_BLUE_HEIGHT = 0.06f
        const val PROFILE_MAX_BLUE_HEIGHT = 0.14f
        const val PROFILE_MIN_BLUE_ASPECT = 6f
        const val PROFILE_MIN_BLUE_CENTER_Y = 0.50f
        const val PROFILE_MAX_BLUE_CENTER_Y = 0.99f
        const val PROFILE_MIN_BLUE_DOWN_FILL = 0.55f
        const val PROFILE_MIN_BLUE_FILL = 0.60f
        const val MIN_TAN_PIXELS = 15
        const val MIN_UPPER_TAN_PIXELS = 40
        const val MIN_CLOSE_PIXELS = 20
        const val MIN_CLOSE_FILL = 0.5f
        const val PROFILE_TOP_MIN_HITS = 5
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
