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
    fun bigBiteDefaultsAreOnAndTwoSeconds() {
        FeatureSettings.apply(AutoFeatures())
        val snapshot = FeatureSettings.snapshot()
        assertTrue(snapshot.bigBiteAutoTap)
        assertTrue(snapshot.bigBiteVibrate)
        assertEquals(2_000, snapshot.bigBiteVibrateMs)
    }

    @Test
    fun bigBiteSettingsAreKeptInSnapshot() {
        FeatureSettings.apply(
            AutoFeatures(
                bigBiteAutoTap = false,
                bigBiteVibrate = false,
                bigBiteVibrateMs = 5_000,
            ),
        )
        val snapshot = FeatureSettings.snapshot()
        assertEquals(false, snapshot.bigBiteAutoTap)
        assertEquals(false, snapshot.bigBiteVibrate)
        assertEquals(5_000, snapshot.bigBiteVibrateMs)
        FeatureSettings.apply(AutoFeatures())
    }

    @Test
    fun bigBiteVibrateDurationSnapsAndClamps() {
        assertEquals(500, BigBiteTuning.snapVibrateMs(0))
        assertEquals(500, BigBiteTuning.snapVibrateMs(499))
        assertEquals(500, BigBiteTuning.snapVibrateMs(500))
        assertEquals(1_500, BigBiteTuning.snapVibrateMs(1_500))
        assertEquals(2_000, BigBiteTuning.snapVibrateMs(1_900))
        assertEquals(5_000, BigBiteTuning.snapVibrateMs(9_000))
    }

    @Test
    fun unknownModeKeyFallsBackToFull() {
        assertEquals(FishingMode.FULL, FishingMode.fromKey(null))
        assertEquals(FishingMode.FULL, FishingMode.fromKey("entah"))
        assertEquals(FishingMode.REEL, FishingMode.fromKey("REEL"))
    }
}
