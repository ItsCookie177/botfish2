package com.fishbot.overlay

import com.fishbot.design.FishTokens

/** Satu sumber angka untuk seluruh overlay; nilai bersama ada di [FishTokens]. */
object OverlayTokens {
    const val SPACE_1_DP = 4
    const val SPACE_2_DP = 8
    const val SPACE_3_DP = 12
    const val SPACE_4_DP = 16
    const val SPACE_6_DP = 24

    const val TILE_RADIUS_DP = FishTokens.RADIUS_CONTROL
    const val BUTTON_RADIUS_DP = FishTokens.RADIUS_CONTROL
    const val BUTTON_MIN_DP = FishTokens.TOUCH_DP
    const val BUTTON_SMALL_MIN_DP = FishTokens.TOUCH_DP
    const val PANEL_RADIUS_DP = FishTokens.RADIUS_PANEL_DEFAULT
    const val BUTTON_BORDER_DP = FishTokens.BORDER_DP
    const val TILE_BORDER_DP = FishTokens.BORDER_DP
    const val PANEL_BORDER_DP = FishTokens.BORDER_DP
    const val PILL_BORDER_DP = 3
    const val TOUCH_TARGET_DP = 48
    const val DISABLED_ALPHA = 0.45f
    const val PRESS_SCALE = 0.94f
    const val PRESS_DOWN_DP = 2
    const val FOCUS_BORDER_DP = 2

    const val PANEL_WIDTH_DP = FishTokens.PANEL_WIDTH_DEFAULT
    const val PANEL_HEIGHT_DP = FishTokens.PANEL_HEIGHT_DEFAULT
    const val PANEL_WIDTH_MIN_DP = FishTokens.PANEL_WIDTH_MIN
    const val PANEL_WIDTH_MAX_DP = FishTokens.PANEL_WIDTH_MAX
    const val PANEL_HEIGHT_MIN_DP = FishTokens.PANEL_HEIGHT_MIN
    const val PANEL_HEIGHT_MAX_DP = FishTokens.PANEL_HEIGHT_MAX
    const val PANEL_SCREEN_MARGIN_DP = FishTokens.PANEL_MARGIN
    const val PANEL_PADDING_DP = 0
    const val PANEL_GAP_DP = 0
    const val PANEL_SIDEBAR_MIN_DP = FishTokens.PANEL_SIDEBAR_MIN
    const val PANEL_SIDEBAR_MAX_DP = FishTokens.PANEL_SIDEBAR_MAX
    const val PANEL_SIDEBAR_FRACTION = 0.3f
    const val PANEL_SIDEBAR_PADDING_DP = 10
    const val PANEL_BODY_PADDING_DP = 12
    const val PANEL_HANDLE_DP = FishTokens.PANEL_HANDLE_DP
    const val PANEL_SEARCH_HEIGHT_DP = FishTokens.PANEL_SEARCH_HEIGHT_DP
    const val PANEL_TRANSPARENCY_DEFAULT = FishTokens.PANEL_TRANSPARENCY_DEFAULT
    const val PANEL_TRANSPARENCY_MIN = FishTokens.PANEL_TRANSPARENCY_MIN
    const val PANEL_TRANSPARENCY_MAX = FishTokens.PANEL_TRANSPARENCY_MAX
    const val PANEL_RADIUS_MIN_DP = FishTokens.RADIUS_PANEL_MIN
    const val PANEL_RADIUS_MAX_DP = FishTokens.RADIUS_PANEL_MAX
    const val NAV_WIDTH_DP = FishTokens.PANEL_SIDEBAR_MIN
    const val NAV_RADIUS_DP = FishTokens.RADIUS_CONTROL
    const val NAV_ITEM_MIN_DP = 44
    const val NAV_ICON_DP = 18
    const val NAV_LABEL_SP = 12.5f
    const val NAV_ITEM_PADDING_DP = 8
    const val NAV_ICON_GAP_DP = 6

    // Token navigasi bawah layar utama; tetap dipakai ui/release.
    const val NAV_HEIGHT_DP = 72
    const val NAV_TAB_HEIGHT_DP = 56
    const val NAV_MARGIN_DP = 16
    const val NAV_BOTTOM_MARGIN_DP = 14
    const val NAV_BORDER_DP = FishTokens.BORDER_DP
    const val NAV_PADDING_DP = 4
    const val NAV_LABEL_BIG_FONT_SP = 10
    const val NAV_CONTENT_EXTRA_DP = 24
    const val NAV_FRONT_STIFFNESS = 220f
    const val NAV_BACK_STIFFNESS = 140f
    const val NAV_DAMPING = 0.75f
    const val NAV_SLOP_DP = 8
    const val NAV_MOVING_DP_PER_S = 40f
    const val NAV_DIM_ALPHA = 0.45f
    const val BRAND_ICON_DP = 30
    const val BRAND_LABEL_SP = 14f
    const val BRAND_SUB_SP = 10f
    const val HEADER_TITLE_SP = 17f
    const val HEADER_SUB_SP = 12f
    const val CLOSE_VISUAL_DP = 32
    const val SETTING_ROW_MIN_DP = 52
    const val SETTING_LABEL_SP = 13f
    const val SETTING_DETAIL_SP = 11f
    const val PANEL_VERSION_SP = 10.5f
    const val THEME_CARD_HEIGHT_DP = 92
    const val THEME_CARD_BAR_DP = 8
    const val THEME_CARD_CHECK_DP = 22
    const val FEATURE_COLUMNS = 4
    const val FEATURE_GRID_GAP_DP = 6
    const val FEATURE_TILE_MIN_DP = 52
    const val FEATURE_TEXT_SP = 11f
    const val FEATURE_DOT_DP = 6
    const val CHIP_MIN_DP = 48
    const val CHIP_RADIUS_DP = 14
    const val SEG_CONTAINER_RADIUS_DP = 16
    const val SEG_PADDING_DP = 4
    const val SEG_ITEM_MIN_DP = 44
    const val SEG_ITEM_RADIUS_DP = 12
    const val SEG_LABEL_SP = 13f
    const val SLIDER_TRACK_DP = 10
    const val SLIDER_BORDER_DP = 2
    const val SLIDER_THUMB_DP = 22
    const val SLIDER_RING_DP = 3
    const val SLIDER_STEP_BUTTON_DP = 40
    const val SLIDER_HEIGHT_DP = 44
    const val SLIDER_LABEL_GAP_DP = 8
    const val DIALOG_MAX_WIDTH_DP = 300
    const val DIALOG_SHAKE_DP = 4

