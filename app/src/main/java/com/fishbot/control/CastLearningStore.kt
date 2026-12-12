package com.fishbot.control

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.castStore by preferencesDataStore(name = "cast_learning")

class CastLearningStore(private val context: Context) {

    suspend fun load(): CastLearning {
        val p = context.castStore.data.first()
        val peaks = p[PEAKS]
            ?.split(",")
            ?.mapNotNull { it.toFloatOrNull() }
            ?.takeLast(CastTuning.PEAK_HISTORY)
            .orEmpty()
        return CastLearning(
            durationMs = p[DURATION] ?: CastTuning.INITIAL_D_MS,
            latencyMs = p[LATENCY] ?: CastTuning.INITIAL_L_MS,
            fullRows = p[FULL_ROWS] ?: 0f,
            peaks = peaks,
        )
    }

    suspend fun save(value: CastLearning) {
        context.castStore.edit {
            it[DURATION] = value.durationMs
            it[LATENCY] = value.latencyMs
            it[FULL_ROWS] = value.trackRows
            it[PEAKS] = value.peaks.joinToString(",") { row -> "%.2f".format(row) }
        }
    }

    private companion object {
        val DURATION = longPreferencesKey("duration_ms")
        val LATENCY = longPreferencesKey("latency_ms")
        val FULL_ROWS = floatPreferencesKey("full_rows")
        val PEAKS = stringPreferencesKey("peak_rows")
    }
}
