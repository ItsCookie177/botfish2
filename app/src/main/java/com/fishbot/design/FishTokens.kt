package com.fishbot.design

import androidx.compose.ui.graphics.Color

/**
 * Satu sumber nilai desain untuk aplikasi dan panel overlay.
 * Jangan menulis warna/ukuran baru di layar; pakai token di sini.
 */
object FishTokens {
    // Warna dasar (gelap netral, tanpa aksen hijau/biru).
    val Bg = Color(0xFF0B0B0D)
    val Surface = Color(0xFF18181C)
    val Row = Color(0xFF0B0B0D)
    val Line = Color(0xFF2B2B31)
    val Text = Color(0xFFF2F2F5)
    val TextDim = Color(0xFF9A9AA6)
    val Accent = Color(0xFFECECF1)
    val AccentDeep = Color(0xFFCFCFD8)
    val OnAccent = Color(0xFF111111)
    val Secondary = Color(0xFF2B2B31)
    val Off = Color(0xFF6B6B76)
    val KnobOn = Color(0xFF1B1B20)
    val Track = Color(0xFF3B3B44)

    // Aksi merusak saja.
    val Danger = Color(0xFFEE6A55)
    val DangerDeep = Color(0xFFB8392B)
    val DangerText = Color(0xFFFF9C8E)
    val DangerBg = Color(0x29EE6A55)

    // Peringatan (metode tap mati, penyebab error).
    val Warn = Color(0xFFF5A623)
    val WarnBorder = Color(0x73F5A623)
    val WarnBg = Color(0x1FF5A623)

    // Permukaan lain.
    val ChipBg = Color(0x14FFFFFF)
    val ToastBorder = Color(0xFF3B3B44)
    val Scrim = Color(0x99050508)
    val PreviewTop = Color(0xFF22242B)
    val PreviewBottom = Color(0xFF16171C)
    val SheetLine = Color(0xFF2B2B31)

    // Radius.
    const val RADIUS_CARD = 14
    const val RADIUS_CONTROL = 12
    const val RADIUS_PANEL_DEFAULT = 18
    const val RADIUS_PANEL_MIN = 8
    const val RADIUS_PANEL_MAX = 28
    const val RADIUS_NAV = 22
    // Ruang bawah konten supaya item terakhir bisa digulir di atas navbar kaca.
    const val NAV_CLEARANCE_DP = 108
    // Radius khusus aplikasi (launcher). Overlay punya token sendiri.
    const val APP_RADIUS_CARD = 12
    const val APP_RADIUS_DIALOG = 18
    const val APP_RADIUS_PILL = 99
    const val ICON_CIRCLE_DP = 44
    const val TOUCH_DP = 44
    const val BORDER_DP = 1

    // Liquid glass: mati otomatis saat baterai di bawah ambang ini.
    const val GLASS_BATTERY_CUTOFF = 20

    // Warna liquid glass aplikasi.
    val GlassAmbientTop = Color(0xFF0C1626)
    val GlassAmbientMid = Color(0xFF141026)
    val GlassOrbBlue = Color(0xCC4C8DFF)
    val GlassOrbViolet = Color(0xC78B5CF6)
    val GlassOrbTeal = Color(0xB02DD4BF)
    val GlassOrbWarm = Color(0xBFB4703A)
    val GlassTintCard = Color(0x8018181C)
    val GlassTintTile = Color(0x6618181C)
    val GlassTintNav = Color(0x3310141C)
    val GlassTintToast = Color(0xB326262C)
    val GlassTintDialog = Color(0xDB18181C)
    val GlassTintButton = Color(0x992B2B31)
    val GlassTintTrack = Color(0x660B0B0D)
    val GlassBorder = Color(0x24FFFFFF)

    // Panel overlay.
    const val PANEL_WIDTH_DEFAULT = 580
    const val PANEL_HEIGHT_DEFAULT = 330
    const val PANEL_WIDTH_MIN = 400
    const val PANEL_WIDTH_MAX = 780
    const val PANEL_HEIGHT_MIN = 240
    const val PANEL_HEIGHT_MAX = 420
    const val PANEL_MARGIN = 16
    const val PANEL_SIDEBAR_MIN = 132
    const val PANEL_SIDEBAR_MAX = 168
    const val PANEL_TRANSPARENCY_DEFAULT = 96
    const val PANEL_TRANSPARENCY_MIN = 50
    const val PANEL_TRANSPARENCY_MAX = 100
    const val PANEL_HANDLE_DP = 40
    const val PANEL_SEARCH_HEIGHT_DP = 38
    const val PANEL_CLOSE_DP = 48
}

/** Lima warna permukaan panel overlay. */
enum class PanelColor(
    val label: String,
    val surface: Color,
    val row: Color,
    val line: Color,
) {
    HITAM("Hitam", Color(0xFF0B0B0D), Color(0xFF18181C), Color(0xFF2B2B31)),
    ABU("Abu", Color(0xFF1C1D22), Color(0xFF272830), Color(0xFF3A3B44)),
    UNGU("Ungu", Color(0xFF15101F), Color(0xFF211A35), Color(0xFF352B52)),
    LAUT("Laut", Color(0xFF0A1620), Color(0xFF12222F), Color(0xFF223646)),
    HUTAN("Hutan", Color(0xFF0D1510), Color(0xFF16241A), Color(0xFF25392B)),
}
