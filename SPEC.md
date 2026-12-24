# FishBot: Spec

Auto-player Android untuk game mancing berbasis WebView. Bot baca layar,
lalu inject sentuhan. Tidak menyentuh internal game.

## Mekanik game

Ada 5 state (urutan: IDLE -> CASTING -> WAITING -> MINIGAME -> RESULT).
IDLE, CASTING, WAITING, MINIGAME dibedakan dari tombol kanan bawah.
CASTING: tombol oranye "Lepas!" + bar tenaga lempar (detail di section
"Lempar umpan (CASTING)").
RESULT dibedakan dari popup di tengah layar.

| State    | Ciri                                              | Keterangan                              |
|----------|---------------------------------------------------|-----------------------------------------|
| IDLE     | tombol biru, teks "Mancing"                       | siap melempar                           |
| WAITING  | tombol abu-abu, teks "Angkat"                     | umpan sudah dilempar, nunggu ikan gigit |
| MINIGAME | tombol hijau, teks "Tarik"                        | minigame menangkap ikan                 |
| RESULT   | popup krem berborder hijau di tengah, teks kecil "Ketuk untuk menutup" di bawahnya | info ikan hasil tangkapan; ditutup dengan tap di dalam popup |

PENTING: saat RESULT, tombol "Mancing" biru di kanan bawah tetap terlihat
di belakang popup. Jadi RESULT harus dicek DULU sebelum IDLE, kalau tidak
bot salah baca sebagai IDLE dan tap Mancing saat popup masih terbuka.

Minigame:
- Bar vertikal berisi kotak hijau muda (dikontrol pemain) dan siluet
  ikan gelap yang gerak acak.
- Tahan Tarik = kotak naik. Lepas = kotak turun (gravitasi).
- Progress bar hijau di kanan: naik kalau ikan di dalam kotak, turun kalau di luar.
- Selesai minigame (berhasil) muncul popup hasil (RESULT). Setelah
  ditutup dengan tap, kembali ke IDLE. Kalau ikan kabur, langsung
  kembali ke IDLE tanpa popup (sudah dikonfirmasi).

Hal lain yang perlu diketahui:
- "3/25" di tombol Mancing = progres per sesi. Di 25/25 dapat buff hoki.
- Umpan terbatas, direstok manual oleh user. Tidak perlu deteksi.
- Level/boost pemain tidak berpengaruh ke minigame.

Referensi visual ada di `docs/ref/` (screenshot tiap state, video minigame).
Koordinat dan warna dari kalibrasi, bukan hardcode.

## Arsitektur

### 1. InputBackend (interface)
`down(x, y)`, `up()`, `tap(x, y)`

- **ShizukuBackend**: `InputManager.injectInputEvent` lewat
  `ShizukuBinderWrapper`, MotionEvent DOWN/UP mode async.
  JANGAN spawn proses `input tap` (terlalu lambat).
- **RootBackend**: libsu dengan persistent su shell (jangan spawn su per
  event). Utama: tulis event raw ke device touchscreen. Fallback: helper
  `app_process` yang inject MotionEvent.
  - Auto-detect device: dari `getevent -p`, pilih yang punya
    INPUT_PROP_DIRECT + ABS_MT_POSITION_X (0x35) + ABS_MT_POSITION_Y (0x36),
    abaikan yang namanya mengandung "pen". Baca max axis dari output yang
    sama (jangan hardcode 719/1599).
  - Tulis langsung struct `input_event` (24 byte di 64-bit: timeval 16 +
    type 2 + code 2 + value 4) ke node device lewat satu file descriptor
    yang dibuka sekali (helper kecil yang jalan sebagai root, atau
    `su` + `dd`/FileOutputStream). JANGAN pakai perintah `sendevent` per
    event, karena tiap panggilan spawn proses baru dan terlalu lambat.
  - Urutan event, satu batch per aksi (protokol tipe B):
    - DOWN: ABS_MT_SLOT 0, ABS_MT_TRACKING_ID <id naik tiap sentuhan>,
      ABS_MT_POSITION_X, ABS_MT_POSITION_Y, ABS_MT_TOUCH_MAJOR 5,
      BTN_TOUCH 1, SYN_REPORT.
    - UP: ABS_MT_TRACKING_ID -1, BTN_TOUCH 0, SYN_REPORT.
  - Konversi rotasi (W=720, H=1600 dari axis panel; x,y = koordinat layar
    sekarang). Baca rotasi aktual saat start dan tiap ganti orientasi
    (`dumpsys input | grep SurfaceOrientation` atau Display API):
    - ROTATION_0: rawX = x, rawY = y
    - ROTATION_90: rawX = (W-1) - y, rawY = x
    - ROTATION_270: rawX = y, rawY = (H-1) - x
    Skalakan dulu ke range axis kalau resolusi layar beda dengan range panel.
    Tes konversi ini di tahap 1 dengan tap ke tombol yang diketahui
    posisinya.
