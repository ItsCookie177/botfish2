# FishBot

Auto-player Android untuk game mancing (APK WebView). Baca layar via
MediaProjection, inject sentuhan via Shizuku atau root.
Spec lengkap: `SPEC.md`. Baca dulu sebelum mulai.

## Stack
- Kotlin, Jetpack Compose, minSdk 29, target 34
- Shizuku API (`ShizukuBinderWrapper`), libsu (root)
- MediaProjection + ImageReader
- DataStore untuk config

## Struktur modul
```
app/
  input/     InputBackend, ShizukuBackend, RootBackend
  capture/   CaptureEngine (foreground service)
  vision/    Detector (state + bar)
  control/   Controller, StateMachine
  ui/        overlay, kalibrasi, settings
docs/ref/    screenshot tiap state, video minigame (jangan dihapus)
```

## Aturan kerja
- Kerjakan bertahap sesuai "Tahapan kerja" di SPEC.md. Selesai satu
  tahap, berhenti dan minta user tes di HP sebelum lanjut.
- Semua koordinat dan warna dari config kalibrasi, bukan hardcode.
- Jangan spawn proses per event input (`input tap`, `su -c` per tap).
  Pakai binder Shizuku atau persistent su shell.
- Kirim DOWN/UP hanya saat status hold berubah, bukan tiap frame.
- Backend input dipilih berdasarkan kemampuan (`pingBinder()`,
  `Shell.isRoot`), bukan nama app manager. Harus jalan di Shizuku, fork
  Shizuku (Next, Sui), Magisk, KernelSU, KernelSU Next, dan APatch.
- Ada 4 state (IDLE, WAITING, MINIGAME, RESULT). Cek RESULT (popup) SEBELUM
  IDLE, karena tombol Mancing tetap terlihat di belakang popup.
- Log latency tiap loop (capture, detect, inject) ke logcat tag `FishBot`.
- Unit test Detector pakai screenshot di `docs/ref/`.
- Jangan tambah dependency besar (OpenCV dll) tanpa tanya dulu.
  Analisis piksel cukup manual di buffer yang sudah di-downscale.
- Jangan ubah mekanik di SPEC.md tanpa konfirmasi. Kalau ada yang
  belum jelas (misal perilaku tombol "Angkat"), tanya, jangan menebak.

## Perintah
```
./gradlew assembleDebug
./gradlew test
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb logcat -s FishBot
```

## Status terakhir
- Tahap 1–4 audit `ANALISIS.md` selesai, ada di branch
  `fix/tahap1-hapus-ocr-mutasi` lalu di-merge ke `main` (v1.18.5, code 38).
- Overlay programatik lama diganti UI Compose sesuai
  `docs/ref/FishBot – Overlay Sidebar.html`: floating group + sidebar,
  morph pill/panel, tab Kontrol/Fitur, gesture drag, HUD detection.
- State UI/gesture ada di `overlay/OverlayMath.kt`, konstanta di
  `OverlayTokens.kt`, preferensi posisi per orientasi di `SidebarPrefs.kt`.
- Kalibrasi: `ReleasePrefs` menyimpan ROI `button`, `bag`, `popup`,
  `barTrack`, `castBar`; `calibrationFlow()` membangun ulang `Detector`,
  mengisi `CaptureEngine.setCastBarRoi`, dan dipakai `driveAuto` untuk tap
  popup. `CalibrationRoi.toCalibration` memetakan default identik
  `Calibration.Default`.
- Guard tap popup: `TapFreshness`/`FrameStamp` (seq, panel, umur ≤ 350 ms)
  dicek di thread injeksi via `tapTrackedWhen`; `ShizukuBackend` cek tepat
  sebelum inject, `RootBackend` pakai `GuardedTap` untuk pasangan DOWN/UP.
- Rust/JNI: `libframevisionjni.so` (arm64-v8a) berisi `FrameVisionNative`,
  `BigBiteNative`, dan `BarDetectNative` (`readBar` saat MINIGAME, fallback
  Kotlin kalau `.so` tidak ada/gagal). Crate port: `framevisionpure-rs`,
  `bigbitepure-rs`, `bardetectpure-rs`.
- Performa: `CaptureEngine` salin RGBA plane langsung ke `IntArray` ARGB
  tanpa Bitmap perantara; `Detector` memakai scratch buffer per instance
  (satu instance per thread capture) dan HSV inline tanpa alokasi.
- Build: `proguard-rules.pro` punya `-keep` eksplisit untuk ketiga kelas
  JNI; `DebugSaver` me-recycle bitmap sementara.
- `CastController`, `ResultPopupTracker`, dan `setFeature()` yang tidak
  terpakai sudah dihapus. `SPEC.md` mode boss battle ditandai belum
  diimplementasikan (fitur `boss` overlay = Big Bite auto-tap).
- `ANALISIS.md` tetap untracked, jangan di-commit.

## Langkah selanjutnya
1. Tes di HP pakai APK v1.18.5: siklus penuh IDLE -> CASTING -> WAITING ->
   bite -> MINIGAME -> RESULT, rotasi layar, beberapa rarity kartu hasil,
   dan debug crop big bite (build debug).
2. Kandidat unit Rust berikutnya (`CastBarReader.read` atau `BagDetector`)
   dengan pola adapter primitif -> rekaman -> port -> diff -> bench -> JNI.
3. Kalau ada bug tap/overlay, cek dulu APK memuat `libframevisionjni.so`
   (log `libframevisionjni tidak tersedia` = jalur Kotlin).

## Konteks device
Isi di SPEC.md bagian "Info device". Kalau RootBackend error, minta
user kirim output `getevent -p` dan `wm size`.

## Catatan
Bot di game online bisa melanggar ToS. Proyek ini untuk pemakaian
pribadi di HP sendiri.

## Versioning (Semantic Versioning)
Gunakan format versi `MAJOR.MINOR.PATCH` (contoh: `v1.4.8`).

- **MAJOR:** Naikkan jika ada perubahan besar atau breaking changes. Reset MINOR dan PATCH ke `0`.
- **MINOR:** Naikkan jika menambahkan fitur baru tanpa breaking changes. Reset PATCH ke `0`.
- **PATCH:** Naikkan jika memperbaiki bug, error, atau melakukan perbaikan kecil.

Ketentuan:
- Selalu gunakan versioning secara konsisten.
- Jangan menaikkan versi tanpa alasan yang sesuai.
- Pastikan versi aplikasi diperbarui pada seluruh konfigurasi dan metadata yang relevan.
- Jangan mengubah MAJOR hanya untuk penambahan fitur biasa.