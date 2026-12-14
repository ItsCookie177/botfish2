package com.fishbot.vision

/**
 * Adapter tipis untuk port Rust: satu panggilan per frame berisi semua kerja
 * vision yang dipakai `CaptureService.onFrame` — deteksi state, bite, dan bar
 * minigame. Parameter primitif (tanpa Frame/Calibration/Bitmap) supaya bisa
 * direkam rust-anything; perilakunya sama persis dengan pemanggilan langsung
 * ke [Detector].
 */
object FrameVisionPure {

    /**
     * Kalibrasi [calibration] sebagai array 34 nilai untuk [analyze].
     *
     * Layout (urutan tetap):
     * `0..2` idleColor, `3..5` waitingColor, `6..8` minigameColor,
     * `9..11` biteColor, `12` biteTolerance, `13` stateTolerance,
     * `14..17` popup (l,t,r,b), `18` popupCreamMinHits,
     * `19..21` creamColor, `22` creamTolerance,
     * `23..26` barTrack (l,t,r,b), `27` barColumnInset,
     * `28` boxLumaMargin, `29` boxGreenMargin, `30` fishLumaMargin,
     * `31` fishGreenMargin, `32` minBoxSpanRatio, `33` minBoxConfidence.
     */
    @JvmStatic
    fun calOf(calibration: Calibration): DoubleArray = doubleArrayOf(
        calibration.idleColor.r.toDouble(),
        calibration.idleColor.g.toDouble(),
        calibration.idleColor.b.toDouble(),
        calibration.waitingColor.r.toDouble(),
        calibration.waitingColor.g.toDouble(),
        calibration.waitingColor.b.toDouble(),
        calibration.minigameColor.r.toDouble(),
        calibration.minigameColor.g.toDouble(),
        calibration.minigameColor.b.toDouble(),
        calibration.biteColor.r.toDouble(),
        calibration.biteColor.g.toDouble(),
        calibration.biteColor.b.toDouble(),
        calibration.biteTolerance.toDouble(),
        calibration.stateTolerance.toDouble(),
        calibration.popup.left.toDouble(),
        calibration.popup.top.toDouble(),
        calibration.popup.right.toDouble(),
        calibration.popup.bottom.toDouble(),
        calibration.popupCreamMinHits.toDouble(),
        calibration.creamColor.r.toDouble(),
        calibration.creamColor.g.toDouble(),
        calibration.creamColor.b.toDouble(),
        calibration.creamTolerance.toDouble(),
        calibration.barTrack.left.toDouble(),
        calibration.barTrack.top.toDouble(),
        calibration.barTrack.right.toDouble(),
        calibration.barTrack.bottom.toDouble(),
        calibration.barColumnInset.toDouble(),
        calibration.boxLumaMargin.toDouble(),
        calibration.boxGreenMargin.toDouble(),
        calibration.fishLumaMargin.toDouble(),
        calibration.fishGreenMargin.toDouble(),
        calibration.minBoxSpanRatio.toDouble(),
        calibration.minBoxConfidence.toDouble(),
    )

    /**
     * [buttonRoi] kosong berarti `null` (pakai `statePoints` bawaan
     * kalibrasi), kalau tidak berisi `[left, top, right, bottom]`.
     *
     * [previousState] adalah state terkonfirmasi sebelum frame ini, dipakai
     * untuk memutuskan `readBar` seperti `CaptureService.onFrame`
     * (`readBar` saat raw atau state minigame).
     *
     * Hasil: `[rawCode, orange, boxTop, boxBottom, fishY, boxConfidence, fishConfidence]`.
     * `rawCode` = ordinal [GameState] atau `-1` saat tidak terbaca; `orange` = 1
     * saat kilau bite; `fishY` `-1.0` saat tidak ada ikan. Saat bar tidak ada,
     * `boxTop`/`boxBottom`/`fishY` = `-1` dan confidence = `0.0`.
     */
    @JvmStatic
    fun analyze(
        argb: IntArray,
        width: Int,
        height: Int,
        buttonRoi: DoubleArray,
        lastNonOrange: Int,
        previousState: Int,
        cal: DoubleArray,
    ): DoubleArray {
        require(cal.size == 34) { "cal harus 34 nilai" }
        require(buttonRoi.isEmpty() || buttonRoi.size == 4) { "buttonRoi harus 0 atau 4 nilai" }
        val frame = Frame(width, height, argb)
        val calibration = Calibration.Default.copy(
            idleColor = Rgb(cal[0].toInt(), cal[1].toInt(), cal[2].toInt()),
            waitingColor = Rgb(cal[3].toInt(), cal[4].toInt(), cal[5].toInt()),
            minigameColor = Rgb(cal[6].toInt(), cal[7].toInt(), cal[8].toInt()),
            biteColor = Rgb(cal[9].toInt(), cal[10].toInt(), cal[11].toInt()),
            biteTolerance = cal[12].toFloat(),
            stateTolerance = cal[13].toFloat(),
            popup = NormRect(
                cal[14].toFloat(),
                cal[15].toFloat(),
                cal[16].toFloat(),
                cal[17].toFloat(),
            ),
            popupCreamMinHits = cal[18].toInt(),
            creamColor = Rgb(cal[19].toInt(), cal[20].toInt(), cal[21].toInt()),
            creamTolerance = cal[22].toFloat(),
            barTrack = NormRect(
                cal[23].toFloat(),
                cal[24].toFloat(),
                cal[25].toFloat(),
                cal[26].toFloat(),
            ),
            barColumnInset = cal[27].toFloat(),
            boxLumaMargin = cal[28].toFloat(),
            boxGreenMargin = cal[29].toFloat(),
            fishLumaMargin = cal[30].toFloat(),
            fishGreenMargin = cal[31].toFloat(),
            minBoxSpanRatio = cal[32].toFloat(),
            minBoxConfidence = cal[33].toFloat(),
        )
        val roi = if (buttonRoi.isEmpty()) {
            null
        } else {
            NormRect(
                buttonRoi[0].toFloat(),
                buttonRoi[1].toFloat(),
                buttonRoi[2].toFloat(),
                buttonRoi[3].toFloat(),
            )
        }
        val detector = Detector(calibration)
        val base = detector.detectState(frame, roi)
        val orange = detector.isBite(frame, roi)
        // Sama seperti CaptureService.onFrame: oranye hanya bite saat state
        // sebelumnya WAITING; selain itu tombol oranye berarti "Lepas!".
        val raw = when {
            base == GameState.RESULT -> GameState.RESULT
            orange && lastNonOrange == GameState.WAITING.ordinal -> GameState.WAITING
            orange -> GameState.CASTING
            else -> base
        }
        val bar = if (raw == GameState.MINIGAME || previousState == GameState.MINIGAME.ordinal) {
            detector.readBar(frame)
        } else {
            null
        }
        return doubleArrayOf(
            (raw?.ordinal ?: -1).toDouble(),
            if (orange) 1.0 else 0.0,
            (bar?.boxTop ?: -1).toDouble(),
            (bar?.boxBottom ?: -1).toDouble(),
            (bar?.fishY ?: -1).toDouble(),
            (bar?.boxConfidence ?: 0f).toDouble(),
            (bar?.fishConfidence ?: 0f).toDouble(),
        )
    }
}
