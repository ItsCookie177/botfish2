package com.fishbot.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BigBiteStopGateTest {
    @Test
    fun defaultModeIsTapThenStop() {
        assertEquals(BigBiteResponse.TAP_THEN_STOP, BigBiteTuning.BIG_BITE_ACTION)
    }

    @Test
    fun claimsOnlyOncePerEvent() {
        val gate = BigBiteStopGate()
        assertTrue(gate.claim())
        assertTrue(gate.handled)
        assertFalse(gate.claim())
        gate.reset()
        assertFalse(gate.handled)
        assertTrue(gate.claim())
    }
}
