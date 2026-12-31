package com.fishbot.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassBatteryPolicyTest {

    @Test
    fun cutoffIsTwentyPercent() {
        assertEquals(20, GlassBatteryPolicy.CUTOFF_PERCENT)
    }

    @Test
    fun percentOfParsesAndRejectsInvalidData() {
        assertEquals(15, GlassBatteryPolicy.percentOf(15, 100))
        assertEquals(33, GlassBatteryPolicy.percentOf(1, 3))
        assertEquals(100, GlassBatteryPolicy.percentOf(120, 100))
        assertEquals(0, GlassBatteryPolicy.percentOf(0, 100))
        assertNull(GlassBatteryPolicy.percentOf(-1, 100))
        assertNull(GlassBatteryPolicy.percentOf(15, 0))
        assertNull(GlassBatteryPolicy.percentOf(15, -1))
    }

    @Test
    fun forcedOffOnlyBelowCutoff() {
        assertTrue(GlassBatteryPolicy.isForcedOff(BatteryState(percent = 19)))
        assertFalse(GlassBatteryPolicy.isForcedOff(BatteryState(percent = 20)))
        assertFalse(GlassBatteryPolicy.isForcedOff(BatteryState(percent = 80)))
        assertFalse(GlassBatteryPolicy.isForcedOff(BatteryState(percent = null)))
    }

    @Test
    fun effectiveRespectsUserPreferenceAndBattery() {
        assertFalse(GlassBatteryPolicy.isEffective(false, BatteryState(percent = 90)))
        assertFalse(GlassBatteryPolicy.isEffective(true, BatteryState(percent = 19)))
        assertTrue(GlassBatteryPolicy.isEffective(true, BatteryState(percent = 20)))
        assertTrue(GlassBatteryPolicy.isEffective(true, BatteryState(percent = null)))
        assertFalse(GlassBatteryPolicy.isEffective(false, BatteryState(percent = null)))
    }

    @Test
    fun chargingDoesNotBypassCutoff() {
        val lowCharging = BatteryState(percent = 15, charging = true)
        assertTrue(GlassBatteryPolicy.isForcedOff(lowCharging))
        assertFalse(GlassBatteryPolicy.isEffective(true, lowCharging))
    }

    @Test
    fun autoOffReasonExplainsLowBatteryOnlyWhenForced() {
        assertEquals(
            "Nonaktif otomatis: baterai 15% (< 20%)",
            GlassBatteryPolicy.autoOffReason(BatteryState(percent = 15)),
        )
        assertNull(GlassBatteryPolicy.autoOffReason(BatteryState(percent = 20)))
        assertNull(GlassBatteryPolicy.autoOffReason(BatteryState(percent = null)))
    }
}
