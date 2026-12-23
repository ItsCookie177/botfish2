package com.fishbot.control

import com.fishbot.vision.GameState
import com.fishbot.vision.HudButton
import com.fishbot.vision.PanelKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FishingStateMachineTest {

    private fun hud(button: HudButton, castBar: Boolean = false) = FrameEvidence(
        hud = button,
        castBarVisible = castBar,
        castRatio = if (castBar) 0.5f else null,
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

    /** Masuk WAITING lewat jalur sah: IDLE -> CASTING -> WAITING -> STRIKE. */
    private fun enterStrike(fsm: FishingStateMachine, startNow: Long = 1_000L): Long {
        var now = startNow
        val (_, n1) = run(fsm, hud(HudButton.SIAP), 2, now)
        now = n1
        val (_, n2) = run(fsm, hud(HudButton.LEMPAR, castBar = true), 2, now)
        now = n2
        val (_, n3) = run(fsm, hud(HudButton.KAIL), 2, now)
        now = n3
        val (strike, n4) = run(fsm, hud(HudButton.ANGKAT), 2, now)
        assertEquals(GameState.STRIKE, strike.snapshot.state)
        assertEquals(GameState.STRIKE, fsm.state)
        return n4
    }

    @Test
    fun needsTwoConsecutiveFramesBeforeChangingState() {
        val fsm = FishingStateMachine()
        assertNull(fsm.update(hud(HudButton.SIAP), 1_000).snapshot.state)
        val second = fsm.update(hud(HudButton.SIAP), 1_016)
        assertEquals(GameState.IDLE, second.snapshot.state)
        assertTrue(second.snapshot.hasProof)
    }

    @Test
    fun leparNeedsCastBarAndFollowsCanonicalOrder() {
        val fsm = FishingStateMachine()
        // Oranye tanpa bar tenaga (mis. kilat gigitan) bukan LEMPAR.
        val (noBar, next) = run(fsm, hud(HudButton.LEMPAR, castBar = false), 5, 1_000)
        assertNull(noBar.snapshot.state)
        val (withBar, _) = run(fsm, hud(HudButton.LEMPAR, castBar = true), 2, next)
        assertEquals(GameState.CASTING, withBar.snapshot.state)
    }

    @Test
    fun fullCycleLatchesMinigameAndCountsFishOnce() {
        val fsm = FishingStateMachine()
        var now = enterStrike(fsm)

        val hook = fsm.onHookTap(now)
        assertEquals(GameState.MINIGAME, hook?.to)
        assertEquals(GameState.MINIGAME, fsm.state)
        now += 16

        // Bar hilang, HUD berubah apa pun (KAIL/MENUNGGU/null): tetap latched.
        var fish = 0
        val noise = listOf(
            FrameEvidence(hud = HudButton.KAIL),
            FrameEvidence(hud = HudButton.MENUNGGU),
            FrameEvidence(),
            FrameEvidence(hud = HudButton.ANGKAT),
            FrameEvidence(hud = HudButton.LEMPAR),
        )
        repeat(200) { i ->
            val update = fsm.update(noise[i % noise.size], now)
            if (update.snapshot.fishCaught) fish++
            assertEquals(GameState.MINIGAME, update.snapshot.state)
            now += 16
        }
        assertEquals(0, fish)
        assertEquals(GameState.MINIGAME, fsm.state)

        // Bar valid sesekali menahan latch.
        repeat(4) {
            now += 5_000
            val update = fsm.update(
                FrameEvidence(minigameBarValid = true, barConfidence = 0.8f),
                now,
            )
            assertEquals(GameState.MINIGAME, update.snapshot.state)
            now += 16
        }

        // RESULT butuh 3 frame berturut-turut.
        val (first, n1) = run(fsm, result(), 2, now)
        assertEquals(GameState.MINIGAME, first.snapshot.state)
        assertFalse(first.snapshot.fishCaught)
        val third = fsm.update(result(), n1)
        assertEquals(GameState.RESULT, third.snapshot.state)
        assertTrue(third.snapshot.fishCaught)
        fish++
        now = n1 + 16
        repeat(10) {
            val update = fsm.update(result(), now)
            if (update.snapshot.fishCaught) fish++
            now += 16
        }
        assertEquals(1, fish)

        // Tutup popup -> SIAP muncul -> IDLE.
        val (idle, _) = run(fsm, hud(HudButton.SIAP), 2, now)
        assertEquals(GameState.IDLE, idle.snapshot.state)
    }

    @Test
    fun minigameExitCBySiapButtonRequiresGraceWindow() {
        val fsm = FishingStateMachine()
        var now = enterStrike(fsm)
        fsm.onHookTap(now)
        now += 16
        val firstSiap = now
        val once = fsm.update(hud(HudButton.SIAP), firstSiap)
        assertEquals(GameState.MINIGAME, once.snapshot.state)
        assertFalse(once.snapshot.fishCaught)
        val beforeGrace = fsm.update(hud(HudButton.SIAP), firstSiap + 300)
        assertEquals(GameState.MINIGAME, beforeGrace.snapshot.state)
        // Grace 600 ms lewat, tapi tetap butuh confirmFrames=2.
        val afterGrace = fsm.update(hud(HudButton.SIAP), firstSiap + 600)
        assertEquals(GameState.MINIGAME, afterGrace.snapshot.state)
        val exit = fsm.update(hud(HudButton.SIAP), firstSiap + 616)
        assertEquals(GameState.IDLE, exit.snapshot.state)
        val event = exit.events.first { it.kind == "OK" && it.from == GameState.MINIGAME }
        assertTrue(event.reason.startsWith("minigame_exit_c_no_bar_no_result_"))
    }

    @Test
    fun minigameExitHeldDuringResultCardFadeIn() {
        val fsm = FishingStateMachine()
        var now = enterStrike(fsm)
        fsm.onHookTap(now)
        now += 16
        fsm.update(FrameEvidence(minigameBarValid = true, barConfidence = 0.8f), now)
        now += 16
        val fadeStart = now

        // Kartu hasil masih fade-in: bar hilang, tombol SIAP di belakang popup terbaca.
        repeat(5) { i ->
            val update = fsm.update(hud(HudButton.SIAP), fadeStart + i * 100L)
            assertEquals(GameState.MINIGAME, update.snapshot.state)
            assertFalse(update.snapshot.fishCaught)
        }
        // Kartu hasil keburu terkonfirmasi sebelum grace habis -> RESULT & ikan dihitung.
        val resultAt = fadeStart + 500L
        val first = fsm.update(result(), resultAt)
        val second = fsm.update(result(), resultAt + 16)
        val third = fsm.update(result(), resultAt + 32)
        assertFalse(first.snapshot.fishCaught)
        assertFalse(second.snapshot.fishCaught)
        assertEquals(GameState.RESULT, third.snapshot.state)
        assertTrue(third.snapshot.fishCaught)
    }

    @Test
    fun minigameTimeoutWithoutValidBarFallsBackToIdle() {
        val fsm = FishingStateMachine()
        var now = enterStrike(fsm)
        fsm.onHookTap(now)
        now += 16
        // Bar valid sekali, lalu hilang total.
        fsm.update(FrameEvidence(minigameBarValid = true, barConfidence = 0.8f), now)
        val lastBarAt = now
        now += 10_000
        fsm.update(FrameEvidence(), now)
        assertEquals(GameState.MINIGAME, fsm.state)
        // 26,9 dtk sejak bar valid terakhir: masih aman.
        now = lastBarAt + 26_900
        fsm.update(FrameEvidence(), now)
        assertEquals(GameState.MINIGAME, fsm.state)
        // > 27 dtk tanpa bar valid: fallback SIAP + event FALLBACK.
        val timeout = fsm.update(FrameEvidence(), lastBarAt + 27_100)
        assertEquals(GameState.IDLE, timeout.snapshot.state)
        val fallback = timeout.events.first { it.kind == "FALLBACK" }
        assertEquals(GameState.MINIGAME, fallback.from)
        assertEquals(GameState.IDLE, fallback.to)
        assertEquals("minigame_no_bar_timeout", fallback.reason)
    }

    @Test
    fun siapFromWaitingIgnoredThenTimeoutRecovery() {
        val fsm = FishingStateMachine()
        var now = 1_000L
        val (_, n1) = run(fsm, hud(HudButton.SIAP), 2, now)
        now = n1
        val (_, n2) = run(fsm, hud(HudButton.LEMPAR, castBar = true), 2, now)
        now = n2
        val (waiting, n3) = run(fsm, hud(HudButton.KAIL), 2, now)
        now = n3
        assertEquals(GameState.WAITING, waiting.snapshot.state)
        val waitingAt = now - 16

        // Biru/KAIL yang salah baca sebagai SIAP tidak boleh memicu lempar ulang.
        var rejects = 0
        repeat(10) {
            val update = fsm.update(hud(HudButton.SIAP), now)
            rejects += update.events.count { it.kind == "REJECT" }
            assertEquals(GameState.WAITING, update.snapshot.state)
            now += 16
        }
        assertEquals(1, rejects)
        // Setelah timeout (default 3 dtk) baru recovery ke IDLE.
        val recovery = fsm.update(hud(HudButton.SIAP), waitingAt + 3_100)
        assertEquals(GameState.IDLE, recovery.snapshot.state)
        assertEquals("FALLBACK", recovery.events.first().kind)
    }

    @Test
    fun siapFromCastingIgnoredThenTimeoutRecovery() {
        val fsm = FishingStateMachine()
        var now = 1_000L
        val (_, n1) = run(fsm, hud(HudButton.SIAP), 2, now)
        now = n1
        val (casting, n2) = run(fsm, hud(HudButton.LEMPAR, castBar = true), 2, now)
        now = n2
        assertEquals(GameState.CASTING, casting.snapshot.state)
        val castingAt = now - 16
        // Biru sejenak setelah LEMPAR (SIAP) ditolak, bukan transisi ke IDLE.
        val (stay, _) = run(fsm, hud(HudButton.SIAP), 5, now)
        assertEquals(GameState.CASTING, stay.snapshot.state)
        // KAIL (biru dengan "...") adalah fase menunggu yang sah.
        val (next, _) = run(fsm, hud(HudButton.KAIL), 2, now + 100)
        assertEquals(GameState.WAITING, next.snapshot.state)
        // Kalau cast batal dan SIAP menetap > 2 dtk, recovery ke IDLE.
        val fsm2 = FishingStateMachine()
        var t = 1_000L
        val (_, a) = run(fsm2, hud(HudButton.SIAP), 2, t)
        t = a
        val (_, b) = run(fsm2, hud(HudButton.LEMPAR, castBar = true), 2, t)
        t = b
        val castingAt2 = t - 16
        val recovery = fsm2.update(hud(HudButton.SIAP), castingAt2 + 2_100)
        assertTrue(castingAt >= 0)
        assertEquals(GameState.IDLE, recovery.snapshot.state)
    }

    @Test
    fun illegalTransitionsAreRejectedAndLogged() {
        val fsm = FishingStateMachine()
        var now = 1_000L
        run(fsm, hud(HudButton.SIAP), 2, now)
        now = 2_000
        assertEquals(GameState.IDLE, fsm.state)
        var rejects = 0
        var fish = false
        repeat(5) {
            val update = fsm.update(result(), now)
            now += 16
            rejects += update.events.count { it.kind == "REJECT" }
            fish = fish || update.snapshot.fishCaught
        }
        assertEquals(GameState.IDLE, fsm.state)
        assertEquals(1, rejects)
        assertFalse(fish)

        // IDLE -> ANGKAT juga ilegal (harus lewat LEMPAR -> KAIL/MENUNGGU).
        val strike = fsm.update(hud(HudButton.ANGKAT), now)
        assertEquals(GameState.IDLE, strike.snapshot.state)
    }

    @Test
    fun hookTapOnlyValidFromStrikeOrWaiting() {
        val fsm = FishingStateMachine()
        fsm.update(hud(HudButton.SIAP), 1_000)
        fsm.update(hud(HudButton.SIAP), 1_016)
        assertEquals(GameState.IDLE, fsm.state)
        assertNull(fsm.onHookTap(1_032))
        assertEquals(GameState.IDLE, fsm.state)
    }

    @Test
    fun strikeTimeoutRecoveryToIdle() {
        val fsm = FishingStateMachine()
        val now = enterStrike(fsm)
        val (stay, n) = run(fsm, FrameEvidence(), 5, now)
        assertEquals(GameState.STRIKE, stay.snapshot.state)
        val recovery = fsm.update(FrameEvidence(), n + 1_600)
        assertEquals(GameState.IDLE, recovery.snapshot.state)
    }

    @Test
    fun waitingWithoutHudFallsBackToIdleAfterTimeout() {
        val fsm = FishingStateMachine(waitingNoProofMs = 200)
        var now = 1_000L
        val (_, n1) = run(fsm, hud(HudButton.SIAP), 2, now)
        now = n1
        val (_, n2) = run(fsm, hud(HudButton.LEMPAR, castBar = true), 2, now)
        now = n2
        val (_, n3) = run(fsm, hud(HudButton.MENUNGGU), 2, now)
        now = n3
        assertEquals(GameState.WAITING, fsm.state)
        repeat(2) {
            fsm.update(FrameEvidence(), now)
            now += 16
        }
        assertEquals(GameState.WAITING, fsm.state)
        fsm.update(FrameEvidence(), now + 300)
        assertEquals(GameState.IDLE, fsm.state)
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
        val fsm = FishingStateMachine()
        var now = enterStrike(fsm)
        fsm.onHookTap(now)
        now += 16
        val (_, n) = run(fsm, result(), 3, now)
        now = n
        assertEquals(GameState.RESULT, fsm.state)
        fsm.reset()
        assertNull(fsm.state)
        // Setelah reset, siklus baru dari awal kembali sah.
        val (idle, _) = run(fsm, hud(HudButton.SIAP), 2, now + 700)
        assertEquals(GameState.IDLE, idle.snapshot.state)
    }
}
