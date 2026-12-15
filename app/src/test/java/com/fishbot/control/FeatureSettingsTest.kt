package com.fishbot.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureSettingsTest {

    @Test
    fun bagFullAndBigBiteStayOnEvenWhenAppliedOff() {
        FeatureSettings.apply(AutoFeatures(bagPenuh = false, boss = false))
        val snapshot = FeatureSettings.snapshot()
        assertTrue(snapshot.bagPenuh)
        assertTrue(snapshot.boss)
    }

    @Test
    fun modeIsKeptInSnapshot() {
        FeatureSettings.apply(AutoFeatures(mode = FishingMode.CAST_REEL))
        assertEquals(FishingMode.CAST_REEL, FeatureSettings.snapshot().mode)
        FeatureSettings.apply(AutoFeatures())
    }

    @Test
    fun unknownModeKeyFallsBackToFull() {
        assertEquals(FishingMode.FULL, FishingMode.fromKey(null))
        assertEquals(FishingMode.FULL, FishingMode.fromKey("entah"))
        assertEquals(FishingMode.REEL, FishingMode.fromKey("REEL"))
    }
}
