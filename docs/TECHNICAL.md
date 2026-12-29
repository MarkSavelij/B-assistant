# Technical Documentation

Deep dive into how **B-assistant** achieves sub-300 ms, zero-dependency, lossless screen search on Android 11+ without `AccessibilityService`, `MediaProjection`, or root.

## Architecture Overview

B-assistant consists of 9 pure Android SDK Java classes (~48 KB minified release APK, zero external libraries, zero network permissions):

| Component | Role |
|---|---|
| `AssistantInteractionService` | `VoiceInteractionService` bound by Android when B-assistant is selected as the default digital assistant. Exposes `triggerAssist()` so tapping the launcher icon also triggers a system screenshot session. |
| `AssistantSessionService` | `VoiceInteractionSessionService` factory creating `AssistantSession` instances. |
| `AssistantSession` | `VoiceInteractionSession` with `setUiEnabled(false)` (zero window overhead). Receives the full-resolution system screenshot in `onHandleScreenshot(Bitmap)` and immediately dispatches it to `LensLauncher`. |
| `LensLauncher` | Dispatches `Intent.ACTION_SEND` (`image/png`) directly to Google Lens (`LensShareEntryPointActivity`) with zero transition animation, then encodes & publishes the PNG on an `URGENT_DISPLAY` worker thread in parallel. |
| `FastPngEncoder` | Custom streaming 32-bit RGBA PNG encoder using zlib `Deflater.BEST_SPEED` (level 1) with PNG filter `None`, batching 32 rows at a time directly into `IDAT` chunks. |
| `CaptureFileProvider` | Minimal read-only `ContentProvider` that parks Google Lens's `query()`/`openFile()` calls on a monitor lock (`READ_TIMEOUT_MS = 5000 ms`) until atomic rename completes. |
| `LaunchActivity` | `Theme.NoDisplay` entry point for the app icon and `ACTION_ASSIST`. Runs setup checks or calls `AssistantInteractionService.triggerAssist()`. |
| `SetupNavigator` | Inspects default assistant state, `assist_screenshot_enabled`, and Google app availability, opening the exact Android Settings or Play Store screen for any missing requirement. |
| `StubRecognitionService` | Minimal `RecognitionService` stub required by some OEM settings UIs (e.g., Samsung One UI, MIUI/HyperOS) to display a `VoiceInteractionService` in the Default Digital Assistant picker. |

## Parallel Launch Pipeline

