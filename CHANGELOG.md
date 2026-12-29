# Changelog

All notable changes to **B-assistant** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.0]

### Added
- Native Android `VoiceInteractionService` digital assistant integration (Android 11+ / API 30+) — receives full-resolution system screenshots directly in `onHandleScreenshot()` with no `AccessibilityService`, no root, and no `MediaProjection`.
- Parallel launch pipeline: dispatches `Intent.ACTION_SEND` directly to Google Lens (`LensShareEntryPointActivity`) with zero transition animation while encoding the screenshot in the background behind `CaptureFileProvider`.
- Custom `FastPngEncoder`: lossless 32-bit RGBA PNG streamed via zlib level 1 (`~40–80 ms`, `~70–410 KB` at `1080×2400`).
- Guided zero-UI setup (`SetupNavigator`): opening the app icon automatically checks default assistant status, "Use screenshot" toggle, and Google app availability, jumping straight to any missing system setting.
- English and Russian localization (`values/strings.xml`, `values-ru/strings.xml`).
- Custom adaptive & monochrome **Ba** launcher icon.
- Zero external runtime dependencies (~48 KB release APK).
