package com.fishbot.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BagCheckSchedulerTest {

    @Test
    fun confirmsFullBeforeCast() {
        val bag = BagCheckScheduler()
        bag.arm(0)
        assertTrue(bag.pending)
        assertEquals(BagCheckOutcome.WAITING, bag.onFrame(299, full = true, readable = true))
        assertEquals(BagCheckOutcome.WAITING, bag.onFrame(300, full = true, readable = true))
        assertEquals(BagCheckOutcome.FULL, bag.onFrame(304, full = true, readable = true))
        assertFalse(bag.pending)
    }

    @Test
    fun repeatedArmKeepsOneCheck() {
        val bag = BagCheckScheduler()
        bag.arm(0)
        bag.arm(100)
        assertEquals(BagCheckOutcome.WAITING, bag.onFrame(299, true, true))
        assertEquals(BagCheckOutcome.WAITING, bag.onFrame(300, true, true))
        assertEquals(BagCheckOutcome.FULL, bag.onFrame(304, true, true))
    }

    @Test
    fun notFullAllowsCast() {
        val bag = BagCheckScheduler()
        bag.arm(0)
        assertEquals(BagCheckOutcome.WAITING, bag.onFrame(300, false, true))
        assertEquals(BagCheckOutcome.NOT_FULL, bag.onFrame(320, false, true))
        assertFalse(bag.pending)
        assertEquals(BagCheckOutcome.NONE, bag.onFrame(340, false, true))
    }

    @Test
    fun flickerIsNotFull() {
        val bag = BagCheckScheduler()
        bag.arm(0)
        bag.onFrame(300, true, true)
        assertEquals(BagCheckOutcome.NOT_FULL, bag.onFrame(320, false, true))
        assertFalse(bag.pending)
    }

    @Test
    fun unreadableDoesNotStop() {
        val bag = BagCheckScheduler()
        bag.arm(0)
        assertEquals(BagCheckOutcome.UNREADABLE, bag.onFrame(300, false, readable = false))
        assertFalse(bag.pending)
    }

    @Test
    fun staleSecondFrameIsUnreadable() {
        val bag = BagCheckScheduler()
        bag.arm(0)
        bag.onFrame(300, true, true)
        assertEquals(BagCheckOutcome.UNREADABLE, bag.onFrame(801, true, true))
        assertFalse(bag.pending)
    }

    @Test
    fun abortClearsPendingCheck() {
        val bag = BagCheckScheduler()
        bag.arm(0)
        bag.abort()
        assertFalse(bag.pending)
        assertEquals(BagCheckOutcome.NONE, bag.onFrame(300, true, true))
    }
}