- **Auto-select** saat start: Shizuku-compatible alive + permission, kalau
  tidak root, kalau tidak minta user pilih. Bisa di-override di settings
  (Auto / Shizuku / Root).

#### Kompatibilitas (pilih backend berdasarkan KEMAMPUAN, bukan nama app manager)
- **Shizuku-compatible**: pakai Shizuku API standar (`rikka.shizuku`,
  `ShizukuProvider`, `Shizuku.pingBinder()`, `checkSelfPermission`,
  `requestPermission`). Berlaku untuk Shizuku asli, fork seperti
  Shizuku Next, dan Sui (modul Magisk/KSU yang menyediakan API Shizuku),
  selama binder dan provider-nya kompatibel. Jangan hardcode package name
  manager. Deteksi lewat `pingBinder()`, bukan lewat cek app terpasang.
- Server Shizuku bisa jalan sebagai shell (uid 2000, via wireless debugging
  atau adb) atau root (uid 0). Baca `Shizuku.getUid()` dan tampilkan di
  UI. `injectInputEvent` jalan di kedua mode. Mode shell hilang setelah
  reboot; kalau binder mati (Binder death), hentikan controller dengan
  rapi dan coba sambung ulang, jangan crash.
- **Root via libsu** harus jalan di Magisk, KernelSU, KernelSU Next (KSUN),
  dan APatch. Deteksi dengan `Shell.getShell().isRoot`, bukan cek
  package manager. App harus ada di daftar Superuser manager masing-masing;
  kalau akses ditolak, tampilkan pesan yang jelas, bukan gagal diam-diam.
- Manifest: deklarasikan `ShizukuProvider`, dan tambahkan `<queries>` bila
  perlu untuk Android 11+ (package visibility).
- Interface `InputBackend` identik untuk semua. Controller dan StateMachine
  tidak boleh tahu backend mana yang aktif.

### 2. CaptureEngine
MediaProjection + ImageReader (RGBA_8888), foreground service
(type mediaProjection). Downscale supaya deteksi ringan.
Handle izin per-sesi Android 14+.

### 3. Detector
- `detectState()`: hasil IDLE / WAITING / MINIGAME / RESULT.
  Urutan cek: (1) RESULT dulu, deteksi popup lewat warna krem + border
  hijau di area tengah (ROI dari kalibrasi). (2) kalau bukan, cek warna
  piksel di titik tombol untuk IDLE / WAITING / MINIGAME.
  Butuh N frame berturut-turut sebelum ganti state. Warna tidak cocok =
  pertahankan state sebelumnya.
- `readBar()`: hanya dipanggil saat MINIGAME. Scan kolom bar, cari
  region hijau muda (kotak) dan piksel gelap (ikan)
  -> `box_top`, `box_bottom`, `fish_y`.

