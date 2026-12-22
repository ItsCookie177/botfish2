package com.fishbot.overlay

import com.fishbot.R

/** Satu tombol preset: mengubah isi & tampilan dari kondisi dasar. */
data class PillPreset(
    val name: String,
    val icon: Int,
    val modify: (PillConfig) -> PillConfig,
) {
    /**
     * Preset selalu mulai dari kondisi dasar (ED0), tetapi getar/bunyi,
     * durasi hitung mundur, dan jumlah target yang sedang dipilih ikut dijaga
     * seperti prototipe (PB tidak memuat field tersebut).
     */
    fun applyTo(current: PillConfig): PillConfig {
        val base = PillConfig(
            events = current.events,
            countdownMinutes = current.countdownMinutes,
            targetFish = current.targetFish,
        )
        return modify(base).normalized()
    }
}

object PillPresets {
    private fun PillConfig.allChips(): PillConfig =
        copy(statFish = true, statCast = true, statBigBite = true, statRate = true)

    val all: List<PillPreset> = listOf(
        PillPreset("Minimal", R.drawable.ic_play) { config ->
            config.copy(showStats = false, showStage = false)
        },
        PillPreset("Lengkap", R.drawable.ic_grid4) { config ->
            config.allChips()
        },
        PillPreset("Fokus timer", R.drawable.ic_timer) { config ->
            config.copy(
                showBot = false,
                showStats = false,
                showStage = false,
                timerFormat = PillTimerFormat.MIN_SEC,
            )
        },
        PillPreset("Vertikal", R.drawable.ic_pill_vertical) { config ->
            config.copy(vertical = true)
        },
        PillPreset("Vertikal mini", R.drawable.ic_pill_vertical) { config ->
            config.copy(
                vertical = true,
                showStats = false,
                showStage = false,
                fontScale = 90,
            )
        },
        PillPreset("Statistik", R.drawable.ic_fish) { config ->
            config.copy(showTimer = false, showStage = false).allChips()
        },
        PillPreset("Ikan per jam", R.drawable.ic_rate) { config ->
            config.copy(
                showStage = false,
                timerMode = PillTimerMode.PER_SESSION,
                statFish = true,
                statCast = false,
                statBigBite = false,
                statRate = true,
            )
        },
        PillPreset("Timer sesi", R.drawable.ic_hist) { config ->
            config.copy(
                showStats = false,
                showStage = false,
                timerMode = PillTimerMode.PER_SESSION,
                timerFormat = PillTimerFormat.WORDS,
            )
        },
        PillPreset("Target ikan", R.drawable.ic_target) { config ->
            config.copy(targetEnabled = true, targetFish = 100)
        },
        PillPreset("Sprint 30 menit", R.drawable.ic_rate) { config ->
            config.copy(
                countdownEnabled = true,
                countdownMinutes = 30,
                timerFormat = PillTimerFormat.MIN_SEC,
                showStats = false,
            )
        },
        PillPreset("Big bite", R.drawable.ic_boss) { config ->
            config.copy(
                showTimer = false,
                statFish = true,
                statCast = false,
                statBigBite = true,
                statRate = false,
            )
        },
        PillPreset("Kaca", R.drawable.ic_sparkle) { config ->
            config.copy(blurDp = 12, opacity = 85, borderDp = 1, shadow = 0)
        },
        PillPreset("Samar", R.drawable.ic_drop) { config ->
            config.copy(opacity = 55, shadow = 0, borderDp = 0)
        },
        PillPreset("Kotak", R.drawable.ic_square) { config ->
            config.copy(pillRadius = 15, buttonRadius = 25)
        },
        PillPreset("Font besar", R.drawable.ic_font_a) { config ->
            config.copy(fontScale = 130, showStats = false)
        },
    )
}
