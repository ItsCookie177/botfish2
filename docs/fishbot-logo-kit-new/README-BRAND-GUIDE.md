# FishBot — Brand & Android Asset Kit

## 1. Palet Warna
- **Primary (Logo Utama — Latar Putih):**
  - Background: `#FFFFFF`
  - Ikon & "Fish": `#111317` (Obsidian Ink)
  - "Bot" (aksen netral): `#525866` (Slate Neutral)
- **Secondary (Versi Gelap / Glassmorphism UI):**
  - Background: `#111317` (Obsidian Dark)
  - Ikon & "Fish": `#FFFFFF`
  - "Bot" (aksen netral): `#9CA3AF` (Cool Silver)

## 2. Struktur File Android (`android/res/`)
- `mipmap-anydpi-v26/ic_launcher.xml` & `ic_launcher_round.xml` — Adaptive Icon siap pakai (safe zone `66/108 dp`).
- `drawable/ic_launcher_foreground.xml` & `ic_launcher_background.xml` — Vector Drawable versi utama (latar putih, ikan gelap).
- `drawable/ic_launcher_foreground_dark.xml` & `ic_launcher_background_dark.xml` — Vector Drawable versi gelap (latar gelap, ikan putih).
- `drawable/ic_stat_fishbot.xml` & `drawable-*/ic_stat_fishbot.png` — Ikon monokrom status bar / notifikasi (`24dp`).
- `drawable/ic_overlay_pill.xml` — Ikon pil overlay `48dp` dengan ketebalan garis yang dioptimalkan untuk ukuran kecil.
- `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/` — Ekspor PNG lengkap (`48px` s.d. `192px`).
