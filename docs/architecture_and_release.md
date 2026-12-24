# Melody Architecture, Commit Updates & Release APK Guide

## Folder Structure
- `app/src/main/java/com/example/`
  - `MainActivity.kt` — App Check init, auth gate, navigation shell, persistent mini-player
  - `auth/AuthHelper.kt` — Jetpack Credential Manager Google Sign-In & `NonCancellable` sign-out
  - `audio/`
    - `MelodyAudioEngine.kt` — `MediaPlayer` playback + real non-destructive DSP (`LoudnessEnhancer`, `Equalizer`, `BassBoost`), SHA-256 & duration ingestion
    - `AudioSynthesizer.kt` — On-device PCM `.wav` synthesizer for curated Ethiopian pentatonic & global previews
    - `AudioRecorderHelper.kt` — `MediaRecorder` AAC capture for live transcription
  - `data/`
    - `AppCheckHelper.kt` — Firebase App Check debug/release wiring
    - `Models.kt` — `@Keep`/`@IgnoreExtraProperties` Firestore models, LRC parser, catalog
    - `MelodyRepository.kt` — Named-database Cloud Firestore repository
    - `AiLyricsService.kt` — Firebase AI Logic (`gemini-4-hydrogen` + `gemini-3.5-flash-lite` failover) for Amharic/English lyrics & audio transcription
    - `NetworkMonitor.kt` — Real `ConnectivityManager` metered/Wi-Fi detection
  - `ui/`
    - `MelodyViewModel.kt` — Auth-scoped MVVM ViewModel
    - `components/CommonComponents.kt` — Brand mark, cover art, mini-player, waveform visualizer, synced lyrics panel, auth screen
    - `screens/` — Home, Search, Library, Creator Studio, AI Studio, Now Playing Sheet, Update Manager Dialog
- `assets/branding/melody_logo.svg` — Vector master logo
- `scripts/generate_melody_logo.py` — Autonomous logo & Android mipmap export script
- `docs/schema.sql` — Reference PostgreSQL relational migration schema
- `firestore.rules` & `firestore.test.js` — Zero-trust Firestore security rules & emulator unit tests

## Backend / Worker Reference Blueprint
- `POST /v1/auth/session` — Verify Google ID token & upsert user
- `POST /v1/tracks/upload` — Upload raw master to S3/R2 -> enqueue FFmpeg worker
- Worker pipeline: preserve untouched `original`, normalize `-14 LUFS` EBU R128 + gentle clarity EQ -> `enhanced`, transcode `hls_128`/`hls_320`, compute SHA-256
- `POST /v1/ai/lyrics` & `POST /v1/ai/transcribe` — Amharic Ge'ez / Romanized / English songwriting + LRC cue alignment (implemented natively via Firebase AI Logic on Android)
- `GET /v1/releases/manifest?channel=stable` — Commit-gated `release_manifest.json` with `commit_sha`, `bsdiff` patch URL, and SHA-256 checksum

## Building a Signed Release APK
1. Generate an upload keystore:
   `keytool -genkey -v -keystore my-upload-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload`
2. Export `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` in your CI/CD secrets.
3. Gate release publishing on CI passing `./gradlew :app:testDebugUnitTest :app:assembleRelease`.
4. Run `bsdiff old.apk new.apk patch.bsdiff` to emit compact mobile-data patches alongside `release_manifest.json`.
5. Note: Melody uses Firebase AI Logic (`Firebase.ai`) and App Check — no `GEMINI_API_KEY` is required in the APK.
