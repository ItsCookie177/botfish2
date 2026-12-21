package com.fishbot.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

enum class StatsRange(val label: String) {
    WEEK("7 hari"),
    DAY("24 jam"),
}

data class ChartPoint(val label: String, val value: Int)

data class StatsSummary(
    val totalFish: Int,
    val minigameWins: Int,
    val minigameAttempts: Int,
    val bigBite: Int,
    val durationSec: Long,
    val sessionCount: Int,
) {
    val minigameRate: Float
        get() = if (minigameAttempts <= 0) {
            0f
        } else {
            (minigameWins.toFloat() / minigameAttempts).coerceIn(0f, 1f)
        }

    val fishPerHour: Int
        get() = if (durationSec <= 0) 0 else (totalFish * 3600f / durationSec).roundToInt()
}

data class StatsData(
    val title: String,
    val points: List<ChartPoint>,
    val summary: StatsSummary,
    val average: Float,
)

/**
 * Agregasi statistik dari tabel sesi nyata. Fungsi murni supaya bisa diuji
 * tanpa Android; `now` dan `zone` disuntik dari pemanggil.
 */
object SessionStats {

    private val dayFormat = SimpleDateFormat("EEE", Locale.forLanguageTag("id-ID"))

    fun build(
        records: List<SessionRecord>,
        range: StatsRange,
        now: Long,
        zone: TimeZone = TimeZone.getDefault(),
    ): StatsData = when (range) {
        StatsRange.WEEK -> buildWeek(records, now, zone)
        StatsRange.DAY -> buildDay(records, now, zone)
    }

    private fun buildWeek(records: List<SessionRecord>, now: Long, zone: TimeZone): StatsData {
        val cal = Calendar.getInstance(zone).apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStart = cal.timeInMillis
        val buckets = ArrayList<Long>(7)
        cal.timeInMillis = todayStart
        cal.add(Calendar.DATE, -6)
        repeat(7) {
            buckets += cal.timeInMillis
            cal.add(Calendar.DATE, 1)
        }
        val labels = buckets.map { start ->
            dayFormat.format(java.util.Date(start))
        }
        val dayMs = 24 * 60 * 60 * 1000L
        val values = IntArray(7)
        val inWindow = records.filter { it.startedAt >= buckets.first() && it.startedAt < todayStart + dayMs }
        for (record in inWindow) {
            val index = buckets.indexOfLast { record.startedAt >= it }.coerceIn(0, 6)
            values[index] += record.fish
        }
        val points = labels.mapIndexed { i, label -> ChartPoint(label, values[i]) }
        return StatsData(
            title = "Tangkapan per hari",
            points = points,
            summary = summarize(inWindow),
            average = values.average().toFloat(),
        )
    }

    private fun buildDay(records: List<SessionRecord>, now: Long, zone: TimeZone): StatsData {
        val twoHours = 2 * 60 * 60 * 1000L
        val cal = Calendar.getInstance(zone).apply {
            timeInMillis = now
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            set(Calendar.HOUR_OF_DAY, (get(Calendar.HOUR_OF_DAY) / 2) * 2)
        }
        val end = cal.timeInMillis + twoHours
        val start = end - 12 * twoHours
        val values = IntArray(12)
        val labels = ArrayList<String>(12)
        for (i in 0 until 12) {
            val bucketStart = start + i * twoHours
            val hour = Calendar.getInstance(zone).apply { timeInMillis = bucketStart }
                .get(Calendar.HOUR_OF_DAY)
            labels += "%02d".format(hour)
        }
        val inWindow = records.filter { it.startedAt >= start && it.startedAt < end }
        for (record in inWindow) {
            val index = ((record.startedAt - start) / twoHours).toInt().coerceIn(0, 11)
            values[index] += record.fish
        }
        val points = labels.mapIndexed { i, label -> ChartPoint(label, values[i]) }
        return StatsData(
            title = "Tangkapan per 2 jam",
            points = points,
            summary = summarize(inWindow),
            average = values.average().toFloat(),
        )
    }

    private fun summarize(records: List<SessionRecord>): StatsSummary = StatsSummary(
        totalFish = records.sumOf { it.fish },
        minigameWins = records.sumOf { it.minigameWins },
        minigameAttempts = records.sumOf { it.minigameAttempts },
        bigBite = records.sumOf { it.bigBite },
        durationSec = records.sumOf { it.durationSec },
        sessionCount = records.size,
    )
}
