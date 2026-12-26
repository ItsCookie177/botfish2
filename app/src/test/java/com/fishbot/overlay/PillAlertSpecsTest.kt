package com.fishbot.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PillAlertSpecsTest {
    @Test
    fun everyEventHasVibratePatternAndTone() {
        for (event in PillEvent.entries) {
            val spec = PillAlertSpecs.of(event)
            assertTrue("$event pattern empty", spec.vibratePattern.isNotEmpty())
            assertTrue("$event pattern negative", spec.vibratePattern.all { it > 0L })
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
