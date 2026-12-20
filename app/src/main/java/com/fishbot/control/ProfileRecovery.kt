package com.fishbot.control

import com.fishbot.vision.PanelKind

enum class ProfileAction { TAP_SCRIM, TAP_CLOSE, STOP }

/**
 * Recovery panel profil pemain lain: tap scrim di luar panel lalu fallback
 * tombol X dialog, hanya selama panel masih terlihat di frame terbaru. Tunggu
 * ACK lalu tunggu panel hilang. Back tidak dipakai. Setelah [maxAttempts]
 * gagal, bot dihentikan.
 */
class ProfileRecovery(
    private val retryMs: Long = 900L,
    private val maxAttempts: Int = 3,
    private val confirmFrames: Int = 2,
) {
    data class Decision(val action: ProfileAction? = null, val reason: String? = null)

    private var active = false
    private var framesSeen = 0
    private var attempts = 0
    private var pending = false
    private var ackedAt = -1L
    private var stopped = false

    fun update(panel: PanelKind, now: Long): Decision {
        if (panel != PanelKind.PROFILE) {
            reset()
            return Decision()
        }
        if (stopped) return Decision()
        if (!active) {
            active = true
            framesSeen = 0
            attempts = 0
            pending = false
            ackedAt = -1L
        }
        framesSeen++
        if (framesSeen < confirmFrames) return Decision()
        if (pending) return Decision()
        if (attempts == 0) {
            return tap(now)
        }
        if (ackedAt >= 0 && now - ackedAt < retryMs) return Decision()
        if (attempts >= maxAttempts) {
            stopped = true
            return Decision(ProfileAction.STOP, "panel profil tidak bisa ditutup")
        }
        return tap(now)
    }

    fun onTapAcked(now: Long) {
        if (!pending) return
        pending = false
        ackedAt = now
    }

    fun onTapFailed(now: Long) = onTapAcked(now)

    fun reset() {
        active = false
        framesSeen = 0
        attempts = 0
        pending = false
        ackedAt = -1L
        stopped = false
    }

    private fun tap(now: Long): Decision {
        pending = true
        ackedAt = -1L
        attempts++
        val action = when (attempts) {
            1 -> ProfileAction.TAP_SCRIM
            2 -> ProfileAction.TAP_CLOSE
            else -> ProfileAction.TAP_SCRIM
        }
        return Decision(action)
    }
}