The key latency optimization is **overlapping Google Lens startup with PNG encoding**:

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant OS as Android System
    participant Session as AssistantSession
    participant Launcher as LensLauncher
    participant Provider as CaptureFileProvider
    participant Encoder as FastPngEncoder (Worker)
    participant Lens as Google Lens

    User->>OS: Assistant gesture (or app icon)
    OS->>Session: onHandleScreenshot(Bitmap) (~1–20 ms)
    Session->>Launcher: launchWithBitmap(bitmap)
    Launcher->>Provider: markPending(file)
    Launcher->>Lens: ACTION_SEND (image/png, no animation)
    Launcher-->>Encoder: encodeAndPublish() [parallel, URGENT_DISPLAY]
    Note over Lens,Encoder: Google app boots while PNG encodes (~40–80 ms)
    Encoder->>Encoder: Stream 32-bit RGBA PNG (zlib L1) to .part
    Encoder->>Provider: atomic rename + markReady(file)
    Lens->>Provider: openFile(content://...capture.png)
    Provider-->>Lens: ParcelFileDescriptor (unblocked immediately)
    Lens-->>User: LensActivity displayed (~181–303 ms warm)
```

### Edge Cases Handled

- **Pre-`onShow` screenshot delivery:** On reused `VoiceInteractionSession` instances, Android can occasionally invoke `onHandleScreenshot(Bitmap)` slightly before `onShow()`. `AssistantSession` tracks `handledForCurrentSession` so the screenshot is still processed cleanly and `onShow()` immediately calls `hide()`.
- **Stale `null` screenshots & protected windows (`FLAG_SECURE`):** Cancelled prior requests can emit a stale `null` callback before `onShow()`, which is ignored while `!showing`. During an active session, a 150 ms grace period (`NULL_SCREENSHOT_GRACE_MS`) distinguishes genuine `FLAG_SECURE` / disabled-screenshot failures from transient callbacks.
- **Hardware bitmaps:** If Android delivers a `Bitmap.Config.HARDWARE` bitmap, `LensLauncher` copies it to software `ARGB_8888` on the worker thread and recycles the temporary copy in `finally`.
- **Direct Lens component with fallback:** `LensLauncher` targets `com.google.android.apps.search.lens.LensShareEntryPointActivity` inside `com.google.android.googlequicksearchbox` for fastest dispatch, and falls back to a package-scoped `ACTION_SEND` intent if Google ever renames the activity.
- **Cache hygiene:** Temporary `.part` files are deleted in `finally`, and captures older than 60 seconds (`STALE_CAPTURE_MS`) are pruned automatically after each launch.

## Performance & Benchmarks

Measured on **Samsung Galaxy Note10 Lite** (Exynos 9810, Android 13, `1080×2400`):

- System screenshot delivery (`onHandleScreenshot`): **~1–20 ms** (native `1080×2400 ARGB_8888`, and `2400×1080` in landscape)
- Lossless 32-bit PNG encode (`FastPngEncoder`, zlib level 1): **~40–80 ms** (`~70–410 KB`)
- Total B-assistant work: **~73–125 ms** (typically finishes before Google Lens opens the `ContentProvider` URI)
- End-to-end to `LensActivity` displayed (warm): **~181–303 ms**

### Codec Comparison (`1080×2400`, 5-run median)

Why a custom 150-line PNG encoder instead of `Bitmap.compress()`? Android's built-in PNG encoder uses heavier zlib compression and adaptive row filters (~300+ ms), while `WEBP_LOSSLESS` is even slower on mid-range CPUs:

| Codec | Lossless | Encode Time | File Size |
|---|---:|---:|---:|
| **Fast PNG (`FastPngEncoder`, RGBA, zlib L1)** | **Yes (32-bit)** | **~40–67 ms** | **~70–410 KB** |
| Uncompressed BMP (24-bit) | Yes (24-bit) | ~51 ms | ~7.6 MB |
| Android WebP Lossless (RGB565) | No (16-bit) | ~322–613 ms | ~430 KB |
| Android JPEG q95 (ARGB8888) | No | ~65 ms | ~251 KB |

## Building from Source

### Requirements

- **JDK 21**
- **Android SDK** (`compileSdk = 37`, `buildToolsVersion = "37.0.0"`, `minSdk = 30`) — Gradle downloads SDK components automatically if licenses are accepted (`sdkmanager --licenses`).

### Standard Gradle Build (Linux / macOS / Windows)

```bash
# Debug APK (signed with standard Android debug key)
./gradlew assembleDebug

# Release APK (minified & shrunk; unsigned unless signing config is provided)
./gradlew assembleRelease
```

### Windows Helper Script

If you keep a self-contained toolchain inside `cache/` (or have system `JAVA_HOME` and `ANDROID_HOME` configured):

```powershell
powershell -ExecutionPolicy Bypass -File .\build-apk.ps1
```

Outputs:
- `app/build/outputs/apk/release/B-assistant-1.0.0-release.apk` (or `-unsigned.apk` without signing config)
- `dist/B-assistant.apk` (when a signed release APK is produced)

### Release Signing

`app/build.gradle.kts` reads release signing credentials from environment variables first, falling back to a gitignored `keystore.properties` file in the project root:

| Environment Variable | `keystore.properties` Key | Description |
|---|---|---|
| `SIGNING_STORE_FILE` | `storeFile` | Path to `.jks` / `.keystore` (relative to repo root or absolute) |
| `SIGNING_STORE_PASSWORD` | `storePassword` | Keystore password |
| `SIGNING_KEY_ALIAS` | `keyAlias` | Key alias |
| `SIGNING_KEY_PASSWORD` | `keyPassword` | Key password |

Example local `keystore.properties` (never commit this file):

```properties
storeFile=/path/to/release.jks
storePassword=your-store-password
keyAlias=your-key-alias
keyPassword=your-key-password
```

For automated signed releases via `.github/workflows/release.yml`, add these four repository secrets in **GitHub Settings → Secrets and variables → Actions**:
- `SIGNING_KEYSTORE_BASE64` (base64-encoded `.jks` file)
- `SIGNING_STORE_PASSWORD`
- `SIGNING_KEY_ALIAS`
- `SIGNING_KEY_PASSWORD`

## Install, Benchmark & Debug

Install via ADB:

```bash
adb install -r app/build/outputs/apk/release/B-assistant-1.0.0-release.apk
```

Run the 5-iteration latency benchmark (measures `LaunchActivity` start → `LensActivity` Displayed):

```powershell
powershell -ExecutionPolicy Bypass -File .\measure.ps1 5
```

Inspect runtime logs:

```bash
adb logcat -s AssistantInteractionService:* AssistantSession:* LensLauncher:* CaptureFileProvider:* SetupNavigator:*
```

## Credits & License

Originally based on [chenxiaolong/CTSLauncher](https://github.com/chenxiaolong/CTSLauncher), using the screenshot-to-Lens `ACTION_SEND` handoff approach popularized by [AKS-Labs/CircleToSearch](https://github.com/AKS-Labs/CircleToSearch).

Licensed under **GPL-3.0-only**. See [LICENSE](../LICENSE).
