# Third-party notices

FishBot memakai pustaka pihak ketiga berikut untuk fitur ADB lokal.

## libadb-android

- Artifact: `com.github.MuntashirAkon:libadb-android:3.1.1`
- Lisensi: dual `GPL-3.0-or-later OR Apache-2.0`
- Pilihan FishBot: **Apache-2.0** (sesuai syarat lisensi ganda proyek).
- Sumber: https://github.com/MuntashirAkon/libadb-android

## sun-security-android

- Artifact: `com.github.MuntashirAkon:sun-security-android:1.1`
- Lisensi: `GPL-2.0` dengan **Classpath Exception**.
- Dipakai untuk membuat sertifikat X.509 kunci ADB.
- Sumber: https://github.com/MuntashirAkon/sun-security-android

## spake2-java

- Dipakai secara transitif oleh libadb-android.
- Lisensi: `LGPL-3.0`.
- Sumber: https://github.com/MuntashirAkon/spake2-java

## BouncyCastle

- Dipakai secara transitif oleh libadb-android.
- Lisensi: MIT-style Bouncy Castle License.
- Sumber: https://www.bouncycastle.org/licence.html

## HiddenApiBypass

- Artifact: `org.lsposed.hiddenapibypass:hiddenapibypass:6.1`
- Lisensi: Apache-2.0.
- Sumber: https://github.com/LSPosed/AndroidHiddenApiBypass

## Shizuku-Next (reference implementation)

- Repository yang dipelajari untuk urutan ADB `CNXN`, `STLS`, `AUTH_SIGNATURE`, dan
  `AUTH_RSAPUBLICKEY`: https://github.com/rushiranpise/Shizuku-Next
- Lisensi repository: **Apache-2.0**.
- FishBot tidak menyalin source file Shizuku-Next. Urutan protokol dan perilaku
  approval diadaptasi ke wrapper `libadb-android` yang sudah dipakai FishBot.
