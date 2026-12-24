package com.fishbot.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TapAliveDebounceTest {

    @Test
    fun needsConsecutiveFailuresBeforeTriggering() {
        val debounce = TapAliveDebounce(limit = 3)
        assertFalse(debounce.fail())
        assertEquals(1, debounce.failuresSoFar)
        assertFalse(debounce.fail())
        assertEquals(2, debounce.failuresSoFar)
        assertTrue(debounce.fail())
        assertEquals(3, debounce.failuresSoFar)
    }

    @Test
    fun successResetsFailureStreak() {
        val debounce = TapAliveDebounce(limit = 3)
        assertFalse(debounce.fail())
        assertFalse(debounce.fail())
        debounce.ok()
        assertEquals(0, debounce.failuresSoFar)
        assertFalse(debounce.fail())
        assertFalse(debounce.fail())
        assertTrue(debounce.fail())
    }

    @Test
    fun transientSingleFailureDoesNotPause() {
        val debounce = TapAliveDebounce(limit = 3)
        repeat(5) {
            debounce.ok()
            assertFalse(debounce.fail())
        }
    }

    @Test
    fun resetClearsStreak() {
        val debounce = TapAliveDebounce(limit = 2)
        assertFalse(debounce.fail())
        debounce.reset()
        assertEquals(0, debounce.failuresSoFar)
        assertFalse(debounce.fail())
        assertTrue(debounce.fail())
    }
}
