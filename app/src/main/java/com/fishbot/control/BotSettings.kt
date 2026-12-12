package com.fishbot.control

import kotlinx.coroutines.flow.MutableStateFlow

enum class CastMode { HOLD, TAP_TAP }

/**
 * Runtime settings for the casting stage. Plain vars: the service reads them
 * every frame, the settings UI writes them. Persistence comes later.
 */
object BotSettings {
    /** Overlay ON/OFF switch; capture keeps running, auto injection pauses. */
    @Volatile var running = false
    @Volatile var error: String? = null
    @Volatile var castMode = CastMode.HOLD
    @Volatile var castThreshold = 0.92f
    @Volatile var castMaxHoldMs = 4_000L
    @Volatile var castAdaptive = true
    @Volatile var castLatencyMs = 120L

    /** cast_release_delay_ms, shared with the overlay "Delay lempar" slider. */
    val castDelay = MutableStateFlow(1_400L)
    /** False = fixed slider hold; true = bar-predictive scheduler. */
    @Volatile var castPredictive = false

    /** Pill shows "Tas penuh" in red until this uptime; bot is already OFF. */
    @Volatile var bagAlertUntil = 0L

    /** Last stop was a big-fish event; consumed by the history entry. */
    @Volatile var bigBiteStop = false
}
