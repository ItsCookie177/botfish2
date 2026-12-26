package com.fishbot.capture

import com.fishbot.vision.BarReading
import com.fishbot.vision.BigBiteCandidate
import com.fishbot.vision.ExcludedBigBite
import com.fishbot.vision.Frame
import com.fishbot.vision.GameState
import com.fishbot.vision.NormPoint
import com.fishbot.vision.PanelKind

/** Latest detection snapshot shared with the preview UI / overlay HUD. */
data class PreviewData(
    val frame: Frame,
    val rawState: GameState?,
    val panel: PanelKind = PanelKind.NONE,
    val state: GameState?,
    val bar: BarReading?,
    val castFill: Float?,
    val bite: Boolean,
    val fps: Float,
    val timestampMs: Long,
    val castDebug: String? = null,
    val bigBiteActive: Boolean = false,
    val bigBite: BigBiteCandidate? = null,
    val bigBiteExcluded: List<ExcludedBigBite> = emptyList(),
)

object CaptureBus {
    val preview = kotlinx.coroutines.flow.MutableStateFlow<PreviewData?>(null)
    val running = kotlinx.coroutines.flow.MutableStateFlow(false)
    val message = kotlinx.coroutines.flow.MutableStateFlow("capture belum aktif")
    val auto = kotlinx.coroutines.flow.MutableStateFlow("auto: -")
    /** Titik tengah tombol lempar hasil Deteksi HUD, dipakai action service. */
    val buttonPoint = kotlinx.coroutines.flow.MutableStateFlow<NormPoint?>(null)
    /** Overlay menu minta analisis frame dijeda; capture tetap hidup. */
    val analysisPaused = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** Bot tetap jalan saat menu terbuka; analisis diturunkan prioritasnya. */
    val analysisLowPriority = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** Rantai tap big bite aktif: overlay harus tidak menutupi/menelan tap. */
    val bigBiteTapping = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** True setelah overlay benar-benar melepas pil/menu (pass-through siap). */
    val bigBitePassThroughReady = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** True selama ToggleOverlayService hidup (pil/panel bisa ditampilkan). */
    val overlayRunning = kotlinx.coroutines.flow.MutableStateFlow(false)
}
