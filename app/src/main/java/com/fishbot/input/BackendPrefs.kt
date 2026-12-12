package com.fishbot.input

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.backendStore by preferencesDataStore(name = "backend")

/** Remembers the last backend choice so reopening the app can reconnect. */
class BackendPrefs(private val context: Context) {

    suspend fun load(): BackendPreference {
        val name = context.backendStore.data.first()[KEY]
        return BackendPreference.entries.firstOrNull { it.name == name }
            ?: BackendPreference.AUTO
    }

    suspend fun save(preference: BackendPreference) {
        context.backendStore.edit { it[KEY] = preference.name }
    }

    private companion object {
        val KEY = stringPreferencesKey("preference")
    }
}