### 4. Controller (loop ~60 Hz, target < 50 ms capture -> input)
- Estimasi kecepatan kotak dari selisih frame (smoothing).
- Prediksi posisi ke depan (~150 ms), bandingkan dengan `fish_y`.
- Putuskan hold/release. Kirim DOWN/UP HANYA saat status berubah.
- Parameter bisa diatur: lookahead, deadzone, histeresis.

### 5. StateMachine
- **IDLE**: mulai cast (lihat section "Lempar umpan (CASTING)"), lalu
  tunggu transisi ke WAITING.
  Kalau tidak pindah dalam T1 detik, tap lagi (recovery).
- **WAITING**: jangan tap apa-apa, polling sampai jadi MINIGAME.
  Config `tap_angkat_on_bite` (default false) untuk kasus yang
  mengharuskan tap Angkat saat gigitan (belum dikonfirmasi).
- **MINIGAME**: jalankan controller sampai pindah state (ke RESULT,
  atau langsung ke IDLE kalau ikan kabur).
- **RESULT**: tunggu delay kecil (bisa diatur, default 500 ms), lalu tap
  DI DALAM popup (titik tengah ROI popup dari kalibrasi; tap di luar
  tidak menutup), tunggu popup hilang (jadi IDLE). Retap tiap T2 detik kalau popup belum hilang.
  Jangan tap Mancing selama RESULT.
- **Anti-stuck**: timeout per state (WAITING lebih longgar karena waktu
  gigitan acak; RESULT cukup pendek). Setelah M recovery berturut-turut tanpa hasil, stop dan notif.

