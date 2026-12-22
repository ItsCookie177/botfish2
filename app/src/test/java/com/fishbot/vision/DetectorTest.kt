package com.fishbot.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.util.zip.GZIPInputStream

class DetectorTest {

    private val detector = Detector()

    @Test
    fun detectsIdleFromReference() {
        assertEquals(GameState.IDLE, detector.detectState(frame("IDLE")))
    }

    @Test
    fun detectsWaitingFromReference() {
        assertEquals(GameState.WAITING, detector.detectState(frame("WAITING")))
    }

    @Test
    fun detectsMinigameFromReference() {
        assertEquals(GameState.MINIGAME, detector.detectState(frame("MINIGAME")))
    }

    @Test
    fun detectsOrangeBiteFlash() {
        val frame = frame("BITE")
        assertTrue(detector.isBite(frame))
        assertNull(detector.detectState(frame))
    }

    @Test
    fun readsCastFillFromReference() {
        val fill = detector.readCastFill(frame("CASTING"))
        assertNotNull(fill)
        assertTrue("fill=$fill", fill!! in 0.82f..0.97f)
    }

    @Test
    fun resultWinsOverVisibleMancingButton() {
        assertEquals(GameState.RESULT, detector.detectState(frame("RESULT")))
    }

    @Test
    fun detectsRareResultPopup() {
        assertEquals(GameState.RESULT, detector.detectState(frame("RESULT_RARE")))
    }

    @Test
    fun resultPanelClassifiedAsResult() {
        assertEquals(PanelKind.RESULT, detector.detectPanel(frame("RESULT")))
        assertEquals(PanelKind.RESULT, detector.detectPanel(frame("RESULT_RARE")))
        assertTrue(detector.isResultPopup(frame("RESULT_RARE")))
        assertEquals(PanelKind.NONE, detector.detectPanel(frame("IDLE")))
    }

    @Test
    fun fullCreamSurfaceWithoutBorderIsNotResultPopup() {
        // Dulu 13 titik krem saja sudah cukup -> layar/peta/banner krem bisa
        // dianggap RESULT. Sekarang wajib ada badan padat + kontras tepi.
        val w = 400
        val h = 180
        val cream = (0xFF shl 24) or (254 shl 16) or (247 shl 8) or 229
        val frame = Frame(w, h, IntArray(w * h) { cream })
        assertEquals(PanelKind.NONE, detector.detectPanel(frame))
        assertNull(detector.detectState(frame))
        assertFalse(detector.isResultPopup(frame))
    }

    @Test
    fun newProfilePanelsAreNotResultOrIdle() {
        for (name in listOf("PROFILE_NEW1", "PROFILE_NEW2", "PROFILE_NEW3", "PROFILE_NEW4")) {
            val frame = frame(name)
            assertEquals(name, PanelKind.PROFILE, detector.detectPanel(frame))
            assertNotNull(name, detector.detectProfile(frame))
            assertFalse(name, detector.isResultPopup(frame))
            assertNull(name, detector.detectState(frame))
        }
    }

    @Test
    fun profileCloseTargetsAreDerivedFromFrame() {
        val frame = frame("PROFILE_NEW1")
        val hit = detector.detectProfile(frame)
        assertNotNull(hit)
        val close = detector.profileClosePoint(frame, hit!!)
        // Scrim di atas tengah popup, bukan titik tetap kiri tengah.
        assertTrue("close.x=${close.x}", close.x in 0.45f..0.55f)
        assertTrue("close.y=${close.y}", close.y in 0.001f..0.05f)
        val closeButton = detector.profileCloseButtonPoint(frame)
        assertNotNull(closeButton)
        assertEquals(0.952f, closeButton!!.x, 0.02f)
        assertEquals(0.086f, closeButton.y, 0.02f)

        // Profil privat: aksi biru muda, tanpa tombol X di kanan atas.
        val privateFrame = frame("PROFILE_NEW4")
        val privateHit = detector.detectProfile(privateFrame)
        assertNotNull(privateHit)
        val privateClose = detector.profileClosePoint(privateFrame, privateHit!!)
        assertTrue("close.x=${privateClose.x}", privateClose.x in 0.45f..0.55f)
        assertTrue("close.y=${privateClose.y}", privateClose.y in 0.05f..0.15f)
        assertNull(detector.profileCloseButtonPoint(privateFrame))
    }

