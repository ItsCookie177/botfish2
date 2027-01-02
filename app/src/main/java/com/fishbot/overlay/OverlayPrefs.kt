package com.fishbot.overlay

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

enum class PillSize(
    val heightDp: Int,
    val buttonDp: Int,
    val timerSp: Float,
    val stageSp: Float,
    val chipDp: Int,
) {
    KECIL(
        OverlayTokens.PILL_SMALL_HEIGHT_DP,
        OverlayTokens.PILL_SMALL_BUTTON_DP,
        OverlayTokens.PILL_SMALL_TIMER_SP,
        OverlayTokens.PILL_SMALL_STAGE_SP,
        OverlayTokens.PILL_SMALL_CHIP_DP,
    ),
    SEDANG(
        OverlayTokens.PILL_MEDIUM_HEIGHT_DP,
        OverlayTokens.PILL_MEDIUM_BUTTON_DP,
        OverlayTokens.PILL_MEDIUM_TIMER_SP,
        OverlayTokens.PILL_MEDIUM_STAGE_SP,
        OverlayTokens.PILL_MEDIUM_CHIP_DP,
    ),
    BESAR(
        OverlayTokens.PILL_LARGE_HEIGHT_DP,
        OverlayTokens.PILL_LARGE_BUTTON_DP,
        OverlayTokens.PILL_LARGE_TIMER_SP,
        OverlayTokens.PILL_LARGE_STAGE_SP,
        OverlayTokens.PILL_LARGE_CHIP_DP,
    ),
}

enum class PillSnap { LEFT, RIGHT }

data class PillPlacement(
    val x: Int = -1,
    val y: Int = -1,
    val snap: PillSnap? = PillSnap.RIGHT,
)

data class OverlaySettings(
    val theme: OverlayThemeName = OverlayThemeName.LAUNCHER,
    val animations: Boolean = true,
    val vibration: Boolean = true,
    val blurDp: Int = OverlayTokens.BLUR_DEFAULT_DP,
    val pillSize: PillSize = PillSize.SEDANG,
    val showTimer: Boolean = true,
    val showStats: Boolean = true,
    val showBotButton: Boolean = true,
    val fadeIdle: Boolean = false,
)

private val Context.overlayStore by preferencesDataStore(name = "overlay_prefs")

class OverlayPrefs(private val context: Context) {

    suspend fun loadSettings(defaultBlurDp: Int): OverlaySettings {
        val p = context.overlayStore.data.first()
        return OverlaySettings(
            theme = OverlayThemeName.entries
                .firstOrNull { it.name == p[THEME] } ?: OverlayThemeName.LAUNCHER,
            animations = p[ANIMATIONS] ?: true,
            vibration = p[VIBRATION] ?: true,
            blurDp = (p[BLUR] ?: defaultBlurDp)
                .coerceIn(OverlayTokens.BLUR_MIN_DP, OverlayTokens.BLUR_MAX_DP),
            pillSize = PillSize.entries
                .firstOrNull { it.name == p[PILL_SIZE] } ?: PillSize.SEDANG,
            showTimer = p[SHOW_TIMER] ?: true,
            showStats = p[SHOW_STATS] ?: true,
            showBotButton = p[SHOW_BOT] ?: true,
            fadeIdle = p[FADE_IDLE] ?: false,
        )
    }

    suspend fun saveSettings(settings: OverlaySettings) {
        context.overlayStore.edit {
            it[THEME] = settings.theme.name
            it[ANIMATIONS] = settings.animations
            it[VIBRATION] = settings.vibration
            it[BLUR] = settings.blurDp
            it[PILL_SIZE] = settings.pillSize.name
            it[SHOW_TIMER] = settings.showTimer
            it[SHOW_STATS] = settings.showStats
            it[SHOW_BOT] = settings.showBotButton
            it[FADE_IDLE] = settings.fadeIdle
        }
    }

