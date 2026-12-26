package com.fishbot.control

import com.fishbot.vision.PanelKind

/** Penanda frame terakhir yang sudah dianalisis di thread capture. */
data class FrameStamp(
    val seq: Long,
    val panel: PanelKind,
    val atMs: Long,
)

/**
 * Guard freshness untuk tap popup hasil: tap hanya boleh dikirim bila frame
 * yang memicu tap belum basi dan frame yang lebih baru (kalau sudah ada) masih
 * memperlihatkan panel RESULT.
 */
object TapFreshness {
    const val POPUP_TAP_MAX_AGE_MS = 350L

    fun isFresh(
        tapped: FrameStamp?,
        latest: FrameStamp?,
        nowMs: Long,
        maxAgeMs: Long = POPUP_TAP_MAX_AGE_MS,
    ): Boolean {
        if (tapped == null || latest == null) return false
        val age = nowMs - tapped.atMs
        if (age < 0L || age > maxAgeMs) return false
        return latest.seq == tapped.seq || latest.panel == PanelKind.RESULT
    }

    /**
     * Freshness tap big bite: frame asal belum basi dan bila sudah ada frame
     * lebih baru, ikon big bite harus masih terlihat di frame terbaru.
     */
    fun isBigBiteFresh(
        tapped: FrameStamp?,
        latest: FrameStamp?,
        latestHasBigBite: Boolean,
        nowMs: Long,
        maxAgeMs: Long = POPUP_TAP_MAX_AGE_MS,
    ): Boolean {
        if (tapped == null || latest == null) return false
        val age = nowMs - tapped.atMs
        if (age < 0L || age > maxAgeMs) return false
        if (latest.seq == tapped.seq) return true
        return latest.seq > tapped.seq && latest.atMs >= tapped.atMs && latestHasBigBite
    }
}
