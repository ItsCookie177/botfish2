package com.fishbot.overlay

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fishbot.design.FishTokens
import com.fishbot.design.PanelColor
import kotlinx.coroutines.flow.first

private val Context.panelStore by preferencesDataStore(name = "overlay_panel")

/**
 * Posisi kartu/mini (dipakai layar uji) plus tampilan panel.
 * -1 pada posisi = pakai default.
 */
data class PanelState(
    val cardX: Int = -1,
    val cardY: Int = -1,
    val miniX: Int = -1,
    val miniY: Int = -1,
    val minimized: Boolean = false,
    val widthDp: Int = FishTokens.PANEL_WIDTH_DEFAULT,
    val heightDp: Int = FishTokens.PANEL_HEIGHT_DEFAULT,
    val transparency: Int = FishTokens.PANEL_TRANSPARENCY_DEFAULT,
    val radiusDp: Int = FishTokens.RADIUS_PANEL_DEFAULT,
    val uiScale: Int = OverlayTokens.UI_SCALE_DEFAULT,
    val color: PanelColor = PanelColor.HITAM,
    val locked: Boolean = false,
)

class PanelPrefs(private val context: Context) {

    suspend fun load(): PanelState {
        val p = context.panelStore.data.first()
        return PanelState(
            cardX = p[CARD_X] ?: -1,
            cardY = p[CARD_Y] ?: -1,
            miniX = p[MINI_X] ?: -1,
            miniY = p[MINI_Y] ?: -1,
            minimized = p[MINIMIZED] ?: false,
            widthDp = p[PANEL_WIDTH] ?: FishTokens.PANEL_WIDTH_DEFAULT,
            heightDp = p[PANEL_HEIGHT] ?: FishTokens.PANEL_HEIGHT_DEFAULT,
            transparency = p[PANEL_TRANSPARENCY] ?: FishTokens.PANEL_TRANSPARENCY_DEFAULT,
            radiusDp = p[PANEL_RADIUS] ?: FishTokens.RADIUS_PANEL_DEFAULT,
            uiScale = (p[PANEL_UI_SCALE] ?: OverlayTokens.UI_SCALE_DEFAULT)
                .coerceIn(OverlayTokens.UI_SCALE_MIN, OverlayTokens.UI_SCALE_MAX),
            color = PanelColor.entries.firstOrNull { it.name == p[PANEL_COLOR] }
                ?: PanelColor.HITAM,
            locked = p[PANEL_LOCKED] ?: false,
        )
    }

    suspend fun save(state: PanelState) {
        context.panelStore.edit {
            it[CARD_X] = state.cardX
            it[CARD_Y] = state.cardY
            it[MINI_X] = state.miniX
            it[MINI_Y] = state.miniY
            it[MINIMIZED] = state.minimized
            it[PANEL_WIDTH] = state.widthDp
            it[PANEL_HEIGHT] = state.heightDp
            it[PANEL_TRANSPARENCY] = state.transparency
            it[PANEL_RADIUS] = state.radiusDp
            it[PANEL_UI_SCALE] = state.uiScale
            it[PANEL_COLOR] = state.color.name
            it[PANEL_LOCKED] = state.locked
        }
    }

    suspend fun reset() {
        context.panelStore.edit { it.clear() }
    }

    private companion object {
        val CARD_X = intPreferencesKey("card_x")
        val CARD_Y = intPreferencesKey("card_y")
        val MINI_X = intPreferencesKey("mini_x")
        val MINI_Y = intPreferencesKey("mini_y")
        val MINIMIZED = booleanPreferencesKey("minimized")
        val PANEL_WIDTH = intPreferencesKey("panel_width")
        val PANEL_HEIGHT = intPreferencesKey("panel_height")
        val PANEL_TRANSPARENCY = intPreferencesKey("panel_transparency")
        val PANEL_RADIUS = intPreferencesKey("panel_radius")
        val PANEL_UI_SCALE = intPreferencesKey("panel_ui_scale")
        val PANEL_COLOR = stringPreferencesKey("panel_color")
        val PANEL_LOCKED = booleanPreferencesKey("panel_locked")
    }
}
