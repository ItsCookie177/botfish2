package com.fishbot.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardedTapTest {

    @Test
    fun evaluatesOnceAndCachesDenial() {
        var calls = 0
        val gate = GuardedTap {
            calls++
            false
        }
        assertFalse(gate.allow())
        assertFalse(gate.allow())
        assertEquals(1, calls)
    }

    @Test
    fun cachesAllowanceForUpEvent() {
        var calls = 0
        val gate = GuardedTap {
            calls++
            true
        }
        assertTrue(gate.allow())
        assertTrue(gate.allow())
        assertEquals(1, calls)
    }

    @Test
    fun exceptionCountsAsDenied() {
        val gate = GuardedTap { error("rusak") }
        assertFalse(gate.allow())
        assertFalse(gate.allow())
    }

    @Test
    fun defaultBackendMethodSkipsTapWhenStale() {
        val backend = RecordingBackend()
        assertEquals(0L, backend.tapTrackedWhen(1f, 2f, fresh = { false }))
        assertEquals(0, backend.taps)
        assertEquals(0L, backend.tapTrackedWhen(1f, 2f, fresh = { error("rusak") }))
        assertEquals(0, backend.taps)
        assertEquals(7L, backend.tapTrackedWhen(1f, 2f, fresh = { true }))
        assertEquals(1, backend.taps)
    }

    private class RecordingBackend : InputBackend {
        override val name: String = "rekap"
        var taps = 0
            private set

        override fun down(x: Float, y: Float): Long = 0L
        override fun up(): Long = 0L
        override fun tap(x: Float, y: Float): Long = 0L
        override fun tapTracked(x: Float, y: Float, holdMs: Long): Long {
            taps++
            return 7L
        }

        override fun close() = Unit
    }
}
