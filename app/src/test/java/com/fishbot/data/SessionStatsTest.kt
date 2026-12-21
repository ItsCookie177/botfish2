package com.fishbot.data

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionStatsTest {

    private val zone = TimeZone.getTimeZone("UTC")

    private fun time(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 0,
        minute: Int = 0,
        zone: TimeZone = this.zone,
    ): Long = Calendar.getInstance(zone).apply {
        clear()
        set(year, month - 1, day, hour, minute, 0)
    }.timeInMillis

    private fun record(
        startedAt: Long,
        fish: Int,
        attempts: Int = fish,
        wins: Int = fish,
        big: Int = 0,
        durationSec: Long = 3600,
    ) = SessionRecord(
        startedAt = startedAt,
        endedAt = startedAt + durationSec * 1000,
        durationSec = durationSec,
        fish = fish,
        minigameAttempts = attempts,
        minigameWins = wins,
        bigBite = big,
        status = SessionStatus.SELESAI,
        cause = null,
        mode = "Penuh",
        tapMethod = "Shizuku",
    )

    @Test
    fun weekHasSevenDayBucketsAndSumsFishPerDay() {
        // Rabu 2026-06-17 12:00 UTC
        val now = time(2026, 6, 17, 12)
        val records = listOf(
            record(time(2026, 6, 17, 1), fish = 5),
            record(time(2026, 6, 17, 9), fish = 3),
            record(time(2026, 6, 15, 20), fish = 7),
            record(time(2026, 6, 11, 0), fish = 2), // hari pertama jendela
            record(time(2026, 6, 10, 23), fish = 99), // di luar jendela
        )
        val data = SessionStats.build(records, StatsRange.WEEK, now, zone)

        assertEquals("Tangkapan per hari", data.title)
        assertEquals(7, data.points.size)
        assertEquals(listOf("Kam", "Jum", "Sab", "Min", "Sen", "Sel", "Rab"), data.points.map { it.label })
        assertEquals(listOf(2, 0, 0, 0, 7, 0, 8), data.points.map { it.value })

        val expectedAvg = (2 + 0 + 0 + 0 + 7 + 0 + 8) / 7f
        assertEquals(expectedAvg, data.average, 0.0001f)

        // Ringkasan hanya menghitung sesi di dalam jendela 7 hari.
        assertEquals(4, data.summary.sessionCount)
        assertEquals(17, data.summary.totalFish)
        assertEquals(17, data.summary.minigameWins)
        assertEquals(17, data.summary.minigameAttempts)
        assertEquals(1f, data.summary.minigameRate, 0.0001f)
        assertEquals(4 * 3600L, data.summary.durationSec)
        assertEquals(4, data.summary.fishPerHour)
    }

    @Test
    fun dayHasTwelveTwoHourBuckets() {
        // 2026-06-17 13:45 UTC -> bucket terakhir 12:00-14:00
        val now = time(2026, 6, 17, 13, 45)
        val records = listOf(
            record(time(2026, 6, 17, 12, 30), fish = 4),
            record(time(2026, 6, 17, 13, 5), fish = 1),
            record(time(2026, 6, 17, 10, 1), fish = 2), // bucket 10-12
            record(time(2026, 6, 16, 14, 0), fish = 3), // awal jendela 14:00 kemarin
            record(time(2026, 6, 16, 13, 59), fish = 50), // di luar jendela
        )
        val data = SessionStats.build(records, StatsRange.DAY, now, zone)

        assertEquals("Tangkapan per 2 jam", data.title)
        assertEquals(12, data.points.size)
        assertEquals(
            listOf("14", "16", "18", "20", "22", "00", "02", "04", "06", "08", "10", "12"),
            data.points.map { it.label },
        )
        assertEquals(listOf(3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 2, 5), data.points.map { it.value })
        assertEquals(10 / 12f, data.average, 0.0001f)
        assertEquals(4, data.summary.sessionCount)
        assertEquals(10, data.summary.totalFish)
    }

    @Test
    fun emptyRecordsProduceZeroedChart() {
        val now = time(2026, 6, 17, 12)
        val week = SessionStats.build(emptyList(), StatsRange.WEEK, now, zone)
        assertTrue(week.points.all { it.value == 0 })
        assertEquals(0f, week.average, 0.0001f)
        assertEquals(0, week.summary.totalFish)
        assertEquals(0, week.summary.sessionCount)
        assertEquals(0f, week.summary.minigameRate, 0.0001f)
        assertEquals(0, week.summary.fishPerHour)

        val day = SessionStats.build(emptyList(), StatsRange.DAY, now, zone)
        assertEquals(12, day.points.size)
        assertTrue(day.points.all { it.value == 0 })
    }

    @Test
    fun summaryComputesRatesAndRateIsZeroWithoutAttempts() {
        val now = time(2026, 6, 17, 12)
        val records = listOf(
            record(time(2026, 6, 17, 8), fish = 2, attempts = 4, wins = 3, big = 1, durationSec = 1800),
            record(time(2026, 6, 17, 9), fish = 0, attempts = 0, wins = 0, big = 2, durationSec = 1800),
        )
        val data = SessionStats.build(records, StatsRange.WEEK, now, zone)
        assertEquals(2, data.summary.totalFish)
        assertEquals(3, data.summary.minigameWins)
        assertEquals(4, data.summary.minigameAttempts)
        assertEquals(0.75f, data.summary.minigameRate, 0.0001f)
        assertEquals(3, data.summary.bigBite)
        assertEquals(3600L, data.summary.durationSec)
        assertEquals(2, data.summary.fishPerHour)

        val noAttempts = StatsSummary(0, 0, 0, 0, 0, 0)
        assertEquals(0f, noAttempts.minigameRate, 0.0001f)
        assertEquals(0, noAttempts.fishPerHour)
    }
}
