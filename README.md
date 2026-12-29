<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="assets/banner-dark.png">
  <source media="(prefers-color-scheme: light)" srcset="assets/banner-light.png">
  <img alt="B-assistant — Plan B for instant Google Lens screen search on Android 11+" src="assets/banner-dark.png" width="100%">
</picture>

<br>

**English** · [Русский](README.ru.md) · [Technical Docs](docs/TECHNICAL.md)

<br>

[![Latest Release](https://img.shields.io/github/v/release/MarkSavelij/B-assistant?style=flat-square&color=FEB10C&label=Release)](https://github.com/MarkSavelij/B-assistant/releases/latest)
[![Build](https://img.shields.io/github/actions/workflow/status/MarkSavelij/B-assistant/build.yml?branch=main&style=flat-square&label=Build)](https://github.com/MarkSavelij/B-assistant/actions/workflows/build.yml)
![Android 11+](https://img.shields.io/badge/Android-11%2B%20(API%2030%2B)-0EBC5F?style=flat-square&logo=android&logoColor=white)
![APK Size](https://img.shields.io/badge/APK%20Size-~48%20KB-3186FF?style=flat-square)
![Dependencies](https://img.shields.io/badge/Dependencies-0-00A9BB?style=flat-square)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0--only-FC413D?style=flat-square)](LICENSE)

<br>

[Demo](#-demo) · [Why B-assistant?](#-why-b-assistant) · [Installation](#-installation) · [Performance](#-performance) · [Privacy](#-privacy--permissions) · [FAQ](#-faq)

</div>

---

## 💡 What is B-assistant?

Google recently pulled the plug on classic **Google Assistant** (and its quick *"Search screen"* / *"Translate screen"* workflow) — leaving millions of Android users stuck with Gemini, regional blocks, or older devices without **Circle to Search**.

**B-assistant** is your **Plan B** — and a play on **B**ack to Assistant.

It registers as a native Android digital assistant (`VoiceInteractionService`) and does **one thing obsessively well**: trigger your normal assistant gesture (long-press Home, corner swipe, or power button) → Android captures a full-resolution screenshot natively → **Google Lens** opens in **~200 ms**, ready to identify objects, copy text, or translate anything on your screen.

No root. No `AccessibilityService`. No `MediaProjection` popups. No ads, no background bloat, and **zero external dependencies** — the entire release APK is **~48 KB**.

---

## 🎬 Demo

<div align="center">

<img src="assets/demo.gif" alt="B-assistant live demo: instant Google Lens visual search and on-screen translation" width="290">

*Recorded on a real **Samsung Galaxy Note10 Lite** (Exynos 9810, Android 13) — instant launch into Google Lens visual search + live on-screen translation.*

</div>

<br>

<table align="center">
  <tr>
    <td align="center" width="33%">
      <img src="assets/shot-setup.png" alt="Default digital assistant settings" width="230"><br>
      <sub><b>1. One-time setup</b><br>Select <b>B-assistant</b> as default assistant and keep screen capture enabled.</sub>
    </td>
    <td align="center" width="33%">
      <img src="assets/shot-lens.png" alt="Instant Google Lens visual search" width="230"><br>
      <sub><b>2. Instant Visual Search</b><br>Trigger the assistant gesture — Google Lens identifies objects & text in ~200 ms.</sub>
    </td>
    <td align="center" width="33%">
      <img src="assets/shot-translate.png" alt="Live on-screen translation in Google Lens" width="230"><br>
      <sub><b>3. Live Screen Translation</b><br>Tap Translate to overlay translations directly over images, apps, or manuals.</sub>
    </td>
  </tr>
</table>

---

## ⚡ Why B-assistant?

| Feature | **B-assistant** | Accessibility-based launchers | Root / Xposed modules | Official Circle to Search |
|---|:---:|:---:|:---:|:---:|
| **No Root required** | ✅ | ✅ | ❌ | ✅ |
| **No `AccessibilityService`** | ✅ | ❌ | ✅ | ✅ |
| **No `WRITE_SECURE_SETTINGS` / Shizuku** | ✅ | Sometimes | ❌ | ✅ |
| **Works on any Android 11+ device / ROM** | ✅ | ✅ | ✅ | ❌ (Flagships only) |
| **Works without Gemini / in any region** | ✅ | ✅ | ✅ | ❌ |
| **Lossless full-res capture** | ✅ (32-bit PNG) | Varies | ✅ | ✅ |
| **Release APK size** | **~48 KB** | 2–15 MB | Varies | System app |
| **Network (`INTERNET`) permission** | **None** | Often | None | Yes |

### Key Highlights

- **Native Android `VoiceInteractionService`** — receives the system screenshot directly from Android in **~1–20 ms** without Accessibility overhead, battery drain, or screen-recording confirmation dialogs.
- **Parallel launch pipeline** — fires `Intent.ACTION_SEND` directly to Google Lens with **zero transition animation** while a custom streaming PNG encoder (`FastPngEncoder`) compresses the full-resolution screenshot in parallel on an `URGENT_DISPLAY` thread.
- **Works everywhere** — portrait and landscape, gesture navigation and 3-button navigation, custom launchers, or even via tapping the app icon directly.
- **Guided zero-UI setup** — no settings screen clutter. Open the app once and it jumps straight to any missing system toggle.

---

## 🚀 Installation

### Requirements

- **Android 11 (API 30)** or newer
- The official **Google** app (`com.google.android.googlequicksearchbox`) installed and enabled

### 2-Step Setup

1. **Download & install** the latest `B-assistant-*.apk` from [**GitHub Releases**](https://github.com/MarkSavelij/B-assistant/releases/latest).
2. **Open B-assistant once** — it automatically opens Android's **Default digital assistant app** settings:
   - Select **B-assistant** as your default digital assistant.
   - Make sure **Use screenshot** *(on Samsung One UI: **Analyze on-screen images**)* is enabled.

That's it! Now trigger your system assistant gesture (long-press the Home button / swipe up from a bottom corner / hold Power, depending on your device) from any app — **Google Lens** opens immediately.

> [!TIP]
> You can also tap the **B-assistant** launcher icon (or bind it to a hardware button / Quick Settings tile / gesture app) — it invokes the same native screenshot session!

---

## 📊 Performance

Measured on a **Samsung Galaxy Note10 Lite** (Exynos 9810, Android 13, `1080×2400`):

| Stage | Time / Size |
|---|---:|
| System screenshot delivery (`onHandleScreenshot`) | **~1–20 ms** |
| Lossless 32-bit RGBA PNG encode (`FastPngEncoder`, zlib L1) | **~40–80 ms** (`~70–410 KB`) |
| Total B-assistant work *(finishes before Lens reads the file)* | **~73–125 ms** |
| **End-to-end to `LensActivity` displayed (warm)** | **~181–303 ms** |

Because encoding runs **in parallel** while Google Lens starts up, `FastPngEncoder` finishes *before* Lens even requests the image from `CaptureFileProvider` — making the handoff feel practically instantaneous.

> Want the full architecture diagram, codec benchmark comparison (Fast PNG vs BMP vs WebP vs JPEG), build instructions, and `measure.ps1` profiling guide? See **[docs/TECHNICAL.md](docs/TECHNICAL.md)**.

---

## 🔒 Privacy & Permissions

An assistant app handles your screen, so transparency matters:

- **Zero `INTERNET` permission** — B-assistant cannot send data over the network.
- **Zero `AccessibilityService`** — it never inspects app UI trees, passwords, or keystrokes in the background.
- **Strictly on-demand** — Android only passes a screenshot when *you* explicitly invoke the assistant gesture.
- **Local-only ephemeral cache** — the PNG is shared privately with `com.google.android.googlequicksearchbox` via a read-only `ContentProvider` and stale cache files are automatically deleted after 60 seconds.
- **Readable open-source builds** — ProGuard keeps `-dontobfuscate` enabled so anyone can inspect the compiled APK alongside the 9 tiny Java files in this repository.

---

## ❓ FAQ

<details>
<summary><b>Why does it say "Cannot capture a protected screen"?</b></summary>
<br>
Banking apps, password managers, DRM video players, and browser incognito tabs set Android's <code>FLAG_SECURE</code> flag, which instructs the OS to withhold screenshots from all digital assistants. This is an Android security guarantee and cannot be bypassed without root.
</details>

<details>
<summary><b>B-assistant doesn't show up in Digital Assistant settings, or the gesture still opens Google/Gemini</b></summary>
<br>
<ul>
  <li>Open <b>Settings → Apps → Default apps → Digital assistant app</b> and pick <b>B-assistant</b>.</li>
  <li>On <b>Samsung One UI</b>, make sure <b>Analyze on-screen images</b> (Анализ изображений на экране) is turned ON inside Digital assistant settings, and check <b>Settings → Advanced features → Side button</b> if you want to trigger it via the power button.</li>
  <li>On <b>Xiaomi (MIUI / HyperOS)</b>, disable battery restrictions / enable Autostart for B-assistant if the system unbinds the assistant service after clearing recents.</li>
</ul>
</details>

<details>
<summary><b>Does B-assistant work without the Google app?</b></summary>
<br>
No — B-assistant is an ultra-lightweight bridge that hands your screen directly to Google Lens, which lives inside the official <b>Google</b> app (<code>com.google.android.googlequicksearchbox</code>). If the Google app is disabled or missing, B-assistant automatically guides you to enable or install it.
</details>

<details>
<summary><b>How do I build B-assistant from source?</b></summary>
<br>
Clone the repository with JDK 21 and Android SDK installed, then run:
<pre><code>./gradlew assembleDebug</code></pre>
See <a href="docs/TECHNICAL.md#building-from-source">docs/TECHNICAL.md</a> for release signing, Windows helper scripts (<code>build-apk.ps1</code>), and latency benchmarking (<code>measure.ps1</code>).
</details>

---

## 🙏 Credits & License

Originally based on [chenxiaolong/CTSLauncher](https://github.com/chenxiaolong/CTSLauncher), using the screenshot-to-Lens `ACTION_SEND` handoff approach popularized by [AKS-Labs/CircleToSearch](https://github.com/AKS-Labs/CircleToSearch).

Licensed under **GPL-3.0-only**. See [LICENSE](LICENSE) for full details.
