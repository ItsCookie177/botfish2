package com.fishbot.overlay

import kotlin.math.roundToInt

/** Urutan bagian pil. Bagian menu selalu ada dan tidak bisa disembunyikan. */
enum class PillSlot(val label: String) {
    BOT("Tombol bot"),
    INFO("Timer dan tahap"),
    STAT("Statistik"),
    MENU("Tombol menu"),
}

enum class PillTimerMode { PER_ON_OFF, PER_SESSION }

enum class PillTimerFormat { HOUR_MIN_SEC, MIN_SEC, WORDS }

enum class PillEvent(val label: String) {
    BIG_BITE("Big bite muncul"),
    BAG_FULL("Tas penuh"),
    CAPTURE_ERROR("Error capture"),
    FINISHED("Target atau waktu tercapai"),
}

data class PillEventAlert(
    val vibrate: Boolean = true,
    val sound: Boolean = false,
)

fun defaultPillEvents(): Map<PillEvent, PillEventAlert> =
    PillEvent.entries.associateWith { PillEventAlert() }

/**
 * Satu model konfigurasi pil yang disimpan utuh di DataStore.
 * Preset hanya mengubah isi dan tampilan; tema, ukuran pil, getar/bunyi,
 * serta otomatis (kecuali preset yang memang mengaturnya) tidak disentuh.
 */
data class PillConfig(
    val order: List<PillSlot> = listOf(PillSlot.BOT, PillSlot.INFO, PillSlot.STAT, PillSlot.MENU),
    val showBot: Boolean = true,
    val showTimer: Boolean = true,
    val showStage: Boolean = true,
    val showStats: Boolean = true,
    val statFish: Boolean = true,
    val statCast: Boolean = false,
    val statBigBite: Boolean = false,
    val statRate: Boolean = false,
    val timerMode: PillTimerMode = PillTimerMode.PER_ON_OFF,
    val timerFormat: PillTimerFormat = PillTimerFormat.HOUR_MIN_SEC,
    val pillRadius: Int = 100,
    val buttonRadius: Int = 100,
    val countdownEnabled: Boolean = false,
    val countdownMinutes: Int = 60,
    val targetEnabled: Boolean = false,
    val targetFish: Int = 100,
    val opacity: Int = 100,
    val fontScale: Int = 100,
    val shadow: Int? = null,
    val borderDp: Int? = null,
    val blurDp: Int = 0,
    val vertical: Boolean = false,
    val events: Map<PillEvent, PillEventAlert> = defaultPillEvents(),
) {
    /** Urutan aman: semua slot muncul tepat sekali, menu selalu tampil. */
    fun normalized(): PillConfig {
        return copy(
            order = order.normalizedOrder(),
            pillRadius = pillRadius.coerceIn(0, 100),
            buttonRadius = buttonRadius.coerceIn(0, 100),
            countdownMinutes = countdownMinutes.coerceIn(5, 240),
            targetFish = targetFish.coerceIn(10, 500),
            opacity = opacity.coerceIn(30, 100),
            fontScale = fontScale.coerceIn(70, 140),
            shadow = shadow?.coerceIn(0, 100),
            borderDp = borderDp?.coerceIn(0, 6),
            blurDp = blurDp.coerceIn(0, 24),
            events = PillEvent.entries.associateWith { event ->
                events[event] ?: PillEventAlert()
            },
        )
    }

    fun event(event: PillEvent): PillEventAlert = events[event] ?: PillEventAlert()

    fun withEvent(event: PillEvent, alert: PillEventAlert): PillConfig =
        copy(events = events + (event to alert))

    /** Geser satu slot pada urutan sebanyak [direction] langkah (-1 naik, +1 turun). */
    fun movedSlot(index: Int, direction: Int): PillConfig {
        val list = order.normalizedOrder().toMutableList()
        val from = index.coerceIn(0, list.lastIndex)
        val to = (from + direction).coerceIn(0, list.lastIndex)
        if (from == to) return this
        val item = list[from]
        list[from] = list[to]
        list[to] = item
        return copy(order = list)
    }

    private fun List<PillSlot>.normalizedOrder(): List<PillSlot> {
        val seen = LinkedHashSet<PillSlot>()
        forEach { if (it in PillSlot.entries) seen += it }
        PillSlot.entries.forEach { seen += it }
        return seen.toList()
    }
}

object PillFormatting {
    private fun pad2(value: Long): String = value.toString().padStart(2, '0')

    fun formatTime(totalSeconds: Long, format: PillTimerFormat): String {
        val seconds = totalSeconds.coerceAtLeast(0L)
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return when (format) {
            PillTimerFormat.HOUR_MIN_SEC -> "${h}:${pad2(m)}:${pad2(s)}"
            PillTimerFormat.MIN_SEC -> "${pad2(seconds / 60)}:${pad2(s)}"
            PillTimerFormat.WORDS -> {
                val prefix = when {
                    h > 0 -> "${h}j ${pad2(m)}m "
                    m > 0 -> "${m}m "
                    else -> ""
                }
                "${prefix}${pad2(s)}d"
            }
        }
    }

    fun activeSeconds(elapsedMs: Long): Long = (elapsedMs / 1000L).coerceAtLeast(0L)

