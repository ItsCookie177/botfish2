package com.fishbot.ui.release

import com.fishbot.vision.Calibration
import com.fishbot.vision.NormRect
import org.junit.Assert.assertEquals
import org.junit.Test

class CalibrationRoiTest {

    @Test
    fun defaultRoisMatchDetectorDefaults() {
        val mapped = CalibrationRoi().toCalibration()
        assertRectEquals("popup", Calibration.Default.popup, mapped.popup)
        assertRectEquals("castBar", Calibration.Default.castBar, mapped.castBar)
        assertRectEquals("barTrack", Calibration.Default.barTrack, mapped.barTrack)
        assertEquals(Calibration.Default.creamColor, mapped.creamColor)
        assertEquals(Calibration.Default.creamTolerance, mapped.creamTolerance, 0f)
    }

    @Test
    fun storedRoisOverridePopupCastAndBarOnly() {
        val base = Calibration.Default.copy(creamTolerance = 12f)
        val mapped = CalibrationRoi(
            popup = Roi(20f, 10f, 50f, 40f),
            bar = Roi(55f, 30f, 5f, 50f),
            castBar = Roi(40f, 40f, 2f, 10f),
            button = Roi(80f, 60f, 15f, 20f),
            bag = Roi(70f, 80f, 5f, 10f),
        ).toCalibration(base)

        assertRectEquals("popup", NormRect(0.2f, 0.1f, 0.7f, 0.5f), mapped.popup)
        assertRectEquals("barTrack", NormRect(0.55f, 0.3f, 0.6f, 0.8f), mapped.barTrack)
        assertRectEquals("castBar", NormRect(0.4f, 0.4f, 0.42f, 0.5f), mapped.castBar)
        assertEquals(12f, mapped.creamTolerance, 0f)
        assertEquals(Calibration.Default.idleColor, mapped.idleColor)
        assertEquals(Calibration.Default.bag, mapped.bag)
    }

    private fun assertRectEquals(label: String, expected: NormRect, actual: NormRect) {
        assertEquals("$label.left", expected.left, actual.left, 1e-5f)
        assertEquals("$label.top", expected.top, actual.top, 1e-5f)
        assertEquals("$label.right", expected.right, actual.right, 1e-5f)
        assertEquals("$label.bottom", expected.bottom, actual.bottom, 1e-5f)
    }
}
