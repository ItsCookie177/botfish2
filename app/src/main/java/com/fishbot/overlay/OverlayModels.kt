package com.fishbot.overlay

import com.fishbot.control.AutoFeatures

data class OverlayUi(
    val botRunning: Boolean = false,
    val captureRunning: Boolean = false,
    val backend: String? = null,
    val elapsedMs: Long = 0L,
    val features: AutoFeatures = AutoFeatures(),
    val delayMs: Int = OverlayTokens.DEFAULT_DELAY_MS,
    val settings: OverlaySettings = OverlaySettings(),
    val stageLabel: String = "Siap",
    val errorText: String? = null,
    val fishCount: Int = 0,
    val casts: Int = 0,
    val bigBiteCount: Int = 0,
    val pillConfig: PillConfig = PillConfig(),
    val captureHistory: List<CaptureHistoryEntry> = emptyList(),
    val onOffElapsedMs: Long = 0L,
    val countdownRemainingMs: Long? = null,
    val bagFull: Boolean = false,
    val blurSupported: Boolean = true,
    val blurNote: String? = null,
    /** True hanya saat blur-behind asli aktif di window panel menu. */
    val panelBlurActive: Boolean = false,
    val versionName: String = "1.0.0",
    val menuOpen: Boolean = false,
    val detectingHud: Boolean = false,
    val panel: PanelState = PanelState(),
    /** Preferensi pengguna liquid glass (tersimpan, dibagi dengan aplikasi). */
    val liquidGlassUserEnabled: Boolean = true,
    /** Efektif: preferensi pengguna dan baterai di atas ambang. */
    val liquidGlassActive: Boolean = true,
    val liquidGlassNote: String? = null,
)

enum class MenuPhase { Closed, Opening, Open, Closing }
