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
    }
}
