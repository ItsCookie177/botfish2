package com.fishbot.control

import com.fishbot.vision.GameState
import com.fishbot.vision.PanelKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FishingStateMachineTest {

    private fun idle(button: GameState = GameState.IDLE) = FrameEvidence(button = button)

    private fun minigame(withBar: Boolean = true) = FrameEvidence(
        button = GameState.MINIGAME,
        minigameBarValid = withBar,
        barConfidence = if (withBar) 0.8f else 0f,
        fishConfidence = if (withBar) 0.5f else 0f,
    )

    private fun result() = FrameEvidence(panel = PanelKind.RESULT, fishConfidence = 0.9f)

    private fun run(
        fsm: FishingStateMachine,
        evidence: FrameEvidence,
        frames: Int,
        startNow: Long,
        stepMs: Long = 16,
    ): Pair<FsmUpdate, Long> {
        var now = startNow
        var last: FsmUpdate? = null
        repeat(frames) {
            last = fsm.update(evidence, now)
            now += stepMs
        }
        return last!! to now
    }

    @Test
    fun needsThreeConsecutiveFramesBeforeChangingState() {
        val fsm = FishingStateMachine()
        assertNull(fsm.update(idle(), 1_000).snapshot.state)
        assertNull(fsm.update(idle(), 1_016).snapshot.state)
        val third = fsm.update(idle(), 1_032)
        assertEquals(GameState.IDLE, third.snapshot.state)
        assertTrue(third.snapshot.hasProof)
    }

    @Test
    fun nullFramesDoNotFreezeWaitingForever() {
        val fsm = FishingStateMachine(confirmFrames = 2, waitingNoProofMs = 200)
        var now = 1_000L
        val (_, next) = run(fsm, idle(GameState.WAITING), 2, now)
        now = next
        assertEquals(GameState.WAITING, fsm.state)
        // Tombol tidak terbaca sama sekali; harus fallback ke IDLE setelah timeout.
        repeat(2) {
            fsm.update(FrameEvidence(), now)
            now += 16
        }
        assertEquals(GameState.WAITING, fsm.state)
        fsm.update(FrameEvidence(), now + 300)
        assertEquals(GameState.IDLE, fsm.state)
    }

    @Test
    fun minigameRequiresBarEvidence() {
        val fsm = FishingStateMachine(confirmFrames = 2, waitingNoProofMs = 5_000)
        var now = 1_000L
        run(fsm, idle(GameState.WAITING), 2, now)
        now = 2_000
        assertEquals(GameState.WAITING, fsm.state)
        // Tombol hijau tanpa bar tidak boleh jadi MINIGAME.
        val (noBar, next) = run(fsm, minigame(withBar = false), 10, now)
        assertEquals(GameState.WAITING, noBar.snapshot.state)
        assertFalse(noBar.snapshot.fishCaught)
        // Bar muncul -> legal WAITING -> MINIGAME.
        val (withBar, _) = run(fsm, minigame(withBar = true), 2, next)
        assertEquals(GameState.MINIGAME, withBar.snapshot.state)
    }

    @Test
    fun minigameFallsBackToIdleWhenBarDisappears() {
        val fsm = FishingStateMachine(confirmFrames = 1, minigameNoProofMs = 250)
        fsm.update(idle(GameState.WAITING), 1_000)
        fsm.update(minigame(true), 1_100)
        assertEquals(GameState.MINIGAME, fsm.state)
        fsm.update(FrameEvidence(button = GameState.MINIGAME, minigameBarValid = false), 1_200)
        assertEquals(GameState.MINIGAME, fsm.state)
        fsm.update(FrameEvidence(button = GameState.MINIGAME, minigameBarValid = false), 1_400)
        assertEquals(GameState.IDLE, fsm.state)
    }

    @Test
    fun castingRequiresCastBarAndOrange() {
        val fsm = FishingStateMachine(confirmFrames = 2)
        val flash = FrameEvidence(orange = true, castBarVisible = false)
        val (noBar, next) = run(fsm, flash, 5, 1_000)
        assertNull(noBar.snapshot.state)
        val cast = FrameEvidence(orange = true, castBarVisible = true, castRatio = 0.5f)
        val (withBar, _) = run(fsm, cast, 2, next)
        assertEquals(GameState.CASTING, withBar.snapshot.state)
    }

    @Test
    fun illegalIdleToResultIsRejectedAndLogged() {
        val fsm = FishingStateMachine(confirmFrames = 2)
        var now = 1_000L
        val (_, next) = run(fsm, idle(), 2, now)
        now = next
        assertEquals(GameState.IDLE, fsm.state)
        var rejectLogs = 0
        var fish = false
        repeat(5) {
            val update = fsm.update(result(), now)
            now += 16
            rejectLogs += update.events.count { it.kind == "REJECT" }
            fish = fish || update.snapshot.fishCaught
        }
        assertEquals(GameState.IDLE, fsm.state)
        assertEquals(1, rejectLogs)
        assertFalse(fish)
        // Event ditolak juga dilepas setelah bukti hilang, supaya kasus
        // berikutnya tercatat lagi.
        fsm.update(FrameEvidence(), now)
        now += 16
        run(fsm, result(), 2, now)
        assertEquals(GameState.IDLE, fsm.state)
    }

    @Test
    fun countsFishOnceOnLegalMinigameToResult() {
        val fsm = FishingStateMachine(confirmFrames = 2, fishRearmMs = 600)
        var now = 1_000L
        var caught = 0
        fun step(evidence: FrameEvidence) {
            val update = fsm.update(evidence, now)
            if (update.snapshot.fishCaught) caught++
            now += 16
        }
        step(idle(GameState.WAITING))
        step(idle(GameState.WAITING))
        step(minigame(true))
        step(minigame(true))
        assertEquals(GameState.MINIGAME, fsm.state)
        step(result())
        step(result())
        assertEquals(GameState.RESULT, fsm.state)
        assertEquals(1, caught)

        // Popup muncul terus: tidak dihitung dua kali.
        repeat(20) { step(result()) }
        assertEquals(1, caught)

        // Popup hilang dan state turun legal ke IDLE; latch belum dilepas
        // sebelum popup absen >= fishRearmMs.
        step(idle())
        now += 700
        step(idle())
        assertEquals(GameState.IDLE, fsm.state)

        // Siklus legal berikutnya dihitung sekali lagi.
        step(idle(GameState.WAITING))
        step(idle(GameState.WAITING))
        step(minigame(true))
        step(minigame(true))
        assertEquals(GameState.MINIGAME, fsm.state)
        step(result())
        step(result())
        assertEquals(GameState.RESULT, fsm.state)
        assertEquals(2, caught)
    }

    @Test
    fun initFallsBackToIdleWhenScreenUnreadable() {
        val fsm = FishingStateMachine(initNoProofMs = 500)
        fsm.update(FrameEvidence(), 1_000)
        assertEquals(null, fsm.state)
        val update = fsm.update(FrameEvidence(), 1_600)
        assertEquals(GameState.IDLE, update.snapshot.state)
        assertFalse(update.snapshot.hasProof)
    }

    @Test
    fun resetClearsStateAndFishLatch() {
        val fsm = FishingStateMachine(confirmFrames = 1)
        fsm.update(idle(GameState.WAITING), 1_000)
        fsm.update(minigame(true), 1_100)
        fsm.update(result(), 1_200)
        assertEquals(GameState.RESULT, fsm.state)
        fsm.reset()
        assertNull(fsm.state)
    }
}
