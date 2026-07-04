# Clipping Tools

An Android app that turns long-form video (podcasts, tech talks, streams) into
ready-to-post YouTube Shorts / TikToks — fully on-device:

1. **Pick a long video** from your device (e.g. your own upload exported from
   YouTube Studio).
2. **Automatic viral-moment detection** — the audio track is decoded once and
   scored on energy, sudden spikes (reactions/laughter), speech pace, and hook
   words from the transcript; the best non-overlapping 15–55 s windows win.
3. **On-device transcription** — Vosk (offline, word-level timestamps). The
   small English model (~40 MB) is downloaded once on first run.
4. **Review & preview** — ranked clip list with scores, reasons, and a live
   9:16 preview with captions.
5. **Export** — Media3 Transformer renders 1080×1920 H.264 with center-crop
   and burned-in animated captions (Bold Pop / Karaoke / Neon styles), saved
   to `Movies/Clipping Tools`.

> Note: the app works on video files you already have. Downloading other
> people's YouTube videos violates YouTube's Terms of Service, so no
> downloader is built in — export your own content from YouTube Studio.

## Requirements

- Android 10 (API 29) or newer
- Internet only for the one-time speech-model download

## Building

```sh
./gradlew assembleDebug          # build the APK
./gradlew testDebugUnitTest      # run unit tests
```

The debug APK lands in `app/build/outputs/apk/debug/app-debug.apk`.
CI builds and tests every push (see `.github/workflows/android.yml`); the APK
is attached to each run as the `app-debug-apk` artifact.
