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

    @Test
    fun bigBiteSameFrameFreshAndStaleRejected() {
        val tap = FrameStamp(seq = 20, panel = PanelKind.NONE, atMs = 1_000)
        assertTrue(TapFreshness.isBigBiteFresh(tap, tap, true, nowMs = 1_200))
        assertFalse(TapFreshness.isBigBiteFresh(tap, tap, true, nowMs = 1_351))
    }

    @Test
    fun bigBiteNewerFrameMustStillShowIcon() {
        val tap = FrameStamp(seq = 20, panel = PanelKind.NONE, atMs = 1_000)
        val newer = FrameStamp(seq = 21, panel = PanelKind.NONE, atMs = 1_050)
        assertTrue(TapFreshness.isBigBiteFresh(tap, newer, true, nowMs = 1_200))
        assertFalse(TapFreshness.isBigBiteFresh(tap, newer, false, nowMs = 1_200))
    }

    @Test
    fun bigBiteMissingOrOlderStampsRejectTap() {
        val tap = FrameStamp(seq = 20, panel = PanelKind.NONE, atMs = 1_000)
        val older = FrameStamp(seq = 19, panel = PanelKind.NONE, atMs = 990)
        assertFalse(TapFreshness.isBigBiteFresh(null, tap, true, nowMs = 1_200))
        assertFalse(TapFreshness.isBigBiteFresh(tap, null, true, nowMs = 1_200))
        assertFalse(TapFreshness.isBigBiteFresh(tap, older, true, nowMs = 1_200))
        assertFalse(TapFreshness.isBigBiteFresh(tap, tap, true, nowMs = 999))
    }
}
