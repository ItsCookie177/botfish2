package com.fishbot.control

import com.fishbot.vision.PanelKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TapFreshnessTest {

    private val result = FrameStamp(seq = 10, panel = PanelKind.RESULT, atMs = 1_000)

    @Test
    fun sameFrameWithinMaxAgeIsFresh() {
        assertTrue(TapFreshness.isFresh(result, result, nowMs = 1_200))
        assertTrue(TapFreshness.isFresh(result, result, nowMs = 1_350))
    }

    @Test
    fun staleOrFutureFrameIsRejected() {
        assertFalse(TapFreshness.isFresh(result, result, nowMs = 1_351))
        assertFalse(TapFreshness.isFresh(result, result, nowMs = 999))
    }

    @Test
    fun newerResultFrameStillAllowsTap() {
        val newer = FrameStamp(seq = 11, panel = PanelKind.RESULT, atMs = 1_050)
        assertTrue(TapFreshness.isFresh(result, newer, nowMs = 1_200))
    }

    @Test
    fun newerNonResultFrameRejectsTap() {
        for (panel in listOf(PanelKind.NONE, PanelKind.PROFILE)) {
            val newer = FrameStamp(seq = 11, panel = panel, atMs = 1_050)
            assertFalse("panel=$panel", TapFreshness.isFresh(result, newer, nowMs = 1_200))
        }
    }

    @Test
    fun missingStampRejectsTap() {
        assertFalse(TapFreshness.isFresh(null, result, nowMs = 1_200))
        assertFalse(TapFreshness.isFresh(result, null, nowMs = 1_200))
    }
}
