package com.fishbot.control

import com.fishbot.vision.GameState
import com.fishbot.vision.PanelKind

/**
 * Event ikan tertangkap eksplisit: satu event per kemunculan popup hasil yang
 * sudah terkonfirmasi state RESULT. Panel profil tidak pernah memicu event dan
 * tidak me-reset penanda popup di belakangnya.
 */
class ResultPopupTracker(private val absentFramesToRearm: Int = 3) {
    private var countedThisPopup = false
    private var absentFrames = 0

    /** True tepat sekali saat popup hasil baru terkonfirmasi. */
    fun onFrame(panel: PanelKind, state: GameState?): Boolean {
        if (panel == PanelKind.RESULT) {
            absentFrames = 0
            if (!countedThisPopup && state == GameState.RESULT) {
                countedThisPopup = true
                return true
            }
            return false
        }
        if (panel == PanelKind.PROFILE) {
            absentFrames = 0
            return false
        }
        absentFrames++
        if (absentFrames >= absentFramesToRearm) countedThisPopup = false
        return false
    }

    fun reset() {
        countedThisPopup = false
        absentFrames = 0
    }
}
