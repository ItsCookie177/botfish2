package com.fishbot.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CastPlannerTest {

    private val frameMs = 16L

    private fun planner(trimMs: Long = 0L): CastPlanner = CastPlanner().apply {
        start(
            holdStartMs = 0L,
            durationMs = CastTuning.INITIAL_D_MS,
            latencyMs = CastTuning.INITIAL_L_MS,
            offsetMs = CastTuning.TARGET_OFFSET_MS,
            trimMs = trimMs,
        )
    }

    private fun run(
        planner: CastPlanner,
        ratioAt: (Long) -> Float?,
    ): Pair<Long, CastPlanner.Decision>? {
        var t = 0L
        while (t <= 4_000L) {
            val decision = planner.update(ratioAt(t), t)
            if (decision.release) return t to decision
            t += frameMs
        }
        return null
    }

    @Test
    fun normalBarReleasesNearFullWindow() {
        val p = planner()
        val startT = 100L
        val result = run(p) { t ->
            if (t < startT) null else ((t - startT) / 1_050f).coerceIn(0f, 1f)
        }
        assertNotNull(result)
        val (t, decision) = result!!
        assertTrue(decision.mode == CastPlanner.Mode.PREDICTED ||
            decision.mode == CastPlanner.Mode.EARLY_FULL)
        assertTrue(decision.ratio != null && decision.ratio!! >= 0.9f)
        assertEquals(p.sendAtMs.toFloat(), t.toFloat(), 64f)
    }

    @Test
    fun slowBarWaitsForFull() {
        val p = planner()
        val startT = 100L
        val result = run(p) { t ->
            if (t < startT) null else ((t - startT) / 1_400f).coerceIn(0f, 1f)
        }
        assertNotNull(result)
        val (t, _) = result!!
        assertTrue(t >= startT + 1_200L)
        assertTrue(t <= startT + 1_600L)
    }

    @Test
    fun fastJumpReleasesEarlyFull() {
        val p = planner()
        var t = 0L
        var released: CastPlanner.Decision? = null
        while (t < 1_000L) {
            val ratio = when {
                t < 64L -> null
                t < 80L -> 0.02f
                t < 96L -> 0.2f
                else -> 1f
            }
            val d = p.update(ratio, t)
            if (d.release) {
                released = d
                break
            }
            t += frameMs
        }
        assertNotNull(released)
        assertEquals(CastPlanner.Mode.EARLY_FULL, released!!.mode)
        assertTrue(t < 500L)
    }

    @Test
    fun missingBarFallsBack() {
        val p = planner()
        val result = run(p) { null }
        assertNotNull(result)
        assertEquals(CastPlanner.Mode.FALLBACK, result!!.second.mode)
        assertTrue(result.first >= 2_500L)
    }

    @Test
    fun unreadableBarFallsBack() {
        val p = planner()
        val result = run(p) { t -> if (t % 48L < 16L) null else 0.2f }
        assertNotNull(result)
        assertEquals(CastPlanner.Mode.FALLBACK, result!!.second.mode)
    }

    @Test
    fun droppedFramesStillReleaseInWindow() {
        val p = planner()
        val startT = 100L
        var t = 0L
        var releasedAt = -1L
        while (t <= 4_000L) {
            val ratio = if (t < startT) null else ((t - startT) / 1_050f).coerceIn(0f, 1f)
            if (p.update(ratio, t).release) {
                releasedAt = t
                break
            }
            t += 100L
        }
        assertTrue(releasedAt > 0L)
        assertTrue(kotlin.math.abs(releasedAt - (startT + 1_110L)) <= 120L)
    }

    @Test
    fun trimShiftsPredictedSendTime() {
        val base = planner()
        val trimmed = planner(trimMs = 100L)
        val startT = 100L
        run(base) { t -> if (t < startT) null else ((t - startT) / 1_050f).coerceIn(0f, 1f) }
        run(trimmed) { t -> if (t < startT) null else ((t - startT) / 1_050f).coerceIn(0f, 1f) }
        assertEquals(base.sendAtMs + 100L, trimmed.sendAtMs)
    }
}
