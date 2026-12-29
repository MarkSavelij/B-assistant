# Contributing to B-assistant

Contributions, bug reports, device compatibility reports, and translations are welcome!

## Design Philosophy

B-assistant intentionally stays:

- **Tiny & zero-dependency** — pure Android SDK Java, no AndroidX/Kotlin runtime bloat (~48 KB APK).
- **Minimal-permission & privacy-first** — no `AccessibilityService`, no root, no `MediaProjection`, no `INTERNET` permission.
- **Instant** — parallel Google Lens dispatch + lossless streaming PNG encoding (`FastPngEncoder`).

Please keep pull requests aligned with these principles.

## Building Locally

1. Install **JDK 21** and the **Android SDK** (API 37 / Build-Tools 37.0.0; Gradle downloads SDK components automatically if `$ANDROID_HOME` has accepted licenses).
2. Run:

```bash
./gradlew assembleDebug
```

See [docs/TECHNICAL.md](docs/TECHNICAL.md) for architecture details, release signing, benchmarking (`measure.ps1`), and `adb logcat` debugging.

## Adding Translations

String resources live in `app/src/main/res/values/strings.xml` (English) and `app/src/main/res/values-ru/strings.xml` (Russian). To add another language, copy `values/strings.xml` into `app/src/main/res/values-<lang>/strings.xml` and translate the entries.

## License

By contributing, you agree that your contributions will be licensed under **GPL-3.0-only** (see [LICENSE](LICENSE)). New source files should include the standard SPDX header:

```java
/*
 * SPDX-FileCopyrightText: 2026 B-assistant contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
```