### 6. UI
- Floating overlay (SYSTEM_ALERT_WINDOW) sebagai saklar ON/OFF bot.
  Referensi visual: `docs/ref/overlay-style.html` (buka di browser).
  - Style mengikuti UI game: tombol bulat berring krem (mirip tombol
    Mancing/Tarik/Angkat) dan pill krem (mirip pill Pulau/Rumahku).
    Token warna ada di file referensi, sampling ulang dari screenshot
    kalau perlu.
  - 3 status tombol: OFF (abu-abu, "Mulai"), ON (hijau, "Jalan",
    berdenyut pelan), ERROR (merah, "Error", bot berhenti).
  - Pill status di samping tombol: state sekarang + jumlah ikan; sembunyi
    otomatis 3 detik setelah OFF.
  - Tap = toggle. Tahan = geser, snap ke tepi, posisi disimpan.
  - Posisi default: tepi kiri, antara baris ikon chat dan joystick.
    Overlay TIDAK BOLEH menutupi tombol Mancing/Tarik/Angkat, bar
    minigame, popup hasil (area tap), dan ROI deteksi lain, karena
    overlay ikut tertangkap MediaProjection dan sentuhan inject bisa
    mengenai overlay.
  - Window: TYPE_APPLICATION_OVERLAY, FLAG_NOT_FOCUSABLE |
    FLAG_NOT_TOUCH_MODAL, supaya sentuhan di luar tombol tembus ke game.
  - UKURAN (koreksi): overlay terlalu besar dibanding UI game. Tinggi pill
    harus sama dengan pill "Pulau"/"Rumahku" di game, sekitar 62px fisik di
    layar 1600x720 (di screenshot agent sekarang sekitar 110px, kira-kira
    1.75x terlalu besar). Angka px di HTML referensi dikali 1.3 = piksel
    fisik; bagi (density / 160) untuk dapat dp. Jarak minimal 8dp dari tepi
    layar (pill sempat terpotong di tepi kiri).
  - STATUS di pill: teks pendek bahasa Indonesia, huruf biasa (bukan kapital
    semua), lebar teks dibuat tetap supaya pill tidak melebar-menyempit tiap
    ganti state. IDLE "Siap", CASTING "Melempar", WAITING "Nunggu gigitan",
    MINIGAME "Minigame", RESULT "Tutup hasil", bot OFF "Bot mati". Nama state
    mentah (WAITING dll) hanya di panel debug.
  - IKON SLIDER di pill: stroke 2.4 dari viewport 24 (sekitar 10% ukuran
    ikon), ikon 16 dari tombol 30 (rasio proporsional). Di screenshot ikon
    tampil seperti gumpalan karena garis terlalu tebal.
  - SLIDER DELAY LEMPAR: satu slider di bawah grid fitur di kartu, label
    "Delay lempar" + chip nilai (ms). Rentang 0-300 ms, langkah 10,
    default 60. Terhubung ke setting `cast_release_delay_ms` yang sama
    dengan panel utama (dua arah, berlaku di cast berikutnya tanpa restart).
    Di mode adaptif nilainya jadi offset tambahan pada waktu lepas hasil
    prediksi. Style game: track pasir, isi hijau, knob bulat biru berring
    krem; saat disentuh knob membesar 1.15 dan muncul balon nilai di
    atasnya; chip nilai bump saat berubah; haptic ringan per langkah
    (maksimal 1 getar per 30 ms). Tap di track melompat ke posisi.
    Aksesibilitas: role slider, +/- 10.
  - ANIMASI (wajib, acuan lengkap di bagian "Animasi" pada
    `docs/ref/feature-overlay-style.html`, yang jadi referensi UTAMA):
    - Tekan semua tombol: turun scale 0.9 (tile 0.93) + geser 1-2dp, 60ms;
      lepas memantul kembali (spring, dampingRatio 0.55, stiffness 600).
    - Toggle tile: crossfade warna 180ms + pop (1 -> 0.88 -> 1.07 -> 1,
      260ms). Tile nonaktif ditekan: nudge kiri-kanan 4dp, 240ms.
    - Chip n/6 berubah: bump 1 -> 1.3 -> 1, 200ms.
    - Lingkaran ON/OFF ganti state: pop 260ms, ikon baru masuk dari rotasi
      -90 derajat + scale 0.5 + fade (240ms); saat ON cincin hijau berdenyut
      loop 1.8 dtk. Teks status: fade + naik 5dp, 200ms.
    - Tombol slider: ikon berputar 90 derajat saat kartu terbuka (280ms).
    - Kartu: buka scale 0.86 -> 1 + fade + naik dari -8dp, 260ms (spring),
      origin pojok kanan atas; tutup scale 0.92 + fade 140ms lalu keluar
      dari layout.
    - Geser: pill/kartu "terangkat" (scale 1.05 / 1.03, bayangan membesar)
      saat mulai geser, turun lagi saat dilepas, 150ms.
    - Hormati reduced motion / animator duration scale sistem.
    - Pastikan komponen TIDAK dibuat ulang tiap ganti state (transisi hanya
      jalan kalau elemen yang sama berubah). Pakai state yang di-animate
      (animate*AsState, Animatable, updateTransition), bukan rebuild view.
    - Kalau animasi tetap tidak muncul di overlay: (1) cek
      `adb shell settings get global animator_duration_scale`, kalau 0
      semua animasi mati; (2) kalau pakai ComposeView di WindowManager,
      set ViewTreeLifecycleOwner, ViewTreeSavedStateRegistryOwner dan
      ViewTreeViewModelStoreOwner, dan lifecycle harus RESUMED, kalau tidak
      recomposition dan animasi bisa tidak jalan.
  - FONT: samakan dengan font game, yaitu Nunito (rounded sans). Pakai
    Bold (700) untuk teks biasa dan ExtraBold (800) untuk judul dan label
    tombol. Bundel file TTF di `res/font/` (nunito_bold.ttf,
    nunito_extrabold.ttf), JANGAN pakai downloadable fonts karena butuh
    Google Play Services dan bisa gagal di overlay. Semua teks overlay
    (pill, kartu, tile, tombol panel tes) pakai font ini, bukan font
    sistem (Roboto). Bandingkan dengan screenshot game di `docs/ref/`;
    kalau bentuk huruf terasa beda, laporkan sebelum ganti font lain.
  - LAYOUT FINAL (menggantikan tombol bulat besar 72dp di
    overlay-style.html): satu pill krem berisi, dari kiri ke kanan,
    lingkaran ON/OFF 38dp, teks status, chip n/6, tombol slider.
    Lingkaran hanya berisi ikon (play / pause / tanda seru) tanpa label
    teks. Warna lingkaran: abu (OFF), hijau berdenyut (ON), merah (ERROR).
    Ikon tombol slider: garis dengan dua titik (BUKAN hamburger), putih
    di atas latar biru saat kartu terbuka, ink di atas pasir saat tertutup.
    Badan pill adalah handle geser; lingkaran dan tombol slider hanya tap.
    Referensi: `docs/ref/feature-overlay-style.html`.
  - Overlay toggle fitur: referensi `docs/ref/feature-overlay-style.html`.
    Tombol slider kecil di pill membuka kartu fitur (grid 4 x 2, 7 fitur, ditambah slider Delay lempar di bawahnya). Tutup
    lewat tombol slider, tombol x, atau otomatis 8 detik tanpa sentuhan.
    Fitur (default): Lempar (ON), Minigame (ON), Boss (ON, butuh Minigame
    ON), Tutup popup (ON), Anti-stuck (ON), Tas penuh (ON), Debug (OFF). Fitur OFF berarti
    bot SKIP langkah itu dan menunggu, supaya pemain bisa melakukannya
    manual. Perubahan berlaku langsung tanpa restart bot, disimpan di
    DataStore.
  - Geser: dua handle terpisah. Tombol bulat (tahan lalu geser) memindahkan
    seluruh grup; header kartu fitur (area titik-titik) memindahkan kartu
    saja. Ambang geser 6dp. Selama menggeser jangan kirim aksi apa pun.
    Posisi tombol dan kartu disimpan terpisah, ditahan di dalam layar. Snap
    ke tepi hanya untuk tombol bulat.
  - Tombol ini juga ikut berubah ke ERROR kalau backend input mati
    (binder/root hilang) atau anti-stuck menghentikan bot.