    suspend fun loadPillConfig(legacy: OverlaySettings): PillConfig {
        val p = context.overlayStore.data.first()
        if ((p[PILL_CONFIG_VERSION] ?: 0) < 1) {
            return PillConfig(
                showBot = legacy.showBotButton,
                showTimer = legacy.showTimer,
                showStats = legacy.showStats,
            ).normalized()
        }
        val order = p[PILL_ORDER]?.split(',')?.mapNotNull { key ->
            PillSlot.entries.firstOrNull { it.name == key }
        } ?: PillConfig().order
        val config = PillConfig(
            order = order,
            showBot = p[PILL_SHOW_BOT] ?: true,
            showTimer = p[PILL_SHOW_TIMER] ?: true,
            showStage = p[PILL_SHOW_STAGE] ?: true,
            showStats = p[PILL_SHOW_STATS] ?: true,
            statFish = p[PILL_STAT_FISH] ?: true,
            statCast = p[PILL_STAT_CAST] ?: false,
            statBigBite = p[PILL_STAT_BB] ?: false,
            statRate = p[PILL_STAT_RATE] ?: false,
            timerMode = enumOrDefault(p[PILL_TIMER_MODE], PillTimerMode.PER_ON_OFF),
            timerFormat = enumOrDefault(p[PILL_TIMER_FORMAT], PillTimerFormat.HOUR_MIN_SEC),
            pillRadius = p[PILL_RADIUS] ?: 100,
            buttonRadius = p[PILL_BUTTON_RADIUS] ?: 100,
            countdownEnabled = p[PILL_COUNTDOWN] ?: false,
            countdownMinutes = p[PILL_COUNTDOWN_MINUTES] ?: 60,
            targetEnabled = p[PILL_TARGET] ?: false,
            targetFish = p[PILL_TARGET_FISH] ?: 100,
            opacity = p[PILL_OPACITY] ?: 100,
            fontScale = p[PILL_FONT_SCALE] ?: 100,
            shadow = p[PILL_SHADOW],
            borderDp = p[PILL_BORDER],
            blurDp = p[PILL_BLUR] ?: 0,
            vertical = p[PILL_VERTICAL] ?: false,
            events = PillEvent.entries.associateWith { event ->
                PillEventAlert(
                    vibrate = p[eventKey(event, "v")] ?: true,
                    sound = p[eventKey(event, "s")] ?: false,
                )
            },
        )
        return config.normalized()
    }

