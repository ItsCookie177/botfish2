package com.fishbot.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PillConfigTest {

    @Test
    fun defaultConfigMatchesPrototype() {
        val c = PillConfig().normalized()
        assertEquals(listOf(PillSlot.BOT, PillSlot.INFO, PillSlot.STAT, PillSlot.MENU), c.order)
        assertTrue(c.showBot && c.showTimer && c.showStage && c.showStats)
        assertTrue(c.statFish)
        assertFalse(c.statCast || c.statBigBite || c.statRate)
        assertEquals(PillTimerMode.PER_ON_OFF, c.timerMode)
        assertEquals(PillTimerFormat.HOUR_MIN_SEC, c.timerFormat)
        assertEquals(100, c.pillRadius)
        assertEquals(100, c.buttonRadius)
        assertFalse(c.countdownEnabled)
        assertEquals(60, c.countdownMinutes)
        assertFalse(c.targetEnabled)
        assertEquals(100, c.targetFish)
        assertEquals(100, c.opacity)
        assertEquals(100, c.fontScale)
        assertEquals(null, c.shadow)
        assertEquals(null, c.borderDp)
        assertEquals(0, c.blurDp)
        assertFalse(c.vertical)
        PillEvent.entries.forEach { event ->
            assertTrue(c.event(event).vibrate)
            assertFalse(c.event(event).sound)
        }
    }

    @Test
    fun normalizedAlwaysKeepsMenuAndUniqueSlots() {
        val c = PillConfig(order = listOf(PillSlot.MENU, PillSlot.BOT, PillSlot.BOT)).normalized()
        assertEquals(listOf(PillSlot.MENU, PillSlot.BOT, PillSlot.INFO, PillSlot.STAT), c.order)
        assertTrue(PillSlot.MENU in c.order)
    }

    @Test
    fun normalizedClampsNumericRanges() {
        val c = PillConfig(
            pillRadius = 150,
            buttonRadius = -5,
            opacity = 5,
            fontScale = 300,
            shadow = 130,
            borderDp = 9,
            blurDp = 99,
            countdownMinutes = 1,
            targetFish = 999,
        ).normalized()
        assertEquals(100, c.pillRadius)
        assertEquals(0, c.buttonRadius)
        assertEquals(30, c.opacity)
        assertEquals(140, c.fontScale)
        assertEquals(100, c.shadow)
        assertEquals(6, c.borderDp)
        assertEquals(24, c.blurDp)
        assertEquals(5, c.countdownMinutes)
        assertEquals(500, c.targetFish)
    }

    @Test
    fun timerFormatsMatchPrototype() {
        assertEquals("1:02:05", PillFormatting.formatTime(3725, PillTimerFormat.HOUR_MIN_SEC))
        assertEquals("62:05", PillFormatting.formatTime(3725, PillTimerFormat.MIN_SEC))
        assertEquals("1j 02m 05d", PillFormatting.formatTime(3725, PillTimerFormat.WORDS))
        assertEquals("2m 05d", PillFormatting.formatTime(125, PillTimerFormat.WORDS))
        assertEquals("05d", PillFormatting.formatTime(5, PillTimerFormat.WORDS))
        assertEquals("0:00:00", PillFormatting.formatTime(0, PillTimerFormat.HOUR_MIN_SEC))
    }

    @Test
    fun countdownAndTargetChip() {
        val c = PillConfig(countdownEnabled = true, countdownMinutes = 60, targetEnabled = true, targetFish = 100)
        assertEquals("57:55", PillFormatting.timerText(125_000, c.copy(timerFormat = PillTimerFormat.MIN_SEC)))
        assertEquals("0:57:55", PillFormatting.timerText(125_000, c))
        assertEquals("0:00:00", PillFormatting.timerText(10_000_000, c))
        assertEquals("24/100", PillFormatting.fishChipText(24, c))
        assertEquals("24", PillFormatting.fishChipText(24, c.copy(targetEnabled = false)))
    }

    @Test
    fun ratePerHourAndChips() {
        assertEquals(0, PillFormatting.ratePerHour(10, 59))
        assertEquals(23, PillFormatting.ratePerHour(24, 3725))
        val c = PillConfig(statFish = true, statCast = true, statBigBite = true, statRate = true)
        assertEquals(
            listOf("24", "31", "3", "23/j"),
            c.selectedChips().map { PillFormatting.chipValue(it, 24, 31, 3, 3725, c) },
        )
    }

    @Test
    fun captureHistoryCodecRoundTripsAndLimits() {
        val entries = (1..35).map { i ->
            CaptureHistoryEntry(i.toLong(), i * 60L, i, i * 2, i / 3)
        }
        val decoded = CaptureHistoryCodec.decode(CaptureHistoryCodec.encode(entries))
        assertEquals(CAPTURE_HISTORY_MAX, decoded.size)
        assertEquals(entries.first(), decoded.first())
        assertEquals(CAPTURE_HISTORY_MAX, decoded.last().fish)
        assertEquals(emptyList<CaptureHistoryEntry>(), CaptureHistoryCodec.decode("rusak|1"))
    }

    @Test
    fun movedSlotSwapsAndKeepsAllSlots() {
        val c = PillConfig()
        val moved = c.movedSlot(0, 1)
        assertEquals(listOf(PillSlot.INFO, PillSlot.BOT, PillSlot.STAT, PillSlot.MENU), moved.order)
        assertEquals(c.order, moved.movedSlot(1, -1).order)
        assertEquals(c.order, c.movedSlot(0, -1).order)
        assertEquals(c.order, c.movedSlot(3, 1).order)
    }

    @Test
    fun presetsResetContentAndKeepAlerts() {
        assertEquals(15, PillPresets.all.size)
        val current = PillConfig(
            opacity = 55,
            vertical = true,
            events = mapOf(PillEvent.BIG_BITE to PillEventAlert(vibrate = false, sound = true)),
        )
        val next = PillPresets.all.first { it.name == "Minimal" }.applyTo(current)
        assertEquals(100, next.opacity)
        assertFalse(next.vertical)
        assertFalse(next.showStats)
        assertTrue(PillSlot.MENU in next.order)
        assertEquals(PillEventAlert(vibrate = false, sound = true), next.event(PillEvent.BIG_BITE))
        val sprint = PillPresets.all.first { it.name == "Sprint 30 menit" }.applyTo(current)
        assertTrue(sprint.countdownEnabled)
        assertEquals(30, sprint.countdownMinutes)
        assertEquals(PillTimerFormat.MIN_SEC, sprint.timerFormat)
    }

    @Test
    fun editHistoryCoalescesWithinWindowAndSupportsRedo() {
        val a = PillConfig()
        var h = PillEditHistory(current = a)
        h = h.change(a.copy(opacity = 90), coalesce = true, now = 1000)
        h = h.change(a.copy(opacity = 80), coalesce = true, now = 1500)
        assertEquals(1, h.undo.size)
        h = h.change(a.copy(opacity = 70), coalesce = true, now = 2400)
        assertEquals(2, h.undo.size)
        h = h.undo(now = 3000)
        assertEquals(a.copy(opacity = 80), h.current)
        assertTrue(h.canRedo)
        h = h.redo(now = 3100)
        assertEquals(a.copy(opacity = 70), h.current)
        h = h.change(a.copy(fontScale = 90), coalesce = false, now = 3200)
        assertFalse(h.canRedo)
        assertEquals(a.copy(opacity = 70), h.undo.last())
    }
}
