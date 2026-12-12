package com.fishbot.ui.release

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fishbot.vision.NormRect
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class Roi(val x: Float, val y: Float, val w: Float, val h: Float) {
    companion object {
        val Popup = Roi(28.4f, 12.5f, 43f, 60f)
        val Bar = Roi(59f, 26f, 8.1f, 57.6f)
        val Button = Roi(84.4f, 65f, 14.4f, 32f)
        val Bag = Roi(69.6875f, 84.0278f, 5.625f, 12.5f)
    }
}

fun Roi.toNormRect(): NormRect =
    NormRect(
        left = (x / 100f).coerceIn(0f, 1f),
        top = (y / 100f).coerceIn(0f, 1f),
        right = ((x + w) / 100f).coerceIn(0f, 1f),
        bottom = ((y + h) / 100f).coerceIn(0f, 1f),
    )

data class CalibrationRoi(
    val popup: Roi = Roi.Popup,
    val bar: Roi = Roi.Bar,
    val button: Roi = Roi.Button,
    val bag: Roi = Roi.Bag,
)

data class SessionEntry(
    val epochMillis: Long,
    val durationSec: Long,
    val status: String,
    val kind: String,
)

private val Context.releaseStore by preferencesDataStore(name = "release_ui")
private val Context.sessionStore by preferencesDataStore(name = "session_history")

class ReleasePrefs(private val context: Context) {

    suspend fun onboardingDone(): Boolean =
        context.releaseStore.data.first()[ONBOARDED] ?: false

    suspend fun setOnboardingDone(done: Boolean) {
        context.releaseStore.edit { it[ONBOARDED] = done }
    }

    suspend fun delayMs(): Int = context.releaseStore.data.first()[DELAY] ?: 1_400

    suspend fun setDelayMs(value: Int) {
        context.releaseStore.edit { it[DELAY] = value }
    }

    suspend fun calibration(): CalibrationRoi =
        calibrationFrom(context.releaseStore.data.first())

    fun calibrationFlow(): Flow<CalibrationRoi> =
        context.releaseStore.data.map(::calibrationFrom)

    private fun calibrationFrom(p: Preferences): CalibrationRoi {
        return CalibrationRoi(
            popup = Roi.Popup,
            bar = Roi.Bar,
            button = Roi(
                (p[BTN_X] ?: 844) / 10f,
                (p[BTN_Y] ?: 650) / 10f,
                (p[BTN_W] ?: 144) / 10f,
                (p[BTN_H] ?: 320) / 10f,
            ),
            bag = Roi(
                (p[BAG_X] ?: 697) / 10f,
                (p[BAG_Y] ?: 840) / 10f,
                (p[BAG_W] ?: 56) / 10f,
                (p[BAG_H] ?: 125) / 10f,
            ),
        )
    }

    suspend fun buttonCalibrated(): Boolean {
        val p = context.releaseStore.data.first()
        return p[BUTTON_CALIBRATED]
            ?: (p[BTN_X] != null || p[BTN_Y] != null || p[BTN_W] != null || p[BTN_H] != null)
    }

    suspend fun markButtonCalibrated() {
        context.releaseStore.edit { it[BUTTON_CALIBRATED] = true }
    }

    suspend fun saveCalibration(roi: CalibrationRoi) {
        context.releaseStore.edit {
            it[BTN_X] = (roi.button.x * 10).toInt()
            it[BTN_Y] = (roi.button.y * 10).toInt()
            it[BTN_W] = (roi.button.w * 10).toInt()
            it[BTN_H] = (roi.button.h * 10).toInt()
            it[BAG_X] = (roi.bag.x * 10).toInt()
            it[BAG_Y] = (roi.bag.y * 10).toInt()
            it[BAG_W] = (roi.bag.w * 10).toInt()
            it[BAG_H] = (roi.bag.h * 10).toInt()
        }
    }

    private companion object {
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val DELAY = intPreferencesKey("delay_ms")
        val BTN_X = intPreferencesKey("btn_x")
        val BTN_Y = intPreferencesKey("btn_y")
        val BTN_W = intPreferencesKey("btn_w")
        val BTN_H = intPreferencesKey("btn_h")
        val BUTTON_CALIBRATED = booleanPreferencesKey("button_calibrated")
        val BAG_X = intPreferencesKey("bag_x")
        val BAG_Y = intPreferencesKey("bag_y")
        val BAG_W = intPreferencesKey("bag_w")
        val BAG_H = intPreferencesKey("bag_h")
    }
}

class SessionHistoryStore(private val context: Context) {

    suspend fun load(): List<SessionEntry> {
        val raw = context.sessionStore.data.first()[ENTRIES] ?: return emptyList()
        return raw.split("\n").mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size != 5) return@mapNotNull null
            SessionEntry(
                epochMillis = parts[0].toLongOrNull() ?: return@mapNotNull null,
                durationSec = parts[1].toLongOrNull() ?: return@mapNotNull null,
                // parts[2] was the strike count; kept as a placeholder so old
                // history lines still load.
                status = parts[3],
                kind = parts[4],
            )
        }
    }

    suspend fun add(entry: SessionEntry) {
        val current = load().take(49)
        val line = listOf(
            entry.epochMillis.toString(),
            entry.durationSec.toString(),
            "0",
            entry.status.replace("|", "/"),
            entry.kind,
        ).joinToString("|")
        val next = (listOf(line) + current.map { it.encode() }).joinToString("\n")
        context.sessionStore.edit { it[ENTRIES] = next }
    }

    suspend fun clear() {
        context.sessionStore.edit { it[ENTRIES] = "" }
    }

    private fun SessionEntry.encode(): String = listOf(
        epochMillis.toString(),
        durationSec.toString(),
        "0",
        status.replace("|", "/"),
        kind,
    ).joinToString("|")

    private companion object {
        val ENTRIES = stringPreferencesKey("entries")
    }
}
