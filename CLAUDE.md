# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Repository Overview

Clipping Tools is an Android app (Kotlin, Jetpack Compose, single `:app` module) that turns long-form video into 9:16 Shorts with burned-in animated captions, entirely on-device. Package root: `com.clippingtools.app`.

## Build & Test

```sh
./gradlew assembleDebug          # build debug APK (app/build/outputs/apk/debug/)
./gradlew testDebugUnitTest      # JVM unit tests
./gradlew testDebugUnitTest --tests "com.clippingtools.app.HighlightDetectorTest"  # single test class
```

Requires an Android SDK (compileSdk 35, minSdk 29) and JDK 17. CI (`.github/workflows/android.yml`) runs tests + assembles the APK on every push and uploads it as the `app-debug-apk` artifact.

**Remote-session caveat:** in Claude Code cloud sessions, `dl.google.com` is blocked, so the Android SDK cannot be installed and `assembleDebug` cannot run locally — verify builds via the GitHub Actions workflow instead. Pure-Kotlin logic (`HighlightDetector`, `CaptionBuilder`, models) has no Android imports by design and can be tested locally by copying those files into a throwaway JVM-only Gradle project (Maven Central and plugins.gradle.org are reachable).

## Architecture

The app is a linear pipeline; each stage lives in its own package:

1. **`analysis/AudioDecoder`** — MediaExtractor/MediaCodec decode of the video's audio track to 16 kHz mono PCM, streamed to a sink. This single decode pass feeds *both* transcription and energy analysis (see `analysis/AnalysisPipeline`).
2. **`transcription/`** — Vosk offline ASR (`VoskTranscriber`) producing word-level timestamps (`WordStamp`). `VoskModelProvider` downloads/unzips the small English model to `filesDir/models` on first run.
3. **`analysis/HighlightDetector`** — scores the timeline (audio energy, onsets, speech rate, hook words) and picks top non-overlapping 15–55 s windows, snapping boundaries to pauses and word edges. **Pure Kotlin, no Android imports — keep it that way** so it stays JVM-unit-testable; same for `captions/CaptionBuilder` and `domain/` models.
4. **`captions/`** — `CaptionBuilder` groups words into short caption "pages" (≤4 words, break on pauses) and re-bases them to clip time (`forRange`); `CaptionRenderer` draws a caption state (active word highlighted) onto a transparent Bitmap; `CaptionStyle.PRESETS` defines the looks.
5. **`export/ShortsExporter`** — Media3 Transformer: `ClippingConfiguration` trims the clip, `Presentation.createForWidthAndHeight(1080, 1920, CROP)` center-crops, and `TimedCaptionOverlay` (a `BitmapOverlay`) burns in captions per frame timestamp. Output published via MediaStore to `Movies/Clipping Tools`. Transformer must run on the main looper; progress is polled with a Handler.
6. **UI** — `MainActivity` (SAF video picker) → `MainViewModel` (two StateFlows: `UiState` for the analyze flow, `ExportState` for per-clip export) → `ui/MainScreen.kt` (all screens switched on `UiState`) + `ui/ClipPreviewDialog` (ExoPlayer preview with `RESIZE_MODE_ZOOM` faking the 9:16 crop and Compose-rendered live captions).

## Conventions & Gotchas

- Timestamps are `Double` seconds on the *source video* timeline everywhere except inside export/preview, where captions are re-based to clip-relative time via `CaptionBuilder.forRange` — don't mix the two.
- Caption times deliberately extend past the last word (hold up to 0.8 s) to avoid flicker; tests encode this.
- Media3 `UnstableApi` opt-in is annotated at class level where needed; new Media3 usage will need the same.
- No YouTube downloading: the app only operates on files the user already has (ToS). Don't add a downloader.
- Dependency versions live in `gradle/libs.versions.toml`. Vosk (`com.alphacephei:vosk-android`) needs the JNA `@aar` dependency kept alongside it.