- Layar kalibrasi: pilih ROI (tombol, bar) dan sampling warna dari
  screenshot langsung. Simpan di DataStore.
- Layar settings: backend, parameter controller, fps, debug.
- Mode debug: simpan frame + overlay hasil deteksi ke folder.

## Deteksi tas penuh

Tombol tas di hotbar (paling kanan, di sebelah kanan slot item) berubah saat
tas penuh: border menjadi merah-oranye dan muncul teks "Penuh" (putih
berbayang merah) di bawah ikon tas. Referensi: `docs/ref/bag-states.png`
(normal vs penuh). Di layar 1600x720, tombol tas sekitar x 1115-1205,
y 605-695 (ROI harus dari kalibrasi, bukan hardcode).

Deteksi:
- ROI hanya di tombol tas (jangan seluruh layar, badge notifikasi merah
  di tempat lain tidak boleh memicu).
- Positif kalau DUA-DUANYA cocok: (1) rasio piksel merah-oranye di cincin
  tepi tombol di atas ambang, (2) template match label "Penuh" di bagian
  bawah tombol. Sampling warna dari screenshot referensi.
- Stabil: minimal 3 frame berturut-turut dan >= 600 ms, supaya tidak
  terpicu oleh kedipan.
- Unit test: screenshot tas penuh sebagai positif, screenshot normal lain di
  `docs/ref/` sebagai negatif.

Kapan dicek: tiap kembali ke IDLE (setelah RESULT ditutup), dan tiap 1 detik
saat WAITING. Jangan memutus MINIGAME atau CASTING yang sedang berjalan.
Cek juga sebelum lemparan pertama saat bot baru dinyalakan.

Aksi saat tas penuh stabil:
1. Kalau tombol sedang ditahan, UP dulu.
2. Berhenti mancing, master bot jadi OFF (bukan ERROR).
3. Pill menampilkan "Tas penuh" warna merah 5 detik, lalu "Bot mati".
4. Kirim notifikasi Android heads-up + getar: "Tas penuh, bot berhenti"
   (pengguna sedang AFK, harus tahu bot sudah berhenti).
