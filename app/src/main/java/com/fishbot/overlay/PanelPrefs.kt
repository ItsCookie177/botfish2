package com.fishbot.overlay

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.panelStore by preferencesDataStore(name = "overlay_panel")

/** Last card/mini position and minimized state; -1 = use the default. */
data class PanelState(
    val cardX: Int = -1,
    val cardY: Int = -1,
    val miniX: Int = -1,
    val miniY: Int = -1,
    val minimized: Boolean = false,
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
        )
    }

    suspend fun save(state: PanelState) {
        context.panelStore.edit {
            it[CARD_X] = state.cardX
            it[CARD_Y] = state.cardY
            it[MINI_X] = state.miniX
            it[MINI_Y] = state.miniY
            it[MINIMIZED] = state.minimized
        }
    }

    private companion object {
        val CARD_X = intPreferencesKey("card_x")
        val CARD_Y = intPreferencesKey("card_y")
        val MINI_X = intPreferencesKey("mini_x")
        val MINI_Y = intPreferencesKey("mini_y")
        val MINIMIZED = booleanPreferencesKey("minimized")
    }
}
