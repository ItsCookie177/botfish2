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
    val GlassTintCard = Color(0x8C18181C)
    val GlassTintTile = Color(0x6618181C)
    val GlassTintNav = Color(0x3310141C)
    val GlassTintToast = Color(0xB326262C)
    val GlassTintDialog = Color(0xDB18181C)
    val GlassTintButton = Color(0x992B2B31)
    val GlassTintTrack = Color(0x660B0B0D)
    val GlassBorder = Color(0x24FFFFFF)

    // Panel overlay.
    const val PANEL_WIDTH_DEFAULT = 640
    const val PANEL_HEIGHT_DEFAULT = 360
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
    const val PANEL_SEARCH_HEIGHT_DP = 32
    const val PANEL_CLOSE_DP = 48
}

/** Tiga tema permukaan panel overlay yang dipakai launcher. */
enum class PanelColor(
    val label: String,
    val surface: Color,
    val row: Color,
    val line: Color,
) {
    TERANG("Terang", Color(0xFFE9EBEE), Color(0xFFFFFFFF), Color(0xFFD8DBE0)),
    PERAK("Perak", Color(0xFFDEE0E4), Color(0xFFF7F8F9), Color(0xFFC9CDD4)),
    KREM("Krem", Color(0xFFF3EDE2), Color(0xFFFFFCF6), Color(0xFFE2D9C8)),
    ROSE("Rose", Color(0xFFF6E8EB), Color(0xFFFFFFFF), Color(0xFFE8D1D7)),
    PERSIK("Persik", Color(0xFFF8EBE3), Color(0xFFFFFFFF), Color(0xFFEBD6C8)),
}
