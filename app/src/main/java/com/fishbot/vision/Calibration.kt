package com.fishbot.vision

/**
 * Normalized rectangles/points (0..1) so the same calibration works for any
 * capture size. Values come from a stored calibration at runtime; the default
 * is measured from the reference screenshots in docs/ref.
 */
data class NormPoint(val x: Float, val y: Float)

data class NormRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    fun toPixels(frameWidth: Int, frameHeight: Int): PixelRect {
        val l = (left * (frameWidth - 1)).toInt().coerceIn(0, frameWidth - 1)
        val t = (top * (frameHeight - 1)).toInt().coerceIn(0, frameHeight - 1)
        val r = (right * (frameWidth - 1)).toInt().coerceIn(l, frameWidth - 1)
        val b = (bottom * (frameHeight - 1)).toInt().coerceIn(t, frameHeight - 1)
        return PixelRect(l, t, r, b)
    }
}

data class PixelRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left + 1
    val height: Int get() = bottom - top + 1
}

data class Rgb(val r: Int, val g: Int, val b: Int)

/**
 * All colours and ROIs used by [Detector]. The default values are sampled from
 * the reference screenshots. Only the button ROI is user-calibrated, through
 * HUD detection in the overlay; popup and bar stay fixed.
 */
data class Calibration(
    val statePoints: List<NormPoint>,
    val holdPoint: NormPoint,
    val idleColor: Rgb,
    val waitingColor: Rgb,
    val minigameColor: Rgb,
    val biteColor: Rgb,
    val biteTolerance: Float,
    val stateTolerance: Float,
    val popup: NormRect,
    val popupCreamPoints: List<NormPoint>,
    val popupCreamMinHits: Int,
    val creamColor: Rgb,
    val creamTolerance: Float,
    val profileHeaderLeft: NormRect,
    val profileHeaderRight: NormRect,
    val profileHeaderColor: Rgb,
    val profileHeaderTolerance: Float,
    val profileHeaderMinHits: Int,
    val profileScrimPoint: NormPoint,
    val castBar: NormRect,
    val castFillColor: Rgb,
    val castFillTolerance: Float,
    val castMinColumnsRatio: Float,
    val castMinFillRatio: Float,
    val barTrack: NormRect,
    val barColumnInset: Float,
    val boxLumaMargin: Float,
    val boxGreenMargin: Float,
    val fishLumaMargin: Float,
    val fishGreenMargin: Float,
    val minBoxSpanRatio: Float,
    val minBoxConfidence: Float,
    val bag: NormRect,
    val bagBorderColor: Rgb,
    val bagBorderTolerance: Float,
    val bagBorderMinRatio: Float,
    val bagTemplateMinScore: Float,
) {
    companion object {
        val Default = Calibration(
            // Six points inside the bottom-right action button, away from text.
            statePoints = listOf(
                NormPoint(0.8875f, 0.8125f),
                NormPoint(0.96875f, 0.8125f),
                NormPoint(0.925f, 0.7569f),
                NormPoint(0.925f, 0.9375f),
                NormPoint(0.9f, 0.9236f),
                NormPoint(0.95625f, 0.9236f),
            ),
            // Centre of the bottom-right action button, safe for hold/tap.
            holdPoint = NormPoint(0.9134f, 0.8139f),
            idleColor = Rgb(18, 115, 215),
            waitingColor = Rgb(137, 150, 159),
            minigameColor = Rgb(49, 123, 58),
            // Orange bite flash on the action button at the bite moment.
            biteColor = Rgb(240, 145, 112),
            biteTolerance = 60f,
            stateTolerance = 90f,
            // Cream result popup. Border color changes with rarity, so only
            // the cream background is checked (docs/ref/RESULT.jpg,
            // docs/ref/result-issue.jpg). Points stay off the art and text.
            popup = NormRect(0.28625f, 0.15972f, 0.71375f, 0.75694f),
            popupCreamPoints = listOf(
                NormPoint(0.06f, 0.06f),
                NormPoint(0.94f, 0.06f),
                NormPoint(0.06f, 0.2f),
                NormPoint(0.94f, 0.2f),
                NormPoint(0.06f, 0.5f),
                NormPoint(0.94f, 0.5f),
                NormPoint(0.06f, 0.8f),
                NormPoint(0.94f, 0.8f),
                NormPoint(0.06f, 0.88f),
                NormPoint(0.2f, 0.88f),
                NormPoint(0.5f, 0.88f),
                NormPoint(0.8f, 0.88f),
                NormPoint(0.94f, 0.88f),
            ),
            popupCreamMinHits = 10,
            creamColor = Rgb(254, 247, 229),
            creamTolerance = 30f,
            // Panel profil pemain lain (docs/ref/profile.jpg): header biru
            // lebar di kiri/kanan judul, jadi tidak boleh dianggap popup hasil.
            profileHeaderLeft = NormRect(0.315f, 0.085f, 0.425f, 0.145f),
            profileHeaderRight = NormRect(0.575f, 0.085f, 0.685f, 0.145f),
            profileHeaderColor = Rgb(11, 108, 208),
            profileHeaderTolerance = 45f,
            profileHeaderMinHits = 5,
            // Tap scrim di luar panel (kiri tengah), bukan area tombol HUD.
            profileScrimPoint = NormPoint(0.14f, 0.48f),
            // Inner track of the small casting power bar next to the character.
            castBar = NormRect(0.5278f, 0.43115f, 0.5378f, 0.54798f),
            castFillColor = Rgb(243, 191, 69),
            castFillTolerance = 55f,
            castMinColumnsRatio = 0.5f,
            castMinFillRatio = 0.1f,
            // Left vertical track of the minigame (box + fish). Box/fish are
            // found by green-excess relative to the track median, not by fixed
            // RGB, so weather/event tints do not break detection.
            barTrack = NormRect(0.6f, 0.31667f, 0.6331f, 0.81805f),
            barColumnInset = 0.25f,
            boxLumaMargin = 2f,
            boxGreenMargin = 15f,
            fishLumaMargin = 8f,
            fishGreenMargin = 10f,
            minBoxSpanRatio = 0.06f,
            minBoxConfidence = 0.4f,
            // Bag button in the hotbar (reference: docs/ref/bag-states.png).
            bag = NormRect(0.696875f, 0.840278f, 0.753125f, 0.965278f),
            bagBorderColor = Rgb(198, 79, 58),
            bagBorderTolerance = 60f,
            bagBorderMinRatio = 0.18f,
            bagTemplateMinScore = 0.72f,
        )
    }
}
