package com.fishbot.control

import com.fishbot.vision.GameState
import com.fishbot.vision.PanelKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResultPopupTrackerTest {

    @Test
    fun countsOncePerConfirmedResultPopup() {
        val tracker = ResultPopupTracker(absentFramesToRearm = 3)
        assertFalse(tracker.onFrame(PanelKind.NONE, GameState.IDLE))
        // Panel RESULT baru dihitung setelah state stabil RESULT.
        assertFalse(tracker.onFrame(PanelKind.RESULT, GameState.MINIGAME))
        assertTrue(tracker.onFrame(PanelKind.RESULT, GameState.RESULT))
        assertFalse(tracker.onFrame(PanelKind.RESULT, GameState.RESULT))
    }

    @Test
    fun profileNeverCountsAndDoesNotRearmPopup() {
        val tracker = ResultPopupTracker(absentFramesToRearm = 3)
        assertTrue(tracker.onFrame(PanelKind.RESULT, GameState.RESULT))
        // Profil menutupi/menggantikan popup: bukan ikan baru.
        repeat(5) { assertFalse(tracker.onFrame(PanelKind.PROFILE, GameState.RESULT)) }
        assertFalse(tracker.onFrame(PanelKind.RESULT, GameState.RESULT))
    }

    @Test
    fun popupRearmsOnlyAfterAbsentFrames() {
        val tracker = ResultPopupTracker(absentFramesToRearm = 3)
        assertTrue(tracker.onFrame(PanelKind.RESULT, GameState.RESULT))
        // Flicker 1-2 frame NONE belum dianggap popup baru.
        assertFalse(tracker.onFrame(PanelKind.NONE, GameState.RESULT))
        assertFalse(tracker.onFrame(PanelKind.NONE, GameState.RESULT))
        assertFalse(tracker.onFrame(PanelKind.RESULT, GameState.RESULT))
        repeat(3) { assertFalse(tracker.onFrame(PanelKind.NONE, GameState.IDLE)) }
        assertTrue(tracker.onFrame(PanelKind.RESULT, GameState.RESULT))
    }
}
