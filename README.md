# ResoSwitch

**ResoSwitch** adalah aplikasi Android native (Kotlin + Jetpack Compose Material 3) untuk mengatur **resolusi custom per-aplikasi secara Hybrid** pada perangkat Android yang sudah di-root (**dioptimalkan untuk Android 12–17 & KernelSU**, juga kompatibel dengan Magisk / APatch).

## Fitur Utama

### 1. Native Per-App Downscale & Upscale (`am compat` + `game_overlay`)
- Benar-benar **per-aplikasi**: SystemUI, bilah status, dan keyboard tetap tajam di resolusi asli tanpa kedip saat berpindah aplikasi.
- **Downscale (Android 12–17):** pilihan skala render **30% – 90%** (kelipatan 5%), dengan fallback otomatis ke numeric change ID resmi AOSP (`DOWNSCALED` / `DOWNSCALE_30..90`).
- **Upscale (Android 14–17):** pilihan supersampling murni per-aplikasi **111% – 333%** melalui **`DOWNSCALED_INVERSE`** (preset cepat 111%, 118%, 125%, 133%, 143%, 154%, 167%, 200% + peringatan beban GPU untuk ≥ 167%).
- Opsi **Game Overlay (`device_config put game_overlay` / `cmd game`)** lengkap dengan pilihan target FPS (`Default`, `30`, `45`, `60`, `90`, `120`) pada mode **Downscale**.
- Opsi force-stop otomatis agar perubahan langsung aktif saat aplikasi dibuka kembali.

### 2. Dynamic Display Override (`wm size` + `wm density`)
- Mengatur resolusi bebas **`WxH`** (downscale maupun supersample) + **DPI otomatis/manual** per aplikasi.
- Menjaga rasio aspek asli (dengan pembulatan genap) dan menyelaraskan orientasi dengan orientasi fisik layar agar gambar tidak tertarik.
- **Watcher otomatis** dengan dua metode deteksi:
  - **Root Monitor (`dumpsys`)** — default, tanpa izin Aksesibilitas, otomatis berhenti polling saat layar mati agar hemat baterai.
  - **Accessibility Service** — event-driven (`TYPE_WINDOW_STATE_CHANGED`), bisa diaktifkan 1-tap via root tanpa membaca isi layar.
- Mengabaikan overlay sementara (keyboard/IME, SystemUI, permission dialog) saat override aktif agar tidak berkedip.

### 3. Fitur Pengaman & Utilitas
- **Uji 10 Detik Aman**: countdown otomatis yang mengembalikan layar ke resolusi asli jika tidak dikonfirmasi.
- **Auto-Reset saat layar mati** dan **Auto-Reset saat Boot**.
- **2 Quick Settings Tiles**: `ResoSwitch Watcher` (toggle) dan `Reset Resolusi` (reset darurat 1-tap).
- **Notifikasi Kontrol Cepat**: tombol `Reset Resolusi` dan `Hentikan`.
- **Diagnostik A17 / KernelSU**: memeriksa akses root, `wm`, `am compat` (`DOWNSCALED` & `DOWNSCALED_INVERSE`), `cmd game`, dan deteksi `dumpsys`.
- **Backup & Restore JSON** seluruh profil aplikasi dan pengaturan.
- **Log Perintah Root** real-time (100 entri terakhir) lengkap dengan exit code, stdout/stderr, dan salin cepat.

## Panduan Cepat untuk KernelSU (Android 17)

1. Unduh dan pasang **`ResoSwitch-v1.1.0-release.apk`** (~2,7 MB, sudah bertanda tangan & R8 minified) dari halaman **Releases**.
   *(Jika sebelumnya memasang `v1.0.0-debug.apk`: ekspor profil JSON bila perlu, uninstall versi debug, lalu instal versi release. Mulai `v1.1.0` ke atas, kunci rilis tetap tersimpan di CI sehingga pembaruan berikutnya dapat langsung ditimpa.)*
2. Buka **KernelSU Manager** → tab **Superuser** → cari **ResoSwitch** → aktifkan izin Superuser.
3. Buka **ResoSwitch** → tekan **Cek Ulang Root**.
4. Masuk ke tab **Log** → tekan **Jalankan Diagnostik** untuk memastikan `wm`, `am compat`, `cmd game`, dan `dumpsys` berjalan baik di perangkatmu.
5. Buka tab **Aplikasi**, pilih game atau aplikasi:
   - Pilih **Native** → **Downscale (30–90%)** untuk performa atau **Upscale (111–333%)** untuk ketajaman per-aplikasi tanpa kedip.
   - Pilih **Dynamic** untuk resolusi `WxH` bebas / supersample + custom DPI (lalu aktifkan switch **Dynamic Display Watcher** di tab **Beranda**).
6. *(Opsional)* Tambahkan Quick Settings Tile **ResoSwitch Watcher** dan **Reset Resolusi** di panel notifikasi untuk akses darurat.

## Catatan Keamanan

- Semua input nama paket divalidasi ketat dengan regex sebelum dieksekusi di shell root.
- Resolusi dibatasi dalam rentang aman (`320..4320 × 320..7680`, DPI `120..960`).
- `MainActivity` menangani perubahan konfigurasi `density|screenSize|smallestScreenSize|screenLayout|orientation|uiMode` sehingga dialog countdown 10 detik tetap tampil stabil saat menguji resolusi baru.

## Cara Build dari Source

Prasyarat: **JDK 17** dan **Android SDK** (`compileSdk 36`, `buildTools 35.0.0`).

```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

Hasil build:
- Release APK (signed, R8 minified): `app/build/outputs/apk/release/app-release.apk`
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`

## Lisensi

Bebas digunakan dan dimodifikasi untuk kebutuhan pribadi maupun pengembangan.
