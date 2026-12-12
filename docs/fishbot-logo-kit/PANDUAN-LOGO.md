# Panduan logo FishBot

**Ide:** ikan di dalam bingkai deteksi, artinya bot yang "melihat" layar game. Lengan bingkai dan sudut membulat mengikuti gaya UI app.

## Warna
| Nama | HEX | RGB | Pemakaian |
|---|---|---|---|
| Cokelat | #4A3524 | 74, 53, 36 | Bingkai, teks "Fish" |
| Hijau | #47A851 | 71, 168, 81 | Ikan, teks "Bot" |
| Krem | #FFF4DF | 255, 244, 223 | Latar terang, versi putih di latar gelap |
| Biru air | #2A87B2 (gradasi #2F94C0 -> #2379A3) | 42, 135, 178 | Latar ikon app |

CMYK dan Pantone belum ditentukan. Ambil dari pencetak sebelum cetak.

## File
- `svg/fishbot-symbol.svg`, `fishbot-symbol-small.svg` (ukuran kecil, bingkai lebih tebal)
- `svg/fishbot-horizontal.svg`, `fishbot-stacked.svg` (teks sudah berupa outline, font Poppins Bold, lisensi OFL)
- Satu warna: `*-black.svg`, `*-white.svg`, `*-mono-4a3524.svg`
- Ikon: `svg/fishbot-app-icon.svg`, `ic_launcher_foreground.svg` + `ic_launcher_background.svg` (adaptive icon Android, 108 dp)
- `png/`: icon-512, icon-192, icon-48, favicon-16/32, favicon.ico, apple-touch-icon, maskable-512

## Aturan pakai
- **Ruang kosong:** minimal sama dengan panjang satu lengan bingkai (sekitar 1/4 lebar simbol) di semua sisi.
- **Ukuran minimum:** simbol 24 px (di bawahnya pakai `symbol-small`), lockup horizontal minimal lebar 96 px.
- **Latar yang boleh:** krem, putih, biru air (versi putih), cokelat tua (versi putih), foto polos dengan kontras cukup.
- **Jangan:** meregangkan atau memiringkan, mengganti warna di luar palet, menambah bayangan atau gradasi pada simbol, menaruh di latar ramai, memisahkan ikan dari bingkai, mengganti font wordmark.

## Catatan
- Pratinjau PNG dibuat dari geometri yang sama dengan SVG, bukan render SVG langsung.
- Ikon launcher: ikan dan bingkai krem di atas biru air. Bagian foreground adaptive icon sengaja kecil agar tidak terpotong mask.
- Belum dicek ketersediaan merek dagang. Lakukan pencarian merek sebelum dipakai resmi.