5. Kalau bot dinyalakan lagi saat tas masih penuh, langsung berhenti lagi
   dengan pesan yang sama (cegah loop).

Fitur "Tas penuh" di kartu (default ON). OFF = deteksi diabaikan.
Mode debug: log skor merah dan skor template tiap frame.

Belum diketahui: apakah game memblokir lemparan saat tas penuh, dan apakah
label "Penuh" berkedip. Tidak mengubah perilaku di atas.

## Lempar umpan (CASTING)

Saat melempar umpan ada bar tenaga kecil di samping karakter. Bar harus
PENUH supaya lemparan jauh.

Ciri state CASTING: tombol kanan bawah berubah oranye dengan teks "Lepas!",
dan muncul bar vertikal kecil (kapsul berborder krem, isi kuning/oranye
naik dari bawah) di sebelah kanan karakter.

Alur (default `cast_mode = HOLD`):
1. IDLE: DOWN di tombol Mancing (tahan).
2. CASTING: pantau fill ratio bar tenaga.
3. UP (lepas) sesuai aturan release di bawah. State jadi WAITING.

`cast_mode = TAP_TAP` (tap Mancing, lalu tap "Lepas!") disediakan sebagai
opsi. Belum dikonfirmasi game pakai yang mana, jadi tes dua-duanya di
tahap tes input dan jadikan setting.

Deteksi bar:
- ROI dari kalibrasi, di sekitar karakter (karakter diam saat AFK).
- fill ratio = tinggi piksel isi kuning/oranye / tinggi dalam kapsul (0..1).

Aturan release ("delay dikit di bawah batas"):
- Parameter: `cast_threshold` (default 0.92) dan `cast_release_delay_ms`
  (default 60), keduanya bisa diatur di settings.
- Saat fill ratio >= `cast_threshold`, tunggu `cast_release_delay_ms`, lalu
  UP. Tujuannya mengompensasi latensi capture -> deteksi -> input supaya
  lepasnya jatuh tepat saat bar penuh, bukan terlalu cepat atau telat.
- Mode adaptif (opsional, default aktif): estimasi kecepatan isi bar
  (ratio/detik) dari frame, hitung waktu sampai penuh, lalu UP di
  waktu_penuh dikurangi latensi total rata-rata. Kalau estimasi tidak stabil,
  fallback ke threshold + delay di atas.
- Kalau fill ratio >= 0.99, UP langsung (tanpa delay).
- Jangan UP sebelum threshold, kecuali timeout hold maksimum
  (`cast_max_hold_ms`, default 4000): UP paksa, catat sebagai gagal, lanjut.
- Belum diketahui apakah bar naik sekali lalu berhenti atau bolak-balik
  (naik-turun). Kalau bolak-balik, UP hanya saat bar sedang naik dan
  mendekati penuh. Log fill ratio per frame supaya ini terlihat.
- Log tiap cast: fill ratio per frame, waktu UP, ratio saat UP, latensi.

## Mode boss (battle)

> Status implementasi: belum dikerjakan. Detector saat ini membaca satu bar
> dari ROI kalibrasi (`barTrack`) dan belum menangani bar dinamis, caption
> event, maupun kontrol terbalik. Fitur "Boss" di overlay saat ini mengatur
> deteksi/auto-tap Big Bite (tombol ikan besar oranye), bukan battle boss.

Sumber: `docs/ref/boss-events.png` (frame kunci) dan video referensi.
Kadang minigame berupa battle boss (contoh: "Hiu Bayangan", rarity Secret).
Tidak ada state baru, tetap MINIGAME, tapi bar berubah-ubah sehingga
Detector dan Controller harus adaptif.

Tanda mode boss: teks "Tali NN%" di bawah bar, caption besar di bawahnya,
dan bubble ucapan boss di kiri bar.

