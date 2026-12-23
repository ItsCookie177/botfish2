package com.fishbot.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorBackdropTest {
    @Test
    fun editorBlurAndScrimTokensStayInSpec() {
        assertTrue(OverlayTokens.EDITOR_BLUR_RADIUS_DP in 24..32)
        assertTrue(OverlayTokens.EDITOR_SCRIM_BLUR_ALPHA in 0.30f..0.40f)
        assertEquals(0.70f, OverlayTokens.EDITOR_FALLBACK_SCRIM_ALPHA, 0.001f)
    }

    @Test
    fun editorTransitionsUseFastAndBaseTokens() {
        assertEquals(120, OverlayTokens.DURATION_FAST_MS)
        assertEquals(240, OverlayTokens.DURATION_BASE_MS)
    }
}
