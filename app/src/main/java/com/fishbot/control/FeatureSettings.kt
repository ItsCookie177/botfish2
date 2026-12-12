package com.fishbot.control

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

/** Toggles the user can flip from the feature card; read every loop. */
data class AutoFeatures(
    val lempar: Boolean = true,
    val minigame: Boolean = true,
    val boss: Boolean = true,
    val tutup: Boolean = true,
    val antiStuck: Boolean = true,
    val bagPenuh: Boolean = true,
    val debug: Boolean = false,
    val garis: Boolean = false,
) {
    val activeCount: Int
        get() = listOf(
            lempar,
            minigame,
            boss && minigame,
            tutup,
            antiStuck,
            bagPenuh,
            debug,
            garis,
        ).count { it }
}

/** In-memory copy, updated instantly by the overlay, persisted by FeaturePrefs. */
object FeatureSettings {
    @Volatile var lempar = true
    @Volatile var minigame = true
    @Volatile var boss = true
    @Volatile var tutup = true
    @Volatile var antiStuck = true
    @Volatile var bagPenuh = true
    @Volatile var debug = false
    @Volatile var garis = false

    fun snapshot() = AutoFeatures(lempar, minigame, boss, tutup, antiStuck, bagPenuh, debug, garis)

    fun apply(f: AutoFeatures) {
        lempar = f.lempar
        minigame = f.minigame
        boss = f.boss
        tutup = f.tutup
        antiStuck = f.antiStuck
        bagPenuh = f.bagPenuh
        debug = f.debug
        garis = f.garis
    }
}

private val Context.featureStore by preferencesDataStore(name = "bot_features")

class FeaturePrefs(private val context: Context) {

    suspend fun load(): AutoFeatures {
        val p = context.featureStore.data.first()
        return AutoFeatures(
            lempar = p[LEMPAR] ?: true,
            minigame = p[MINIGAME] ?: true,
            boss = p[BOSS] ?: true,
            tutup = p[TUTUP] ?: true,
            antiStuck = p[ANTI_STUCK] ?: true,
            bagPenuh = p[BAG_FULL] ?: true,
            debug = p[DEBUG] ?: false,
            garis = p[GARIS] ?: false,
        )
    }

    suspend fun save(f: AutoFeatures) {
        context.featureStore.edit {
            it[LEMPAR] = f.lempar
            it[MINIGAME] = f.minigame
            it[BOSS] = f.boss
            it[TUTUP] = f.tutup
            it[ANTI_STUCK] = f.antiStuck
            it[BAG_FULL] = f.bagPenuh
            it[DEBUG] = f.debug
            it[GARIS] = f.garis
        }
    }

    private companion object {
        val LEMPAR = booleanPreferencesKey("lempar")
        val MINIGAME = booleanPreferencesKey("minigame")
        val BOSS = booleanPreferencesKey("boss")
        val TUTUP = booleanPreferencesKey("tutup")
        val ANTI_STUCK = booleanPreferencesKey("anti_stuck")
        val BAG_FULL = booleanPreferencesKey("bag_full")
        val DEBUG = booleanPreferencesKey("debug")
        val GARIS = booleanPreferencesKey("garis")
    }
}
