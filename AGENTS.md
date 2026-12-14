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
- Overlay programatik lama diganti UI Compose sesuai
  `docs/ref/FishBot – Overlay Sidebar.html`: floating group + sidebar,
  morph pill/panel, tab Kontrol/Fitur, gesture drag, HUD detection.
- State UI/gesture ada di `overlay/OverlayMath.kt`, konstanta di
  `OverlayTokens.kt`, preferensi posisi per orientasi di `SidebarPrefs.kt`.
- `vision/ButtonDetector.kt` dipakai bersama oleh HUD detection dan
  kalibrasi. Deteksi pakai komponen piksel biru tanpa morphology; hasil
  disimpan ke `ReleasePrefs` sebagai `Roi.Button`.
- Runtime action sudah membaca kalibrasi tombol: `CaptureService`
  mengoleksi `ReleasePrefs.calibrationFlow()` dan memakai titik tengah
  `Roi.Button` untuk tap/hold (`holdPoint()`), bukan `Calibration.Default`.
  `ToggleOverlayService` juga langsung mengisi `CaptureBus.buttonPoint`
  setelah Deteksi HUD supaya service yang sedang jalan ikut ter-update.
- Unit test: `OverlayMathTest`, `ButtonDetectorTest` (fixture IDLE +
  sintetis). Total 96 test lulus di CI.
- Migrasi Rust tahap vision: `FrameVisionPure.analyze` dan
  `BigBiteDetector.scan` punya port Rust (`rust/framevisionpure-rs`,
  `rust/bigbitepure-rs`) plus JNI tangan sendiri di
  `rust/framevision-jni` (`libframevisionjni.so`, arm64-v8a).
  `CaptureService` / `CaptureEngine` memakai JNI kalau `.so` termuat dan
  buffer direct, lalu fallback ke Kotlin. Versi 1.11.0 (code 21).
- `ByteBuffer` tidak bisa lewat wire JSON rust-anything, jadi adapter
  rekaman `BigBitePure` mengirim base64; jalur produksi tetap JNI tanpa
  salinan.
- Masalah tap IDLE sudah ditutup: setelah Deteksi HUD, tap mengikuti
  `Roi.Button` terverifikasi normal di HP.

## Langkah selanjutnya
1. Cek SPEC.md tahap berikutnya dan pilih unit Rust berikutnya (calon:
   `CastBarReader.read` atau `BagDetector`), satu unit per putaran dengan
   pola yang sama: adapter primitif -> record -> port -> diff -> bench ->
   JNI.
2. Tes siklus penuh di HP: IDLE -> cast -> WAITING -> bite -> MINIGAME ->
   RESULT, lalu lanjut tahap berikutnya di SPEC.md.
3. Kalau ada bug tap/overlay, cek dulu APK terpasang memuat
   `libframevisionjni.so` (log `libframevisionjni tidak tersedia` = jalur
   Kotlin).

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