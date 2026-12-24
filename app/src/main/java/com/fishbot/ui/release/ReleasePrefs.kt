package com.fishbot.ui.release

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.releaseStore by preferencesDataStore(name = "release_ui")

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
            popup = roiFrom(
                p,
                POPUP_X,
                POPUP_Y,
                POPUP_W,
                POPUP_H,
                Roi.Popup,
            ),
            bar = roiFrom(
                p,
                BAR_X,
                BAR_Y,
                BAR_W,
                BAR_H,
                Roi.Bar,
            ),
            castBar = roiFrom(
                p,
                CAST_X,
                CAST_Y,
                CAST_W,
                CAST_H,
                Roi.CastBar,
            ),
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

    /** ROI baru disimpan dalam persen × 1000 (presisi 0,001% layar). */
    private fun roiFrom(
        p: Preferences,
        kx: Preferences.Key<Int>,
        ky: Preferences.Key<Int>,
        kw: Preferences.Key<Int>,
        kh: Preferences.Key<Int>,
        default: Roi,
    ): Roi = Roi(
        (p[kx] ?: (default.x * ROI_SCALE).toInt()) / ROI_SCALE,
        (p[ky] ?: (default.y * ROI_SCALE).toInt()) / ROI_SCALE,
        (p[kw] ?: (default.w * ROI_SCALE).toInt()) / ROI_SCALE,
        (p[kh] ?: (default.h * ROI_SCALE).toInt()) / ROI_SCALE,
    )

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
            it[POPUP_X] = (roi.popup.x * ROI_SCALE).toInt()
            it[POPUP_Y] = (roi.popup.y * ROI_SCALE).toInt()
            it[POPUP_W] = (roi.popup.w * ROI_SCALE).toInt()
            it[POPUP_H] = (roi.popup.h * ROI_SCALE).toInt()
            it[BAR_X] = (roi.bar.x * ROI_SCALE).toInt()
            it[BAR_Y] = (roi.bar.y * ROI_SCALE).toInt()
            it[BAR_W] = (roi.bar.w * ROI_SCALE).toInt()
            it[BAR_H] = (roi.bar.h * ROI_SCALE).toInt()
            it[CAST_X] = (roi.castBar.x * ROI_SCALE).toInt()
            it[CAST_Y] = (roi.castBar.y * ROI_SCALE).toInt()
            it[CAST_W] = (roi.castBar.w * ROI_SCALE).toInt()
            it[CAST_H] = (roi.castBar.h * ROI_SCALE).toInt()
        }
    }

    private companion object {
        const val ROI_SCALE = 1_000f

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
        val POPUP_X = intPreferencesKey("popup_x")
        val POPUP_Y = intPreferencesKey("popup_y")
        val POPUP_W = intPreferencesKey("popup_w")
        val POPUP_H = intPreferencesKey("popup_h")
        val BAR_X = intPreferencesKey("bar_x")
        val BAR_Y = intPreferencesKey("bar_y")
        val BAR_W = intPreferencesKey("bar_w")
        val BAR_H = intPreferencesKey("bar_h")
        val CAST_X = intPreferencesKey("cast_x")
        val CAST_Y = intPreferencesKey("cast_y")
        val CAST_W = intPreferencesKey("cast_w")
        val CAST_H = intPreferencesKey("cast_h")
    }
}
