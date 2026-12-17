package com.fishbot.control

import com.fishbot.vision.BigBiteCandidate

enum class BigBiteAction { NONE, PREPARE, TAP, SUCCESS, FAILED }

data class BigBiteEvent(
    val attempts: Int,
    val ageMs: Long,
    val reason: String,
)

/**
 * Owns the detect-confirm-tap-retry chain. No allocation per frame; events are
 * allocated only when the chain starts or ends.
 *
 * Urutan: [BigBiteAction.PREPARE] sekali saat ikon pertama terlihat (service
 * menghentikan aksi lain dan melepas sentuhan), lalu [BigBiteAction.TAP] di
 * frame kedua berturut-turut, cek ulang tiap [BigBiteTuning.RETRY_DELAY_MS],
 * dan berakhir [BigBiteAction.SUCCESS] saat ikon hilang atau
 * [BigBiteAction.FAILED] saat 3 percobaan habis.
 */
class BigBiteScheduler {
    var active = false
        private set
    var attempts = 0
        private set
    var firstSeenAt = 0L
        private set
    var tapCandidate: BigBiteCandidate? = null
        private set
    var lastEvent: BigBiteEvent? = null
        private set

    private var tapAt = 0L
    private var preTapArea = 0
    private var detectStreak = 0
    private var goneStreak = 0

    fun onFrame(
        now: Long,
        candidate: BigBiteCandidate?,
        barDetected: Boolean,
        waiting: Boolean,
    ): BigBiteAction {
        if (!active) {
            if (candidate == null || !waiting) {
                detectStreak = 0
                return BigBiteAction.NONE
            }
            active = true
            attempts = 0
            firstSeenAt = now
            tapAt = 0L
            tapCandidate = candidate
            preTapArea = candidate.areaPx
            detectStreak = 1
            goneStreak = 0
            lastEvent = null
            return BigBiteAction.PREPARE
        }

        if (barDetected) {
            return finish(now, "bar")
        }

        val gone = candidate == null ||
            candidate.areaPx < preTapArea * BigBiteTuning.GONE_AREA_FRACTION
        if (gone) {
            detectStreak = 0
            goneStreak++
            if (goneStreak >= BigBiteTuning.CONFIRM_FRAMES) {
                return finish(now, "gone")
            }
            return BigBiteAction.NONE
        }
        goneStreak = 0

        // Simpan posisi terbaru; retry selalu mengetuk titik yang paling baru.
        tapCandidate = candidate
        if (now - firstSeenAt > BigBiteTuning.TOTAL_BUDGET_MS) {
            return fail(now, "timeout")
        }
        if (attempts == 0) {
            detectStreak++
            if (detectStreak < BigBiteTuning.CONFIRM_FRAMES) {
                return BigBiteAction.NONE
            }
            return tap(now)
        }
        if (now - tapAt >= BigBiteTuning.RETRY_DELAY_MS) {
            if (attempts >= BigBiteTuning.MAX_ATTEMPTS) {
                return fail(now, "3 attempts")
            }
            return tap(now)
        }
        return BigBiteAction.NONE
    }

    fun onTapFailed(now: Long) {
        if (active) {
            active = false
            lastEvent = BigBiteEvent(attempts, now - firstSeenAt, "inject")
        }
    }

    fun reset() {
        active = false
        attempts = 0
        firstSeenAt = 0L
        tapAt = 0L
        preTapArea = 0
        detectStreak = 0
        goneStreak = 0
        tapCandidate = null
        lastEvent = null
    }

    private fun tap(now: Long): BigBiteAction {
        attempts++
        tapAt = now
        return BigBiteAction.TAP
    }

    private fun finish(now: Long, reason: String): BigBiteAction {
        active = false
        lastEvent = BigBiteEvent(attempts, now - firstSeenAt, reason)
        return BigBiteAction.SUCCESS
    }

    private fun fail(now: Long, reason: String): BigBiteAction {
        active = false
        lastEvent = BigBiteEvent(attempts, now - firstSeenAt, reason)
        return BigBiteAction.FAILED
    }
}
