package com.fishbot.control

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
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
    val mode: FishingMode = FishingMode.FULL,
    val bigBiteAutoTap: Boolean = true,
    val bigBiteVibrate: Boolean = true,
    val bigBiteVibrateMs: Int = BigBiteTuning.VIBRATE_DEFAULT_MS,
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
    /** True setelah nilai dari disk atau UI pernah diterapkan ke proses ini. */
    @Volatile private var hydrated = false

    @Volatile var lempar = true
    @Volatile var minigame = true
    @Volatile var boss = true
    @Volatile var tutup = true
    @Volatile var antiStuck = true
    @Volatile var bagPenuh = true
    @Volatile var debug = false
    @Volatile var garis = false
    @Volatile var mode = FishingMode.FULL
    @Volatile var bigBiteAutoTap = true
    @Volatile var bigBiteVibrate = true
    @Volatile var bigBiteVibrateMs = BigBiteTuning.VIBRATE_DEFAULT_MS

    fun snapshot() = AutoFeatures(
        lempar = lempar,
        minigame = minigame,
        boss = boss,
        tutup = tutup,
        antiStuck = antiStuck,
        bagPenuh = bagPenuh,
        debug = debug,
        garis = garis,
        mode = mode,
        bigBiteAutoTap = bigBiteAutoTap,
        bigBiteVibrate = bigBiteVibrate,
        bigBiteVibrateMs = bigBiteVibrateMs,
    )

    /** Terapkan nilai disk hanya bila belum ada sumber lain yang mengisi. */
    fun hydrate(f: AutoFeatures) {
        if (hydrated) return
        apply(f)
    }

    fun apply(f: AutoFeatures) {
        hydrated = true
        lempar = f.lempar
        minigame = f.minigame
        // Tas penuh dan deteksi Big bite selalu aktif; auto tap/getar punya
        // saklar sendiri. Nilai tersimpan lama diabaikan.
        boss = true
        tutup = f.tutup
        antiStuck = f.antiStuck
        bagPenuh = true
        debug = f.debug
        garis = f.garis
        mode = f.mode
        bigBiteAutoTap = f.bigBiteAutoTap
        bigBiteVibrate = f.bigBiteVibrate
        bigBiteVibrateMs = BigBiteTuning.snapVibrateMs(f.bigBiteVibrateMs)
    }
}

private val Context.featureStore by preferencesDataStore(name = "bot_features")

class FeaturePrefs(private val context: Context) {

    suspend fun load(): AutoFeatures {
        val p = context.featureStore.data.first()
        return AutoFeatures(
            lempar = p[LEMPAR] ?: true,
            minigame = p[MINIGAME] ?: true,
            // Fitur terkunci: selalu aktif, abaikan nilai tersimpan lama.
            boss = true,
            tutup = p[TUTUP] ?: true,
            antiStuck = p[ANTI_STUCK] ?: true,
            bagPenuh = true,
            debug = p[DEBUG] ?: false,
            garis = p[GARIS] ?: false,
            mode = FishingMode.fromKey(p[MODE]),
            bigBiteAutoTap = p[BIG_BITE_AUTO_TAP] ?: true,
            bigBiteVibrate = p[BIG_BITE_VIBRATE] ?: true,
            bigBiteVibrateMs = BigBiteTuning.snapVibrateMs(
                p[BIG_BITE_VIBRATE_MS] ?: BigBiteTuning.VIBRATE_DEFAULT_MS,
            ),
        )
    }

    suspend fun save(f: AutoFeatures) {
        context.featureStore.edit {
            it[LEMPAR] = f.lempar
            it[MINIGAME] = f.minigame
            it[BOSS] = true
            it[TUTUP] = f.tutup
            it[ANTI_STUCK] = f.antiStuck
            it[BAG_FULL] = true
            it[DEBUG] = f.debug
            it[GARIS] = f.garis
            it[MODE] = f.mode.name
            it[BIG_BITE_AUTO_TAP] = f.bigBiteAutoTap
            it[BIG_BITE_VIBRATE] = f.bigBiteVibrate
            it[BIG_BITE_VIBRATE_MS] = BigBiteTuning.snapVibrateMs(f.bigBiteVibrateMs)
        }
    }

    suspend fun reset() {
        context.featureStore.edit { it.clear() }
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
        val MODE = stringPreferencesKey("mode")
        val BIG_BITE_AUTO_TAP = booleanPreferencesKey("big_bite_auto_tap")
        val BIG_BITE_VIBRATE = booleanPreferencesKey("big_bite_vibrate")
        val BIG_BITE_VIBRATE_MS = intPreferencesKey("big_bite_vibrate_ms")
    }
}