    suspend fun savePillConfig(config: PillConfig) {
        val c = config.normalized()
        context.overlayStore.edit {
            it[PILL_CONFIG_VERSION] = 1
            it[PILL_ORDER] = c.order.joinToString(",") { slot -> slot.name }
            it[PILL_SHOW_BOT] = c.showBot
            it[PILL_SHOW_TIMER] = c.showTimer
            it[PILL_SHOW_STAGE] = c.showStage
            it[PILL_SHOW_STATS] = c.showStats
            it[PILL_STAT_FISH] = c.statFish
            it[PILL_STAT_CAST] = c.statCast
            it[PILL_STAT_BB] = c.statBigBite
            it[PILL_STAT_RATE] = c.statRate
            it[PILL_TIMER_MODE] = c.timerMode.name
            it[PILL_TIMER_FORMAT] = c.timerFormat.name
            it[PILL_RADIUS] = c.pillRadius
            it[PILL_BUTTON_RADIUS] = c.buttonRadius
            it[PILL_COUNTDOWN] = c.countdownEnabled
            it[PILL_COUNTDOWN_MINUTES] = c.countdownMinutes
            it[PILL_TARGET] = c.targetEnabled
            it[PILL_TARGET_FISH] = c.targetFish
            it[PILL_OPACITY] = c.opacity
            it[PILL_FONT_SCALE] = c.fontScale
            if (c.shadow == null) it.remove(PILL_SHADOW) else it[PILL_SHADOW] = c.shadow
            if (c.borderDp == null) it.remove(PILL_BORDER) else it[PILL_BORDER] = c.borderDp
            it[PILL_BLUR] = c.blurDp
            it[PILL_VERTICAL] = c.vertical
            PillEvent.entries.forEach { event ->
                val alert = c.event(event)
                it[eventKey(event, "v")] = alert.vibrate
                it[eventKey(event, "s")] = alert.sound
            }
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default

    private fun eventKey(event: PillEvent, kind: String) =
        booleanPreferencesKey("pill_event_${event.name.lowercase()}_$kind")

    suspend fun loadCaptureHistory(): List<CaptureHistoryEntry> {
        val raw = context.overlayStore.data.first()[CAPTURE_HISTORY]
        return CaptureHistoryCodec.decode(raw)
    }

    suspend fun saveCaptureHistory(entries: List<CaptureHistoryEntry>) {
        context.overlayStore.edit {
            it[CAPTURE_HISTORY] = CaptureHistoryCodec.encode(entries)
        }
    }

    /** Tambah satu sesi capture di depan, potong ke [CAPTURE_HISTORY_MAX]. */
    suspend fun appendCaptureHistory(entry: CaptureHistoryEntry): List<CaptureHistoryEntry> {
        var updated = emptyList<CaptureHistoryEntry>()
        context.overlayStore.edit { p ->
            val current = CaptureHistoryCodec.decode(p[CAPTURE_HISTORY])
            updated = (listOf(entry) + current).take(CAPTURE_HISTORY_MAX)
            p[CAPTURE_HISTORY] = CaptureHistoryCodec.encode(updated)
        }
        return updated
    }

    suspend fun clearCaptureHistory() {
        context.overlayStore.edit { it.remove(CAPTURE_HISTORY) }
    }

    suspend fun loadPlacement(portrait: Boolean): PillPlacement {
        val p = context.overlayStore.data.first()
        val suffix = if (portrait) "p" else "l"
        val snap = p[stringPreferencesKey("snap_$suffix")]
        return PillPlacement(
            x = p[intPreferencesKey("x_$suffix")] ?: -1,
            y = p[intPreferencesKey("y_$suffix")] ?: -1,
            snap = when (snap) {
                PillSnap.LEFT.name -> PillSnap.LEFT
                PillSnap.RIGHT.name -> PillSnap.RIGHT
                null -> PillSnap.RIGHT
                else -> null
            },
        )
    }

    suspend fun savePlacement(portrait: Boolean, placement: PillPlacement) {
        val suffix = if (portrait) "p" else "l"
        context.overlayStore.edit {
            it[intPreferencesKey("x_$suffix")] = placement.x
            it[intPreferencesKey("y_$suffix")] = placement.y
            it[stringPreferencesKey("snap_$suffix")] = placement.snap?.name ?: ""
        }
    }

    /** Kembalikan semua preferensi overlay (lengkap) ke default. */
    suspend fun reset() {
        context.overlayStore.edit { it.clear() }
    }

    private companion object {
        val THEME = stringPreferencesKey("theme")
        val ANIMATIONS = booleanPreferencesKey("animations")
        val VIBRATION = booleanPreferencesKey("vibration")
        val BLUR = intPreferencesKey("blur_dp")
        val PILL_SIZE = stringPreferencesKey("pill_size")
        val SHOW_TIMER = booleanPreferencesKey("show_timer")
        val SHOW_STATS = booleanPreferencesKey("show_stats")
        val SHOW_BOT = booleanPreferencesKey("show_bot")
        val FADE_IDLE = booleanPreferencesKey("fade_idle")
        val PILL_CONFIG_VERSION = intPreferencesKey("pill_config_version")
        val PILL_ORDER = stringPreferencesKey("pill_order")
        val PILL_SHOW_BOT = booleanPreferencesKey("pill_show_bot")
        val PILL_SHOW_TIMER = booleanPreferencesKey("pill_show_timer")
        val PILL_SHOW_STAGE = booleanPreferencesKey("pill_show_stage")
        val PILL_SHOW_STATS = booleanPreferencesKey("pill_show_stats")
        val PILL_STAT_FISH = booleanPreferencesKey("pill_stat_fish")
        val PILL_STAT_CAST = booleanPreferencesKey("pill_stat_cast")
        val PILL_STAT_BB = booleanPreferencesKey("pill_stat_bb")
        val PILL_STAT_RATE = booleanPreferencesKey("pill_stat_rate")
        val PILL_TIMER_MODE = stringPreferencesKey("pill_timer_mode")
        val PILL_TIMER_FORMAT = stringPreferencesKey("pill_timer_format")
        val PILL_RADIUS = intPreferencesKey("pill_radius")
        val PILL_BUTTON_RADIUS = intPreferencesKey("pill_button_radius")
        val PILL_COUNTDOWN = booleanPreferencesKey("pill_countdown")
        val PILL_COUNTDOWN_MINUTES = intPreferencesKey("pill_countdown_minutes")
        val PILL_TARGET = booleanPreferencesKey("pill_target")
        val PILL_TARGET_FISH = intPreferencesKey("pill_target_fish")
        val PILL_OPACITY = intPreferencesKey("pill_opacity")
        val PILL_FONT_SCALE = intPreferencesKey("pill_font_scale")
        val PILL_SHADOW = intPreferencesKey("pill_shadow")
        val PILL_BORDER = intPreferencesKey("pill_border")
        val PILL_BLUR = intPreferencesKey("pill_blur")
        val PILL_VERTICAL = booleanPreferencesKey("pill_vertical")
        val CAPTURE_HISTORY = stringPreferencesKey("capture_history")
    }
}