    @Test
    fun legacyProfileLayoutIsRejectedAsNone() {
        val frame = frame("PROFILE")
        assertEquals(PanelKind.NONE, detector.detectPanel(frame))
        assertNull(detector.detectProfile(frame))
        assertFalse(detector.isResultPopup(frame))
    }

    @Test
    fun profileCascadeRejectsNonProfileReferences() {
        for (name in listOf("IDLE", "WAITING", "MINIGAME", "RESULT", "RESULT_RARE", "BIGBITE_NORMAL", "bag-normal", "bag-full")) {
            assertNull(name, detector.detectProfile(frame(name)))
        }
    }

    @Test
    fun readsBoxAndFishFromMinigameBar() {
        val bar = detector.readBar(frame("MINIGAME"))
        assertNotNull(bar)
        val reading = bar!!
        assertTrue("boxTop=${reading.boxTop}", reading.boxTop in 85..125)
        assertTrue("boxBottom=${reading.boxBottom}", reading.boxBottom in 100..140)
        assertTrue("fishY=${reading.fishY}", (reading.fishY ?: -1) in 75..110)
        assertTrue(reading.boxTop < reading.boxBottom)
        assertTrue(reading.boxConfidence > 0.4f)
        assertTrue(reading.fishConfidence > 0.2f)
    }

    @Test
    fun stateChangeNeedsConsecutiveFrames() {
        val stabilizer = StateStabilizer(framesRequired = 3)
        assertNull(stabilizer.update(GameState.IDLE))
        assertNull(stabilizer.update(GameState.IDLE))
        assertEquals(GameState.IDLE, stabilizer.update(GameState.IDLE))

        assertEquals(GameState.IDLE, stabilizer.update(GameState.WAITING))
        assertEquals(GameState.IDLE, stabilizer.update(GameState.WAITING))
        assertEquals(GameState.WAITING, stabilizer.update(GameState.WAITING))
    }

    @Test
    fun unknownColorKeepsPreviousState() {
        val stabilizer = StateStabilizer(framesRequired = 2)
        stabilizer.update(GameState.IDLE)
        assertEquals(GameState.IDLE, stabilizer.update(GameState.IDLE))
        assertEquals(GameState.IDLE, stabilizer.update(null))
    }

    @Test
    fun readsTintedBarRegardlessOfWeather() {
        // Colours sampled from docs/ref/bar-minigame-cuaca.png (aurora, senja).
        assertTintedBar(
            syntheticBar(
                track = Rgb(25, 90, 110),
                box = Rgb(83, 152, 121),
                fish = Rgb(10, 25, 20),
            ),
        )
        assertTintedBar(
            syntheticBar(
                track = Rgb(108, 139, 124),
                box = Rgb(163, 184, 107),
                fish = Rgb(64, 49, 26),
            ),
        )
    }

    private fun assertTintedBar(frame: Frame) {
        val bar = detector.readBar(frame)
        assertNotNull(bar)
        val reading = bar!!
        val roi = Calibration.Default.barTrack.toPixels(frame.width, frame.height)
        val rows = roi.height
        val expectedBoxTop = roi.top + rows * 55 / 100
        val expectedBoxBottom = roi.top + rows * 90 / 100
        val expectedFishY = roi.top + (rows * 65 / 100 + rows * 80 / 100) / 2
        assertTrue("boxTop=${reading.boxTop}", kotlin.math.abs(reading.boxTop - expectedBoxTop) <= 4)
        assertTrue("boxBottom=${reading.boxBottom}", kotlin.math.abs(reading.boxBottom - expectedBoxBottom) <= 4)
        assertTrue("fishY=${reading.fishY}", kotlin.math.abs((reading.fishY ?: -1) - expectedFishY) <= 4)
        assertTrue(reading.boxConfidence > 0.4f)
        assertTrue(reading.fishConfidence > 0.2f)
    }

    private fun syntheticBar(track: Rgb, box: Rgb, fish: Rgb): Frame {
        val width = 120
        val height = 400
        val pixels = IntArray(width * height)
        val roi = Calibration.Default.barTrack.toPixels(width, height)
        val rows = roi.height
        val boxTop = roi.top + rows * 55 / 100
        val boxBottom = roi.top + rows * 90 / 100
        val fishTop = roi.top + rows * 65 / 100
        val fishBottom = roi.top + rows * 80 / 100
        for (y in roi.top..roi.bottom) {
            val color = when {
                y in fishTop..fishBottom -> fish
                y in boxTop..boxBottom -> box
                else -> track
            }
            val argb = (0xFF shl 24) or (color.r shl 16) or (color.g shl 8) or color.b
            for (x in roi.left..roi.right) pixels[y * width + x] = argb
        }
        return Frame(width, height, pixels)
    }