    const val PILL_SMALL_HEIGHT_DP = 44
    const val PILL_SMALL_BUTTON_DP = 34
    const val PILL_SMALL_TIMER_SP = 12f
    const val PILL_SMALL_STAGE_SP = 9.5f
    const val PILL_SMALL_CHIP_DP = 24
    const val PILL_MEDIUM_HEIGHT_DP = 52
    const val PILL_MEDIUM_BUTTON_DP = 42
    const val PILL_MEDIUM_TIMER_SP = 14f
    const val PILL_MEDIUM_STAGE_SP = 10.5f
    const val PILL_MEDIUM_CHIP_DP = 28
    const val PILL_LARGE_HEIGHT_DP = 58
    const val PILL_LARGE_BUTTON_DP = 48
    const val PILL_LARGE_TIMER_SP = 15f
    const val PILL_LARGE_STAGE_SP = 11f
    const val PILL_LARGE_CHIP_DP = 32
    const val PILL_PADDING_DP = 2
    const val PILL_BLUR_STEPS = 6
    const val PILL_TOUCH_DP = 48
    const val PILL_ICON_DP = 20
    const val PILL_STAT_ICON_DP = 14
    const val PILL_STAT_GAP_DP = 4
    const val PILL_SECTION_GAP_DP = 8
    const val PILL_CHIP_PADDING_DP = 8
    const val PILL_CHIP_RADIUS_DP = 14
    const val PILL_OUTER_PAD_DP = 10
    const val PILL_GLOW_DP = 9
    const val PILL_RIM_OFFSET_DP = 4
    const val PILL_TEXT_BLUR_DP = 4
    const val PILL_TEXT_RISE_DP = 6
    const val PILL_SHORT_ERROR_MAX = 18
    const val PILL_DRAG_SLOP_DP = 6
    const val PILL_SNAP_ZONE_DP = 48
    const val PILL_EDGE_MARGIN_DP = 6
    const val PILL_FADE_ALPHA = 0.5f
    const val PILL_IDLE_MS = 3_000L
    const val PILL_FADE_MS = 400L
    const val PILL_SNAP_MS = 300L

    const val SWITCH_TRACK_WIDTH_DP = 44
    const val SWITCH_TRACK_HEIGHT_DP = 26
    const val SWITCH_KNOB_DP = 20
    const val SWITCH_INSET_DP = 3
    const val SWITCH_TRACK_LEFT_DP = 4
    const val SWITCH_RIGHT_GAP_DP = 3
    const val SWITCH_TRAVEL_DP = 18
    const val SWITCH_TOUCH_WIDTH_DP = 52
    const val SWITCH_TOUCH_HEIGHT_DP = 48

    const val DURATION_FAST_MS = 120
    const val DURATION_BASE_MS = 240
    const val MENU_OPEN_SCALE = 0.94f
    const val SCRIM_ALPHA = 0.6f
    const val DIALOG_SCRIM_ALPHA = 0.35f
    const val BLUR_MIN_DP = 0
    const val BLUR_MAX_DP = 24
    const val BLUR_STEP_DP = 2
    const val BLUR_DEFAULT_DP = 12
    const val BLUR_API = 31

    const val DELAY_MIN_MS = 500
    const val DELAY_MAX_MS = 2_500
    const val DELAY_STEP_MS = 25
    const val DEFAULT_DELAY_MS = 1_400

    const val CLEAN_FRAME_MS = 450L
    const val HUD_RING_MS = 2_000L
    const val HUD_RING_ANIM_MS = 2_400L
    const val MESSAGE_MS = 2_600L

    // Tas penuh: pil merah berkedip 1 Hz + cincin memudar.
    const val BAG_FULL_LABEL = "Tas penuh"
    const val BAG_BLINK_MS = 1_000
    const val BAG_BLINK_MIN_ALPHA = 0.6f
    const val BAG_RING_MAX_DP = 8
    const val BAG_RING_ALPHA = 0.7f
    const val BAG_RING_STROKE_DP = 2
    const val BAG_CHIP_WHITE_ALPHA = 0.25f
}
