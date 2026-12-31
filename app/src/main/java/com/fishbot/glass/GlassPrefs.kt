package com.fishbot.glass

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.appearanceStore by preferencesDataStore(name = "appearance")

/** Preferensi tampilan bersama aplikasi dan overlay (tidak ikut reset overlay). */
class GlassPrefs(context: Context) {

    private val appContext = context.applicationContext

    val enabled: Flow<Boolean> =
        appContext.appearanceStore.data.map { it[LIQUID_GLASS] ?: true }

    suspend fun isEnabled(): Boolean = enabled.first()

    suspend fun setEnabled(enabled: Boolean) {
        appContext.appearanceStore.edit { it[LIQUID_GLASS] = enabled }
    }

    private companion object {
        val LIQUID_GLASS = booleanPreferencesKey("liquid_glass_enabled")
    }
}
