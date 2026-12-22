package com.fishbot.control

import com.fishbot.vision.GameState
import com.fishbot.vision.PanelKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoFisherTest {

    private fun fisher(tapAngkatOnBite: Boolean = false) = AutoFisher(
        tapAngkatOnBite = tapAngkatOnBite,
        idleRetryMs = 3_000,
        resultDelayMs = 600,
        resultRetryMs = 2_000,
        waitingTimeoutMs = 90_000,
        minigameTimeoutMs = 90_000,
        maxRecoveries = 2,
    )

    @Test
    fun idleTapsThenRetriesThenStops() {
        val fisher = fisher()
        assertEquals(AutoAction.TAP_BUTTON, fisher.update(GameState.IDLE, bite = false, now = 0).action)
        assertNull(fisher.update(GameState.IDLE, bite = false, now = 1_000).action)
        assertEquals(AutoAction.TAP_BUTTON, fisher.update(GameState.IDLE, bite = false, now = 3_000).action)
        assertEquals(AutoAction.TAP_BUTTON, fisher.update(GameState.IDLE, bite = false, now = 6_000).action)
        val stop = fisher.update(GameState.IDLE, bite = false, now = 9_000)
        assertEquals(AutoAction.STOP, stop.action)
        assertTrue(stop.reason!!.contains("IDLE"))
        assertTrue(fisher.stopped)
    }

    @Test
    fun waitingOnlyTimesOut() {
        val fisher = fisher()
        assertNull(fisher.update(GameState.WAITING, bite = false, now = 0).action)
        assertNull(fisher.update(GameState.WAITING, bite = false, now = 89_000).action)
        assertEquals(AutoAction.STOP, fisher.update(GameState.WAITING, bite = false, now = 90_001).action)
    }

    @Test
    fun minigameDoesNotTap() {
        val fisher = fisher()
        assertNull(fisher.update(GameState.MINIGAME, bite = false, now = 0).action)
        assertNull(fisher.update(GameState.MINIGAME, bite = false, now = 5_000).action)
    }

    @Test
    fun resultWaitsThenTapsAndRetries() {
        val fisher = fisher()
        assertNull(fisher.update(GameState.RESULT, bite = false, now = 0, panel = PanelKind.RESULT).action)
        assertEquals(
            AutoAction.TAP_POPUP,
            fisher.update(GameState.RESULT, bite = false, now = 600, panel = PanelKind.RESULT).action,
        )
        // Tap masih in-flight: jangan tap kedua walau popup terlihat.
        assertNull(fisher.update(GameState.RESULT, bite = false, now = 5_000, panel = PanelKind.RESULT).action)
        fisher.onPopupTapAcked(600)
        // Frame pertama pasca-ACK adalah verifikasi, belum retry.
        assertNull(fisher.update(GameState.RESULT, bite = false, now = 1_100, panel = PanelKind.RESULT).action)
        assertNull(fisher.update(GameState.RESULT, bite = false, now = 2_500, panel = PanelKind.RESULT).action)
        assertEquals(
            AutoAction.TAP_POPUP,
            fisher.update(GameState.RESULT, bite = false, now = 2_600, panel = PanelKind.RESULT).action,
        )
        fisher.onPopupTapAcked(2_600)
        assertNull(fisher.update(GameState.RESULT, bite = false, now = 3_000, panel = PanelKind.RESULT).action)
        assertEquals(
            AutoAction.TAP_POPUP,
            fisher.update(GameState.RESULT, bite = false, now = 4_600, panel = PanelKind.RESULT).action,
        )
        fisher.onPopupTapAcked(4_600)
        assertNull(fisher.update(GameState.RESULT, bite = false, now = 5_000, panel = PanelKind.RESULT).action)
        assertEquals(
            AutoAction.STOP,
            fisher.update(GameState.RESULT, bite = false, now = 6_600, panel = PanelKind.RESULT).action,
        )
    }

    @Test
    fun resultWithoutFreshPopupNeverTaps() {
        val fisher = fisher()
        // State stabilizer masih RESULT, tapi popup sudah hilang dari frame.
        assertNull(fisher.update(GameState.RESULT, bite = false, now = 0, panel = PanelKind.NONE).action)
        assertNull(fisher.update(GameState.RESULT, bite = false, now = 600, panel = PanelKind.NONE).action)
        assertNull(fisher.update(GameState.RESULT, bite = false, now = 5_000, panel = PanelKind.NONE).action)
        assertTrue(!fisher.stopped)
    }

    @Test
    fun profilePanelNeverTriggersPopupTap() {
        val fisher = fisher()
        assertNull(fisher.update(GameState.RESULT, bite = false, now = 0, panel = PanelKind.PROFILE).action)
        assertNull(fisher.update(GameState.RESULT, bite = false, now = 600, panel = PanelKind.PROFILE).action)
        assertNull(fisher.update(GameState.RESULT, bite = false, now = 5_000, panel = PanelKind.PROFILE).action)
        assertTrue(!fisher.stopped)
    }

    @Test
    fun resultRetryWaitsForAckAndFreshFrame() {
        val fisher = fisher()
        assertNull(fisher.update(GameState.RESULT, bite = false, now = 0, panel = PanelKind.RESULT).action)
        assertEquals(
            AutoAction.TAP_POPUP,
            fisher.update(GameState.RESULT, bite = false, now = 600, panel = PanelKind.RESULT).action,
        )
        // Tanpa ACK tidak ada retry walau sudah lama.
        assertNull(fisher.update(GameState.RESULT, bite = false, now = 10_000, panel = PanelKind.RESULT).action)
        fisher.onPopupTapAcked(1_000)
        // Popup hilang setelah ACK: jangan tap. Saat muncul lagi, frame itu
        // hanya verifikasi; retry baru boleh setelah retry delay.
        assertNull(fisher.update(GameState.RESULT, bite = false, now = 1_500, panel = PanelKind.NONE).action)
        assertNull(fisher.update(GameState.RESULT, bite = false, now = 3_600, panel = PanelKind.RESULT).action)
        assertEquals(
            AutoAction.TAP_POPUP,
            fisher.update(GameState.RESULT, bite = false, now = 3_700, panel = PanelKind.RESULT).action,
        )
    }

    @Test
    fun tapsOnceOnBiteWhenEnabled() {
        val fisher = fisher(tapAngkatOnBite = true)
        assertNull(fisher.update(GameState.WAITING, bite = false, now = 0).action)
        assertEquals(AutoAction.TAP_BUTTON, fisher.update(GameState.MINIGAME, bite = false, now = 1_000).action)
        assertNull(fisher.update(GameState.MINIGAME, bite = false, now = 1_500).action)
    }

    @Test
    fun strikeTapsOnceThenRetriesIfStuck() {
        val fisher = fisher(tapAngkatOnBite = true)
        assertNull(fisher.update(GameState.WAITING, bite = false, now = 0).action)
        assertEquals(
            AutoAction.TAP_BUTTON,
            fisher.update(GameState.STRIKE, bite = false, now = 500).action,
        )
        assertNull(fisher.update(GameState.STRIKE, bite = false, now = 700).action)
        // Masih STRIKE setelah retry delay: tap lagi.
        assertEquals(
            AutoAction.TAP_BUTTON,
            fisher.update(GameState.STRIKE, bite = false, now = 1_100).action,
        )
        // Service langsung mengunci MINIGAME; tidak ada tap ganda.
        assertNull(fisher.update(GameState.MINIGAME, bite = false, now = 1_150).action)
    }

    @Test
    fun strikeDoesNotTapWhenReelDisabled() {
        val fisher = fisher(tapAngkatOnBite = true)
        assertNull(
            fisher.update(
                GameState.STRIKE,
                bite = false,
                now = 500,
                features = AutoFeatures(mode = FishingMode.CAST),
            ).action,
        )
    }

    @Test
    fun noBiteTapWhenDisabled() {
        val fisher = fisher(tapAngkatOnBite = false)
        assertNull(fisher.update(GameState.WAITING, bite = false, now = 0).action)
        assertNull(fisher.update(GameState.MINIGAME, bite = false, now = 1_000).action)
    }

    @Test
    fun tapsOnOrangeBiteOnceThenRunsController() {
        val fisher = fisher(tapAngkatOnBite = true)
        assertNull(fisher.update(GameState.WAITING, bite = false, now = 0).action)
        assertEquals(
            AutoAction.TAP_BUTTON,
            fisher.update(GameState.WAITING, bite = true, now = 500).action,
        )
        assertNull(fisher.update(GameState.WAITING, bite = true, now = 700).action)
        assertNull(fisher.update(GameState.MINIGAME, bite = false, now = 1_000).action)
    }

    @Test
    fun lemparOffWaitsInIdle() {
        val fisher = fisher()
        assertNull(fisher.update(GameState.IDLE, bite = false, now = 0, AutoFeatures(lempar = false)).action)
        assertNull(fisher.update(GameState.IDLE, bite = false, now = 10_000, AutoFeatures(lempar = false)).action)
    }

    @Test
    fun castOnlyModeNeverTapsOnBite() {
        val fisher = fisher(tapAngkatOnBite = true)
        val features = AutoFeatures(mode = FishingMode.CAST)
        assertEquals(
            AutoAction.TAP_BUTTON,
            fisher.update(GameState.IDLE, bite = false, now = 0, features).action,
        )
        assertNull(fisher.update(GameState.WAITING, bite = false, now = 1_000, features).action)
        assertNull(fisher.update(GameState.WAITING, bite = true, now = 2_000, features).action)
        assertNull(fisher.update(GameState.MINIGAME, bite = false, now = 3_000, features).action)
    }

    @Test
    fun reelOnlyModeDoesNotCastInIdle() {
        val fisher = fisher(tapAngkatOnBite = true)
        val features = AutoFeatures(mode = FishingMode.REEL)
        assertNull(fisher.update(GameState.IDLE, bite = false, now = 0, features).action)
        assertNull(fisher.update(GameState.WAITING, bite = false, now = 1_000, features).action)
        assertEquals(
            AutoAction.TAP_BUTTON,
            fisher.update(GameState.WAITING, bite = true, now = 2_000, features).action,
        )
    }

    @Test
    fun minigameOnlyModeDoesNotTapBite() {
        val fisher = fisher(tapAngkatOnBite = true)
        val features = AutoFeatures(mode = FishingMode.MINI)
        assertNull(fisher.update(GameState.WAITING, bite = false, now = 0, features).action)
        assertNull(fisher.update(GameState.WAITING, bite = true, now = 1_000, features).action)
        assertNull(fisher.update(GameState.MINIGAME, bite = false, now = 2_000, features).action)
    }

    @Test
    fun castReelModeTapsBiteWithoutMinigame() {
        val fisher = fisher(tapAngkatOnBite = true)
        val features = AutoFeatures(mode = FishingMode.CAST_REEL)
        assertEquals(AutoAction.TAP_BUTTON, fisher.update(GameState.IDLE, bite = false, now = 0, features).action)
        assertNull(fisher.update(GameState.WAITING, bite = false, now = 1_000, features).action)
        assertEquals(
            AutoAction.TAP_BUTTON,
            fisher.update(GameState.WAITING, bite = true, now = 2_000, features).action,
        )
        assertNull(fisher.update(GameState.MINIGAME, bite = false, now = 3_000, features).action)
    }

    @Test
    fun tutupOffLeavesPopupAlone() {
        val fisher = fisher()
        assertNull(
            fisher.update(
                GameState.RESULT,
                bite = false,
                now = 0,
                features = AutoFeatures(tutup = false),
                panel = PanelKind.RESULT,
            ).action,
        )
        assertNull(
            fisher.update(
                GameState.RESULT,
                bite = false,
                now = 5_000,
                features = AutoFeatures(tutup = false),
                panel = PanelKind.RESULT,
            ).action,
        )
    }

    @Test
    fun antiStuckOffNeverStops() {
        val fisher = fisher()
        assertNull(fisher.update(GameState.WAITING, bite = false, now = 0, AutoFeatures(antiStuck = false)).action)
        assertNull(
            fisher.update(GameState.WAITING, bite = false, now = 200_000, AutoFeatures(antiStuck = false)).action,
        )
        assertEquals(
            AutoAction.TAP_BUTTON,
            fisher.update(GameState.IDLE, bite = false, now = 0, AutoFeatures(antiStuck = false)).action,
        )
        val retry = fisher.update(GameState.IDLE, bite = false, now = 50_000, AutoFeatures(antiStuck = false))
        assertEquals(AutoAction.TAP_BUTTON, retry.action)
    }

    @Test
    fun transitionResetsRecoveries() {
        val fisher = fisher()
        assertEquals(AutoAction.TAP_BUTTON, fisher.update(GameState.IDLE, bite = false, now = 0).action)
        assertEquals(AutoAction.TAP_BUTTON, fisher.update(GameState.IDLE, bite = false, now = 3_000).action)
        assertNull(fisher.update(GameState.WAITING, bite = false, now = 4_000).action)
        assertEquals(AutoAction.TAP_BUTTON, fisher.update(GameState.IDLE, bite = false, now = 5_000).action)
    }
}
