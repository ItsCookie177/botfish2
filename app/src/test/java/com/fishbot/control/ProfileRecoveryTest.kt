package com.fishbot.control

import com.fishbot.vision.PanelKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileRecoveryTest {

    private fun recovery() = ProfileRecovery(retryMs = 1_000, maxAttempts = 2, confirmFrames = 2)

    @Test
    fun tapsAfterConfirmationWaitsForAckThenStopsAfterLimit() {
        val recovery = recovery()
        // Butuh 2 frame PROFILE berturut-turut.
        assertNull(recovery.update(PanelKind.PROFILE, 0).action)
        assertEquals(ProfileAction.TAP_SCRIM, recovery.update(PanelKind.PROFILE, 50).action)
        // Masih in-flight: jangan tap dobel.
        assertNull(recovery.update(PanelKind.PROFILE, 1_000).action)
        recovery.onTapAcked(100)
        assertNull(recovery.update(PanelKind.PROFILE, 500).action)
        assertEquals(ProfileAction.TAP_CLOSE, recovery.update(PanelKind.PROFILE, 1_100).action)
        recovery.onTapAcked(1_200)
        assertNull(recovery.update(PanelKind.PROFILE, 2_000).action)
        val stop = recovery.update(PanelKind.PROFILE, 2_200)
        assertEquals(ProfileAction.STOP, stop.action)
        assertEquals("panel profil tidak bisa ditutup", stop.reason)
    }

    @Test
    fun panelGoneResetsAttemptsAndNeverTaps() {
        val recovery = recovery()
        assertNull(recovery.update(PanelKind.NONE, 0).action)
        assertNull(recovery.update(PanelKind.RESULT, 100).action)
        // Frame pertama belum konfirmasi.
        assertNull(recovery.update(PanelKind.PROFILE, 200).action)
        assertEquals(ProfileAction.TAP_SCRIM, recovery.update(PanelKind.PROFILE, 250).action)
        recovery.onTapAcked(300)
        // Panel hilang: reset, tidak ada tap lagi.
        assertNull(recovery.update(PanelKind.NONE, 400).action)
        assertNull(recovery.update(PanelKind.RESULT, 500).action)
        // Kemunculan berikutnya mulai dari nol lagi.
        assertNull(recovery.update(PanelKind.PROFILE, 1_000).action)
        assertEquals(ProfileAction.TAP_SCRIM, recovery.update(PanelKind.PROFILE, 1_050).action)
    }
}
