package com.fishbot.control

import com.fishbot.vision.GameState

enum class AutoAction { TAP_BUTTON, TAP_POPUP, STOP }

/**
 * State machine for one full fishing cycle. Pure logic: returns what the
 * service should do, the service owns coordinates and injection.
 *
 * tap_angkat_on_bite taps the action button once when the orange bite flash
 * appears (or on the WAITING -> MINIGAME edge as fallback); the controller
 * takes over on the next frame.
 */
class AutoFisher(
    private val tapAngkatOnBite: Boolean = true,
    private val idleRetryMs: Long = 3_000,
    private val resultDelayMs: Long = 600,
    private val resultRetryMs: Long = 2_000,
    private val waitingTimeoutMs: Long = 90_000,
    private val minigameTimeoutMs: Long = 90_000,
    private val maxRecoveries: Int = 5,
) {
    data class Decision(val action: AutoAction? = null, val reason: String? = null)

    private var state: GameState? = null
    private var enteredAt = 0L
    private var lastTapAt = -1L
    private var recoveries = 0
    private var biteTapped = false

    var stopped = false
        private set

    fun update(
        detected: GameState?,
        bite: Boolean,
        now: Long,
        features: AutoFeatures = AutoFeatures(),
    ): Decision {
        if (stopped) return Decision()
        if (detected == null) return Decision()

        if (detected != state) {
            val previous = state
            state = detected
            enteredAt = now
            lastTapAt = -1L
            recoveries = 0
            if (detected == GameState.WAITING || detected == GameState.IDLE ||
                detected == GameState.RESULT
            ) {
                biteTapped = false
            }
            if (tapAngkatOnBite &&
                features.minigame &&
                features.mode.reel &&
                detected == GameState.MINIGAME &&
                previous == GameState.WAITING &&
                !biteTapped
            ) {
                lastTapAt = now
                return Decision(AutoAction.TAP_BUTTON)
            }
        }

        when (detected) {
            GameState.IDLE -> {
                // Mode yang tidak mengizinkan tahap lempar tidak boleh menekan tombol.
                if (!features.lempar || !features.mode.cast) return Decision()
                if (lastTapAt >= 0 && now - lastTapAt < idleRetryMs) return Decision()
                if (lastTapAt >= 0 && features.antiStuck) {
                    recoveries++
                    if (recoveries > maxRecoveries) return stop("IDLE tidak pindah ke WAITING")
                }
                lastTapAt = now
                return Decision(AutoAction.TAP_BUTTON)
            }

            GameState.CASTING -> {
                // Fill/release handled by CaptureService through CastController.
            }

            GameState.WAITING -> {
                if (tapAngkatOnBite && features.minigame && features.mode.reel &&
                    bite && !biteTapped
                ) {
                    biteTapped = true
                    lastTapAt = now
                    return Decision(AutoAction.TAP_BUTTON)
                }
                if (features.antiStuck && now - enteredAt > waitingTimeoutMs) {
                    return stop("timeout menunggu gigitan")
                }
            }

            GameState.BIG_BITE -> Unit

            GameState.MINIGAME -> {
                if (features.antiStuck && now - enteredAt > minigameTimeoutMs) {
                    return stop("timeout minigame")
                }
            }

            GameState.RESULT -> {
                if (!features.tutup) return Decision()
                if (lastTapAt < 0) {
                    if (now - enteredAt < resultDelayMs) return Decision()
                } else if (now - lastTapAt < resultRetryMs) {
                    return Decision()
                }
                if (lastTapAt >= 0 && features.antiStuck) {
                    recoveries++
                    if (recoveries > maxRecoveries) return stop("popup RESULT tidak hilang")
                }
                lastTapAt = now
                return Decision(AutoAction.TAP_POPUP)
            }
        }
        return Decision()
    }

    fun reset() {
        state = null
        enteredAt = 0L
        lastTapAt = -1L
        recoveries = 0
        biteTapped = false
        stopped = false
    }

    private fun stop(reason: String): Decision {
        stopped = true
        return Decision(AutoAction.STOP, reason)
    }
}
