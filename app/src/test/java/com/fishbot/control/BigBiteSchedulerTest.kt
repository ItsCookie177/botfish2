package com.fishbot.control

import com.fishbot.vision.BigBiteCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BigBiteSchedulerTest {
    private val candidate = BigBiteCandidate(
        centerX = 800f,
        centerY = 360f,
        widthPx = 115,
        heightPx = 112,
        areaPx = 8_000,
        medianHue = 12,
        avgR = 239,
        avgG = 131,
        avgB = 102,
        frameWidth = 1600,
        frameHeight = 720,
    )

    private fun primeScheduler(scheduler: BigBiteScheduler): BigBiteAction {
        val first = scheduler.onFrame(984, candidate, false, true)
        assertEquals(BigBiteAction.NONE, first)
        assertFalse(scheduler.active)
        return first
    }

    @Test
    fun preparesFirstThenTapsOnSecondConsecutiveFrame() {
        val scheduler = BigBiteScheduler()
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(984, candidate, false, true))
        assertFalse(scheduler.active)
        assertEquals(0, scheduler.attempts)

        assertEquals(BigBiteAction.PREPARE, scheduler.onFrame(1_000, candidate, false, true))
        assertTrue(scheduler.active)
        assertEquals(0, scheduler.attempts)

        assertEquals(BigBiteAction.TAP, scheduler.onFrame(1_016, candidate, false, true))
        assertTrue(scheduler.active)
        assertEquals(1, scheduler.attempts)
    }

    @Test
    fun singleNoiseFrameDoesNotTriggerAnything() {
        val scheduler = BigBiteScheduler()
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(1_000, candidate, false, true))
        assertFalse(scheduler.active)
        assertEquals(0, scheduler.attempts)
        assertEquals(null, scheduler.lastEvent)

        assertEquals(BigBiteAction.NONE, scheduler.onFrame(1_016, null, false, true))
        assertFalse(scheduler.active)
        assertEquals(0, scheduler.attempts)
        assertEquals(null, scheduler.lastEvent)
    }

    @Test
    fun goneBeforeAnyTapDoesNotSucceed() {
        val scheduler = BigBiteScheduler()
        primeScheduler(scheduler)
        assertEquals(BigBiteAction.PREPARE, scheduler.onFrame(1_000, candidate, false, true))
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(1_016, null, false, true))
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(1_032, null, false, true))
        assertFalse(scheduler.active)
        assertEquals(0, scheduler.attempts)
        assertEquals(null, scheduler.lastEvent)
    }

    @Test
    fun barBeforeAnyTapDoesNotSucceed() {
        val scheduler = BigBiteScheduler()
        primeScheduler(scheduler)
        assertEquals(BigBiteAction.PREPARE, scheduler.onFrame(1_000, candidate, false, true))
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(1_016, candidate, true, true))
        assertFalse(scheduler.active)
        assertEquals(0, scheduler.attempts)
        assertEquals(null, scheduler.lastEvent)
    }

    @Test
    fun nonConsecutiveDetectionDoesNotTap() {
        val scheduler = BigBiteScheduler()
        primeScheduler(scheduler)
        assertEquals(BigBiteAction.PREPARE, scheduler.onFrame(1_000, candidate, false, true))
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(1_016, null, false, true))
        // Deteksi baru setelah putus tidak dihitung frame berurutan.
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(1_032, candidate, false, true))
        assertEquals(0, scheduler.attempts)
        assertEquals(BigBiteAction.TAP, scheduler.onFrame(1_048, candidate, false, true))
        assertEquals(1, scheduler.attempts)
    }

    @Test
    fun succeedsWhenBarAppears() {
        val scheduler = BigBiteScheduler()
        primeScheduler(scheduler)
        scheduler.onFrame(1_000, candidate, false, true)
        scheduler.onFrame(1_016, candidate, false, true)
        assertEquals(BigBiteAction.SUCCESS, scheduler.onFrame(1_032, candidate, true, true))
        assertFalse(scheduler.active)
        assertEquals(32L, scheduler.lastEvent?.ageMs)
        assertEquals("bar", scheduler.lastEvent?.reason)
        assertEquals(1, scheduler.lastEvent?.attempts)
    }

    @Test
    fun iconGoneForTwoFramesSucceeds() {
        val scheduler = BigBiteScheduler()
        primeScheduler(scheduler)
        assertEquals(BigBiteAction.PREPARE, scheduler.onFrame(1_000, candidate, false, true))
        assertEquals(BigBiteAction.TAP, scheduler.onFrame(1_016, candidate, false, true))
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(1_032, null, false, true))
        assertEquals(BigBiteAction.SUCCESS, scheduler.onFrame(1_048, null, false, true))
        assertEquals("gone", scheduler.lastEvent?.reason)
    }

    @Test
    fun retriesEvery500msAtLatestPosition() {
        val scheduler = BigBiteScheduler()
        primeScheduler(scheduler)
        assertEquals(BigBiteAction.PREPARE, scheduler.onFrame(1_000, candidate, false, true))
        assertEquals(BigBiteAction.TAP, scheduler.onFrame(1_016, candidate, false, true))
        assertEquals(candidate, scheduler.tapCandidate)

        val moved = candidate.copy(centerX = 900f, centerY = 400f)
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(1_100, moved, false, true))
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(1_500, moved, false, true))
        assertSame(moved, scheduler.tapCandidate)
        assertEquals(BigBiteAction.TAP, scheduler.onFrame(1_516, moved, false, true))
        assertEquals(2, scheduler.attempts)
        assertSame(moved, scheduler.tapCandidate)
    }

    @Test
    fun stopsAfterThreeAttempts() {
        val scheduler = BigBiteScheduler()
        primeScheduler(scheduler)
        assertEquals(BigBiteAction.PREPARE, scheduler.onFrame(1_000, candidate, false, true))
        assertEquals(BigBiteAction.TAP, scheduler.onFrame(1_016, candidate, false, true))
        assertEquals(BigBiteAction.TAP, scheduler.onFrame(1_516, candidate, false, true))
        assertEquals(BigBiteAction.TAP, scheduler.onFrame(2_016, candidate, false, true))
        assertEquals(3, scheduler.attempts)
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(2_400, candidate, false, true))
        assertEquals(BigBiteAction.FAILED, scheduler.onFrame(2_516, candidate, false, true))
        assertFalse(scheduler.active)
        assertEquals(3, scheduler.lastEvent?.attempts)
        assertEquals("3 attempts", scheduler.lastEvent?.reason)
    }

    @Test
    fun smallButtonCountsAsGone() {
        val scheduler = BigBiteScheduler()
        primeScheduler(scheduler)
        scheduler.onFrame(1_000, candidate, false, true)
        scheduler.onFrame(1_016, candidate, false, true)
        val tiny = candidate.copy(areaPx = 1_000)
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(1_032, tiny, false, true))
        assertEquals(BigBiteAction.SUCCESS, scheduler.onFrame(1_048, tiny, false, true))
    }

    @Test
    fun keepsRetryingWhileIconStillVisibleEvenIfWaitingFlagDrops() {
        val scheduler = BigBiteScheduler()
        primeScheduler(scheduler)
        scheduler.onFrame(1_000, candidate, false, true)
        scheduler.onFrame(1_016, candidate, false, true)
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(1_100, candidate, false, false))
        assertEquals(BigBiteAction.TAP, scheduler.onFrame(1_516, candidate, false, false))
        assertEquals(2, scheduler.attempts)
    }

    @Test
    fun injectionFailureRetriesThenFailsAfterMaxAttempts() {
        val scheduler = BigBiteScheduler()
        primeScheduler(scheduler)
        assertEquals(BigBiteAction.PREPARE, scheduler.onFrame(1_000, candidate, false, true))
        assertEquals(BigBiteAction.TAP, scheduler.onFrame(1_016, candidate, false, true))
        scheduler.onTapFailed(1_020)
        // Masih ada jatah percobaan: rantai tetap aktif dan menunggu RETRY_DELAY_MS.
        assertTrue(scheduler.active)
        assertEquals(1, scheduler.attempts)
        assertEquals(null, scheduler.lastEvent)
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(1_500, candidate, false, true))

        assertEquals(BigBiteAction.TAP, scheduler.onFrame(1_520, candidate, false, true))
        assertEquals(2, scheduler.attempts)
        scheduler.onTapFailed(1_530)
        assertTrue(scheduler.active)
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(2_020, candidate, false, true))

        assertEquals(BigBiteAction.TAP, scheduler.onFrame(2_030, candidate, false, true))
        assertEquals(3, scheduler.attempts)
        scheduler.onTapFailed(2_040)
        assertFalse(scheduler.active)
        assertEquals("inject", scheduler.lastEvent?.reason)
        assertEquals(1_040L, scheduler.lastEvent?.ageMs)
        assertEquals(3, scheduler.lastEvent?.attempts)
    }

    @Test
    fun tapFailureAfterLastAttemptStopsImmediately() {
        val scheduler = BigBiteScheduler()
        primeScheduler(scheduler)
        scheduler.onFrame(1_000, candidate, false, true)
        assertEquals(BigBiteAction.TAP, scheduler.onFrame(1_016, candidate, false, true))
        assertEquals(BigBiteAction.TAP, scheduler.onFrame(1_516, candidate, false, true))
        assertEquals(BigBiteAction.TAP, scheduler.onFrame(2_016, candidate, false, true))
        scheduler.onTapFailed(2_020)
        assertFalse(scheduler.active)
        assertEquals("inject", scheduler.lastEvent?.reason)
        assertEquals(3, scheduler.lastEvent?.attempts)
        assertEquals(1_020L, scheduler.lastEvent?.ageMs)
    }

    @Test
    fun minigameChecksBigBiteWhileBarIsVisibleThenTapsAndSucceeds() {
        val scheduler = BigBiteScheduler()
        // Di MINIGAME bar selalu terlihat; frame pertama hanya menghitung streak.
        assertEquals(
            BigBiteAction.NONE,
            scheduler.onFrame(1_000, candidate, barDetected = true, eligible = true, minigame = true),
        )
        assertFalse(scheduler.active)

        // Frame kedua berurutan: siapkan (lepas hold Tarik) lalu tap frame berikutnya.
        assertEquals(
            BigBiteAction.PREPARE,
            scheduler.onFrame(1_016, candidate, barDetected = true, eligible = true, minigame = true),
        )
        assertTrue(scheduler.active)
        assertEquals(0, scheduler.attempts)

        // Bar yang tetap ada tidak boleh membatalkan tap di MINIGAME.
        assertEquals(
            BigBiteAction.TAP,
            scheduler.onFrame(1_032, candidate, barDetected = true, eligible = true, minigame = true),
        )
        assertEquals(1, scheduler.attempts)

        // Ikon hilang 2 frame -> sukses, bukan batal karena bar.
        assertEquals(
            BigBiteAction.NONE,
            scheduler.onFrame(1_048, null, barDetected = true, eligible = true, minigame = true),
        )
        assertEquals(
            BigBiteAction.SUCCESS,
            scheduler.onFrame(1_064, null, barDetected = true, eligible = true, minigame = true),
        )
        assertEquals("gone", scheduler.lastEvent?.reason)
        assertEquals(1, scheduler.lastEvent?.attempts)
    }

    @Test
    fun minigameIconGoneBeforeConfirmDoesNotInterruptMinigame() {
        val scheduler = BigBiteScheduler()
        assertEquals(
            BigBiteAction.NONE,
            scheduler.onFrame(1_000, candidate, barDetected = true, eligible = true, minigame = true),
        )
        assertEquals(
            BigBiteAction.NONE,
            scheduler.onFrame(1_016, null, barDetected = true, eligible = true, minigame = true),
        )
        assertFalse(scheduler.active)
        assertEquals(0, scheduler.attempts)
        assertEquals(null, scheduler.lastEvent)
        assertEquals(null, scheduler.tapCandidate)
    }

    @Test
    fun minigameRetriesAtLatestPositionWithoutBarCancelling() {
        val scheduler = BigBiteScheduler()
        scheduler.onFrame(1_000, candidate, true, true, minigame = true)
        assertEquals(
            BigBiteAction.PREPARE,
            scheduler.onFrame(1_016, candidate, true, true, minigame = true),
        )
        assertEquals(
            BigBiteAction.TAP,
            scheduler.onFrame(1_032, candidate, true, true, minigame = true),
        )
        val moved = candidate.copy(centerX = 900f, centerY = 400f)
        assertEquals(
            BigBiteAction.NONE,
            scheduler.onFrame(1_100, moved, true, true, minigame = true),
        )
        assertEquals(
            BigBiteAction.NONE,
            scheduler.onFrame(1_516, moved, true, true, minigame = true),
        )
        assertSame(moved, scheduler.tapCandidate)
        assertEquals(
            BigBiteAction.TAP,
            scheduler.onFrame(1_532, moved, true, true, minigame = true),
        )
        assertEquals(2, scheduler.attempts)
    }

    @Test
    fun resetClearsState() {
        val scheduler = BigBiteScheduler()
        primeScheduler(scheduler)
        scheduler.onFrame(1_000, candidate, false, true)
        scheduler.onFrame(1_016, candidate, false, true)
        scheduler.reset()
        assertFalse(scheduler.active)
        assertEquals(0, scheduler.attempts)
        assertEquals(null, scheduler.lastEvent)
        assertEquals(null, scheduler.tapCandidate)
        // Setelah reset, butuh CONFIRM_FRAMES frame berurutan lagi sebelum PREPARE.
        assertEquals(BigBiteAction.NONE, scheduler.onFrame(2_000, candidate, false, true))
        assertFalse(scheduler.active)
        assertEquals(BigBiteAction.PREPARE, scheduler.onFrame(2_016, candidate, false, true))
    }
}