    @Test
    fun classifyHudFiveAppearancesFromReference() {
        val full = NormRect(0f, 0f, 1f, 1f)
        assertEquals(HudButton.SIAP, detector.classifyHud(frame("HUD_SIAP"), full))
        assertEquals(HudButton.LEMPAR, detector.classifyHud(frame("HUD_LEMPAR"), full))
        assertEquals(HudButton.KAIL, detector.classifyHud(frame("HUD_KAIL"), full))
        assertEquals(HudButton.MENUNGGU, detector.classifyHud(frame("HUD_MENUNGGU"), full))
        assertEquals(HudButton.ANGKAT, detector.classifyHud(frame("HUD_ANGKAT"), full))

        // Screenshot penuh memakai ROI tombol default.
        assertEquals(HudButton.SIAP, detector.classifyHud(frame("IDLE")))
        assertEquals(HudButton.MENUNGGU, detector.classifyHud(frame("WAITING")))
        assertEquals(HudButton.LEMPAR, detector.classifyHud(frame("CASTING")))
        // Tombol hijau "Tarik" saat minigame bukan salah satu dari 5 HUD aksi.
        assertNull(detector.classifyHud(frame("MINIGAME")))
    }

    @Test
    fun resultCardDetectedAcrossAllRaritiesAndLayouts() {
        for (name in listOf("RESULT", "RESULT_RARE", "RESULT_NEW1", "RESULT_NEW2", "RESULT_NEW3")) {
            assertEquals(name, PanelKind.RESULT, detector.detectPanel(frame(name)))
            assertTrue(name, detector.isResultPopup(frame(name)))
            assertEquals(name, GameState.RESULT, detector.detectState(frame(name)))
        }
    }

    @Test
    fun creamCardNeedsTextOrPillSupport() {
        val w = 400
        val h = 180
        val pixels = IntArray(w * h) { argb(30, 30, 34) }
        val roi = Calibration.Default.popup.toPixels(w, h)
        val cream = argb(254, 247, 229)
        for (y in roi.top..roi.bottom) {
            for (x in roi.left..roi.right) pixels[y * w + x] = cream
        }
        // Kartu krem polos tanpa teks/pil bukan popup hasil.
        assertEquals(PanelKind.NONE, detector.detectPanel(Frame(w, h, pixels)))

        // Jalur teks: garis gelap di pita bawah ("Tap untuk menutup").
        val textPixels = pixels.copyOf()
        val rh = (roi.bottom - roi.top).toFloat()
        val rw = (roi.right - roi.left).toFloat()
        val textLeft = roi.left + (0.35f * rw).toInt()
        val textRight = roi.right - (0.35f * rw).toInt()
        val dark = argb(70, 60, 52)
        for (frac in listOf(0.83f, 0.86f, 0.89f)) {
            val y = roi.top + (frac * rh).toInt()
            for (x in textLeft..textRight) textPixels[y * w + x] = dark
        }
        assertEquals(PanelKind.RESULT, detector.detectPanel(Frame(w, h, textPixels)))

        // Jalur pil: pita berwarna menempel tepi atas kartu.
        val pillPixels = pixels.copyOf()
        val pillTop = (roi.top - 0.10f * rh).toInt().coerceAtLeast(0)
        val pillBottom = roi.top + (0.02f * rh).toInt()
        val pillLeft = roi.left + (0.30f * rw).toInt()
        val pillRight = roi.right - (0.30f * rw).toInt()
        val pill = argb(230, 170, 40)
        for (y in pillTop..pillBottom) {
            for (x in pillLeft..pillRight) pillPixels[y * w + x] = pill
        }
        assertEquals(PanelKind.RESULT, detector.detectPanel(Frame(w, h, pillPixels)))
    }

    private fun argb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private fun frame(name: String): Frame {
        // ARGB fixtures generated from docs/ref/*.jpg: fixture lama 400x180
        // (nearest neighbor), panel profil baru 800x360 (LANCZOS, ukuran capture).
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
