<div align="center">

# ResoSwitch

**Hybrid per-app custom resolution & native downscale/upscale manager for rooted Android (Android 12–17)**

Built with **Kotlin** & **Jetpack Compose (Material 3)** — optimized for **KernelSU**, and compatible with **Magisk** & **APatch**.

[![Latest Release](https://img.shields.io/github/v/release/WeRavens/ResoSwitch?style=for-the-badge&color=FF5416)](https://github.com/WeRavens/ResoSwitch/releases/latest)
[![Android](https://img.shields.io/badge/Android-12--17-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/WeRavens/ResoSwitch/releases/latest)
[![Root](https://img.shields.io/badge/Root-KernelSU%20%7C%20Magisk%20%7C%20APatch-141413?style=for-the-badge)](https://github.com/WeRavens/ResoSwitch)
[![Stack](https://img.shields.io/badge/Kotlin-Jetpack%20Compose%20M3-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://github.com/WeRavens/ResoSwitch)

**[⬇ Download Latest APK (Releases)](https://github.com/WeRavens/ResoSwitch/releases/latest)**

</div>

---

## Why ResoSwitch?

Changing global display resolution with `wm size` shrinks your status bar, keyboard, and SystemUI — and often causes screen flicker when switching apps. **ResoSwitch** combines **AOSP native per-app scaling** (`am compat` + `game_overlay`) with an optional **smart dynamic display watcher** (`wm size` + `wm density`), giving you full control over performance and visual sharpness per app with built-in safety nets.

## Key Features

### 1. Native Per-App Downscale & Upscale (`am compat` + `game_overlay`)
- **Truly per-app**: SystemUI, status bar, and keyboard remain crisp at native resolution with zero flicker when switching apps.
- **Downscale (Android 12–17):** Render scale **30% – 90%** (5% steps), with automatic fallback to official AOSP numeric change IDs (`DOWNSCALED` / `DOWNSCALE_30..90`).
- **Upscale (Android 14–17):** Pure per-app supersampling **111% – 333%** via **`DOWNSCALED_INVERSE`** (quick presets: `111%`, `118%`, `125%`, `133%`, `143%`, `154%`, `167%`, `200%`, with a GPU load warning for ≥ 167%).
- **Game Overlay (`device_config put game_overlay` / `cmd game`)** with target FPS options (`Default`, `30`, `45`, `60`, `90`, `120`) in Downscale mode.
- Optional **auto force-stop** so changes apply immediately the next time you open the app.

### 2. Dynamic Display Override (`wm size` + `wm density`)
- Set custom **`WxH`** resolution (downscale or supersample) + **auto/manual DPI** per app.
- Preserves native aspect ratio (with even-number rounding) and syncs with physical display orientation to prevent stretching.
- **Automatic Watcher** with two detection modes:
  - **Root Monitor (`dumpsys`)** — default, requires no Accessibility permission, and automatically pauses polling when the screen turns off to save battery.
  - **Accessibility Service** — event-driven (`TYPE_WINDOW_STATE_CHANGED`), 1-tap enable via root without reading screen content.
- Ignores temporary overlays (keyboard/IME, SystemUI, permission dialogs) while an override is active to prevent flicker.

### 3. Safety Nets & Utilities
- **10-Second Safe Test**: Automatic countdown that reverts to native resolution if not confirmed.
- **Auto-Reset** on screen off and on boot.
- **2 Quick Settings Tiles**: `ResoSwitch Watcher` (toggle) and `Reset Resolution` (1-tap emergency reset).
- **Quick-Control Notification**: `Reset Resolution` and `Stop` actions.
- **Android 17 / KernelSU Diagnostics**: Checks root access, `wm`, `am compat` (`DOWNSCALED` & `DOWNSCALED_INVERSE`), `cmd game`, and `dumpsys` detection.
- **JSON Backup & Restore** for all app profiles and settings.
- **Real-Time Root Command Log** (last 100 entries) with exit code, stdout/stderr, and quick copy.

## Compatibility Matrix

| Feature | Android 12–13 | Android 14–17 | Root Solutions |
| :--- | :---: | :---: | :--- |
| Native Per-App Downscale (`30%–90%`) | ✅ | ✅ | KernelSU / Magisk / APatch |
| Native Per-App Upscale (`111%–333%`) | — | ✅ (`DOWNSCALED_INVERSE`) | KernelSU / Magisk / APatch |
| Game Overlay FPS Target | ✅ | ✅ | KernelSU / Magisk / APatch |
| Dynamic Display Override (`wm size`/`density`) | ✅ | ✅ | KernelSU / Magisk / APatch |
| Safe 10s Test & Emergency QS Tile | ✅ | ✅ | KernelSU / Magisk / APatch |

## Quick Start (KernelSU / Magisk / APatch)

1. Download and install **`ResoSwitch-v1.1.0-release.apk`** (~2.7 MB, signed & R8 minified) from **[Releases](https://github.com/WeRavens/ResoSwitch/releases/latest)**.
   *(If upgrading from `v1.0.0-debug.apk`: export your JSON profile backup first, uninstall the debug build, then install the release build. From `v1.1.0` onward, the release signing key is persisted in CI for seamless in-place updates.)*
2. Grant Superuser permission to **ResoSwitch** in your root manager (**KernelSU Manager** → **Superuser** → toggle **ResoSwitch**).
3. Open **ResoSwitch** and tap **Recheck Root** (`Cek Ulang Root`).
4. Go to the **Log** tab → tap **Run Diagnostics** (`Jalankan Diagnostik`) to verify `wm`, `am compat`, `cmd game`, and `dumpsys`.
5. Open the **Apps** tab and pick any game or app:
   - Choose **Native** → **Downscale (30–90%)** for performance, or **Upscale (111–333%)** for per-app sharpness without flicker.
   - Choose **Dynamic** for custom `WxH` / supersample + custom DPI (then enable **Dynamic Display Watcher** on the **Home** tab).
6. *(Optional)* Add the **ResoSwitch Watcher** and **Reset Resolution** Quick Settings Tiles for instant emergency access.

## Security & Stability Notes

- All package name inputs are strictly validated with regex before execution in a root shell.
- Resolution values are bounded to safe ranges (`320..4320 × 320..7680`, DPI `120..960`).
- `MainActivity` handles `density|screenSize|smallestScreenSize|screenLayout|orientation|uiMode` configuration changes so the 10-second safe test countdown dialog stays stable during resolution tests.

## Build from Source

Prerequisites: **JDK 17** and **Android SDK** (`compileSdk 36`, `buildTools 35.0.0`).

```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

Outputs:
- Release APK (signed, R8 minified): `app/build/outputs/apk/release/app-release.apk`
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`

## License

Free to use and modify for personal and development purposes.

---

<details>
<summary>🇮🇩 <strong>Panduan Bahasa Indonesia</strong></summary>

**ResoSwitch** adalah aplikasi Android native (Kotlin + Jetpack Compose Material 3) untuk mengatur **resolusi custom per-aplikasi secara Hybrid** pada perangkat Android yang sudah di-root (**dioptimalkan untuk Android 12–17 & KernelSU**, kompatibel dengan **Magisk / APatch**).

### Fitur Singkat
- **Native Per-App Downscale (30%–90%)** untuk Android 12–17 dan **Upscale (111%–333%)** via `DOWNSCALED_INVERSE` untuk Android 14–17 tanpa kedip pada SystemUI/keyboard.
- **Game Overlay** dengan target FPS (`Default`, `30`, `45`, `60`, `90`, `120`) pada mode Downscale.
- **Dynamic Display Override (`wm size` + `wm density`)** dengan Watcher otomatis (**Root Monitor `dumpsys`** hemat baterai atau **Accessibility Service** 1-tap).
- **Uji 10 Detik Aman**, Auto-Reset saat layar mati & boot, **2 Quick Settings Tiles**, **Diagnostik A17 / KernelSU**, **Backup & Restore JSON**, dan **Log Perintah Root** real-time.

### Cara Pakai Cepat
1. Unduh & pasang **`ResoSwitch-v1.1.0-release.apk`** (~2,7 MB) dari halaman **Releases**.
   *(Jika sebelumnya memakai `v1.0.0-debug.apk`, ekspor backup JSON, uninstall versi debug, lalu instal versi release.)*
2. Berikan izin Superuser di **KernelSU Manager** / **Magisk** / **APatch**.
3. Buka **ResoSwitch** → tekan **Cek Ulang Root** → jalankan **Diagnostik** di tab **Log**.
4. Pilih aplikasi di tab **Aplikasi**, atur mode **Native** atau **Dynamic**.
5. *(Opsional)* Tambahkan Quick Settings Tile **ResoSwitch Watcher** dan **Reset Resolusi**.

</details>