Event yang terlihat (caption muncul di bawah bar):

| Caption | Efek |
|---|---|
| Melar! | bar jadi lebih tinggi (memanjang ke atas) |
| Geser! | bar bergeser horizontal; kotak putus-putus = posisi tujuan |
| Pindah! | muncul bar kedua di kiri; bar aktif (berisi ikan + kotak hijau) pindah ke bar itu, bar lain kosong |
| Balik! | bar/lane kembali ke posisi awal |
| Terbalik! | KONTROL TERBALIK: sublabel tombol Tarik jadi "tahan biar turun", tahan = kotak turun, lepas = naik. Bubble "Tahan turun - Lepas naik". Berakhir di caption "Normal lagi" |
| Tipuan! | BELUM JELAS dari video (ada penanda segitiga di sisi bar, Tali turun ke 98%) |
| Aku dulu!, Ikuti, Siap!, Melaju! | fase gerak boss; efek persisnya belum diketahui, anggap kecepatan ikan bisa berubah mendadak |

Konsekuensi untuk bot:
1. Jangan hardcode ROI bar. Tiap frame cari semua bar (persegi panjang
   bulat berborder krem, isi cyan). Bar aktif = yang berisi siluet ikan.
   Hitung posisi kotak dan ikan RELATIF terhadap batas dalam bar aktif
   (0..1), bukan piksel absolut.
2. Controller bekerja di koordinat relatif 0..1, jadi tinggi bar yang
   berubah tidak masalah. Saat transisi (Melar/Geser/Pindah, ±0.3-0.5 dtk)
   jangan ubah keputusan secara drastis: pertahankan status terakhir atau
   pakai histeresis lebih besar.
3. Deteksi kontrol terbalik lewat sublabel tombol Tarik ("tahan biar naik"
   vs "tahan biar turun"): template match di ROI sublabel
   (teks terlihat kekuningan saat terbalik). Saat terbalik, inversi output
   controller (hold <-> release). Fallback: caption "Terbalik!"/"Normal lagi".
4. Kecepatan ikan bisa berubah mendadak: lookahead dan deadzone adaptif.
5. Log tiap event (waktu, caption, state, keputusan) untuk tuning.

Catatan: video referensi adalah rekaman postingan, resolusi game-nya kecil.
Hanya valid untuk memahami mekanik, bukan kalibrasi piksel. Kalibrasi
tetap pakai screenshot/rekaman langsung dari HP.

## Tahapan kerja

Berhenti dan minta verifikasi di tiap tahap.

1. Backend input + tes tap/tahan (Shizuku dan root).
2. Capture + preview deteksi state dan bar.
3. Controller (hold/release).
4. State machine penuh + anti-stuck.
5. UI (overlay, kalibrasi, settings).

## Info device (isi sebelum mulai)

- Model / OS: `____`
- Resolusi (`wm size`) / density (`wm density`): `____`
- Package name game: `____`
- Versi Shizuku / KernelSU Next: `____`
- Touchscreen (dari `getevent -p`): `/dev/input/event4`, name "fts_ts",
  INPUT_PROP_DIRECT. Axis multitouch tipe B:
  - ABS_MT_SLOT (0x2f) max 9
  - ABS_MT_TOUCH_MAJOR (0x30) max 255
  - ABS_MT_POSITION_X (0x35) 0..719
  - ABS_MT_POSITION_Y (0x36) 0..1599
  - ABS_MT_TRACKING_ID (0x39) max 65535
  - tidak ada ABS_MT_PRESSURE; BTN_TOUCH (0x14a) ada
  Panel portrait 720x1600. Game berjalan landscape (screenshot 1600x720),
  jadi koordinat layar WAJIB dikonversi ke koordinat panel sesuai rotasi.
- Device yang HARUS diabaikan: `/dev/input/event5` ("fts_ts,pen",
  stylus), event0-3 dan event6 (tombol/headset/nav).
