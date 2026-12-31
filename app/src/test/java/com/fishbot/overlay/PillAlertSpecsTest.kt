package com.fishbot.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PillAlertSpecsTest {
    @Test
    fun everyEventHasVibratePatternAndTone() {
        for (event in PillEvent.entries) {
            val spec = PillAlertSpecs.of(event)
            val pattern = spec.vibratePattern
            assertTrue("$event pattern empty", pattern.isNotEmpty())
            assertTrue("$event pattern negative", pattern.all { it >= 0L })
            assertTrue("$event segmen setelah jeda harus positif", pattern.drop(1).all { it > 0L })
            assertEquals("$event harus mulai dari jeda 0", 0L, pattern.first())
            assertEquals("$event pola harus berpasangan off/on", 0, pattern.size % 2)
            val onMs = pattern.withIndex().filter { it.index % 2 == 1 }.sumOf { it.value }
            assertTrue("$event total getar terlalu pendek: ${onMs}ms", onMs >= 400L)
            assertTrue("$event tone=${spec.toneHz}", spec.toneHz in 100..2000)
        }
    }

    @Test
    fun defaultEventsVibrateOnAndSoundOff() {
        val config = PillConfig()
        for (event in PillEvent.entries) {
            val alert = config.event(event)
            assertTrue("$event vibrate default", alert.vibrate)
            assertEquals("$event sound default", false, alert.sound)
        }
    }
}