    /** Teks tahap pil saat bot jalan; label kosong jatuh ke "Menunggu". */
    fun stageText(running: Boolean, stageLabel: String): String = when {
        !running -> "Idle"
        stageLabel.isNotBlank() -> stageLabel
        else -> "Menunggu"
    }

    /** Detik yang ditampilkan: sisa hitung mundur bila aktif, selain itu waktu jalan. */
    fun displaySeconds(activeSeconds: Long, config: PillConfig): Long =
        if (config.countdownEnabled) {
            val total = config.countdownMinutes.coerceIn(5, 240) * 60L
            (total - activeSeconds.coerceAtLeast(0L)).coerceAtLeast(0L)
        } else {
            activeSeconds.coerceAtLeast(0L)
        }

    fun displaySeconds(activeSeconds: Long, config: PillConfig, remainingMs: Long?): Long =
        if (config.countdownEnabled && remainingMs != null) {
            (remainingMs / 1000L).coerceAtLeast(0L)
        } else {
            displaySeconds(activeSeconds, config)
        }

    fun timerText(activeMs: Long, config: PillConfig, remainingMs: Long? = null): String =
        formatTime(
            displaySeconds(activeSeconds(activeMs), config, remainingMs),
            config.timerFormat,
        )

    fun fishChipText(fish: Int, config: PillConfig): String =
        if (config.targetEnabled) {
            "$fish/${config.targetFish.coerceIn(10, 500)}"
        } else {
            fish.toString()
        }

    /** Peringatan saat target <= jumlah ikan sekarang; tidak menghentikan bot. */
    fun targetWarning(fish: Int, config: PillConfig): String? =
        if (config.targetEnabled && config.targetFish.coerceIn(10, 500) <= fish) {
            "Sekarang $fish ikan, target harus lebih besar."
        } else {
            null
        }

    /** Opacity latar kaca pil: 85% saat blur 0 turun linear ke 55% saat blur 24. */
    fun glassSurfaceAlpha(blurDp: Int): Float {
        val blur = blurDp.coerceIn(0, 24) / 24f
        return (OverlayTokens.GLASS_SURFACE_ALPHA_MAX -
            (OverlayTokens.GLASS_SURFACE_ALPHA_MAX -
                OverlayTokens.GLASS_SURFACE_ALPHA_MIN) * blur)
            .coerceIn(
                OverlayTokens.GLASS_SURFACE_ALPHA_MIN,
                OverlayTokens.GLASS_SURFACE_ALPHA_MAX,
            )
    }

    fun ratePerHour(fish: Int, activeSeconds: Long): Int =
        if (activeSeconds >= 60L) {
            (fish * 3600f / activeSeconds.toFloat()).roundToInt()
        } else {
            0
        }

    fun chipValue(chip: PillStatChip, fish: Int, casts: Int, bigBite: Int, activeSeconds: Long, config: PillConfig): String =
        when (chip) {
            PillStatChip.FISH -> fishChipText(fish, config)
            PillStatChip.CAST -> casts.toString()
            PillStatChip.BIG_BITE -> bigBite.toString()
            PillStatChip.RATE -> "${ratePerHour(fish, activeSeconds)}/j"
        }
}

enum class PillStatChip(val label: String, val icon: Int) {
    FISH("Ikan", com.fishbot.R.drawable.ic_fish),
    CAST("Lemparan", com.fishbot.R.drawable.ic_lempar),
    BIG_BITE("Big bite", com.fishbot.R.drawable.ic_boss),
    RATE("Ikan/jam", com.fishbot.R.drawable.ic_rate),
}

fun PillConfig.selectedChips(): List<PillStatChip> = buildList {
    if (statFish) add(PillStatChip.FISH)
    if (statCast) add(PillStatChip.CAST)
    if (statBigBite) add(PillStatChip.BIG_BITE)
    if (statRate) add(PillStatChip.RATE)
}

/** Riwayat sesi capture, dicatat saat capture dihentikan. */
data class CaptureHistoryEntry(
    val endedAt: Long,
    val durationSec: Long,
    val fish: Int,
    val casts: Int,
    val bigBite: Int,
)

const val CAPTURE_HISTORY_MAX = 30

/** Bus riwayat capture agar CaptureService dan panel overlay langsung sinkron. */
object CaptureHistoryBus {
    val entries = kotlinx.coroutines.flow.MutableStateFlow<List<CaptureHistoryEntry>>(emptyList())
}

object CaptureHistoryCodec {
    fun encode(entries: List<CaptureHistoryEntry>): String =
        entries.take(CAPTURE_HISTORY_MAX).joinToString("\n") { entry ->
            listOf(
                entry.endedAt,
                entry.durationSec,
                entry.fish,
                entry.casts,
                entry.bigBite,
            ).joinToString("|")
        }

    fun decode(raw: String?): List<CaptureHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split('|')
            if (parts.size != 5) return@mapNotNull null
            val endedAt = parts[0].toLongOrNull() ?: return@mapNotNull null
            val duration = parts[1].toLongOrNull() ?: return@mapNotNull null
            val fish = parts[2].toIntOrNull() ?: return@mapNotNull null
            val casts = parts[3].toIntOrNull() ?: return@mapNotNull null
            val bigBite = parts[4].toIntOrNull() ?: return@mapNotNull null
            CaptureHistoryEntry(endedAt, duration, fish, casts, bigBite)
        }.take(CAPTURE_HISTORY_MAX).toList()
    }
}
