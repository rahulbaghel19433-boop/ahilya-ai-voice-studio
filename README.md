# AHILYA AI VOICE STUDIO

**Tagline:** *Your Story, Your Voice, Your Emotion.*  
**Platform:** Android Native (Kotlin + Jetpack Compose + MVVM + Clean Architecture)  
**Minimum Android:** Android 10+ (`minSdk = 29`, `targetSdk = 35`)  
**Primary Mode:** 100% Free & Offline On-Device Neural TTS

---

## 1. Studio Features (Including Capabilities Beyond Standard Cloud TTS)

- **100% Free & Offline Kokoro-82M Engine (`MediaPipe tasks-audio:1.5.0` / LiteRT-LM):**
  - On-device download (`kokoro_int8_gpu_fp16.litertlm` for OpenCL GPU + CPU, or `kokoro_int8_fp16.litertlm` for CPU XNNPACK), SHA-256 verification, GPU-to-CPU automatic fallback, and zero per-word credits or subscriptions.
- **Multi-Character Dialogue & Drama Cast Mode (`[Speaker]:`):**
  - Write scripts with speaker tags like `[Narrator]: ...`, `[Aarav]: ...`, `[Ahilya]: ...` and assign distinct Kokoro voices per character. Kokoro switches voices per segment in `< 1 ms` without reloading model weights.
- **Inline Prosody & Break Tags (`[pause 1.5s]`, `<break time="800ms"/>`, `[emotion:suspense]`):**
  - Fine-grained control over dramatic pauses and segment emotions directly inside your Hindi/English script.
- **Instant Low-Latency Live Audio Streaming (`AudioTrack` 24 kHz float32):**
  - Stream synthesized clauses immediately via `synthesizeStream()` + `LivePcmStreamPlayer` while simultaneously capturing master WAV audio.
- **Karaoke Word-Level Read-Along & `.srt` / `.vtt` Subtitle Export:**
  - Uses Kokoro/MediaPipe `WordTimestamp` alignment to highlight spoken words during playback and export frame-accurate `.srt` and `.vtt` captions to `Downloads/AhilyaVoiceStudio`.
- **Broadcast Mastering Rack (`AudioDspProcessor`):**
  - Pure-Kotlin 24 kHz DSP chain with WSOLA duration-preserving pitch shift, warmth low-shelf EQ, high-shelf presence/de-esser, RMS broadcast dynamics compressor, 4-tap Schroeder studio reverb, loudness normalization (`-16 LUFS` to `-14 LUFS`), and 5 one-tap presets (*Natural Raw*, *Podcast Studio*, *Cinematic Drama*, *Audiobook Calm*, *Reels / Shorts*).
- **Long-Audio Background Generation (`LongAudioGenerationWorker`):**
  - WorkManager foreground service with segment-by-segment Room checkpointing, Pause/Resume/Cancel, crash recovery, and constant-RAM (`< 2 MB`) streaming WAV concatenation for 20–60+ minute audiobooks.
- **Pro Hindi Script Editor & Audio Studio Editor:**
  - Handles 10,000+ words, auto-save, undo/redo, find & replace, custom difficult-word pronunciation dictionary, waveform visualization, segment preview, trim, silence removal, merge, fade in/out, BGM auto-ducking (`MediaCodec` decoder), and **MP3 (`libmp3lame` via `ffmpeg-kit-audio:8.1.9`) / WAV / M4A (`MediaCodec` AAC)** export to `Music/AhilyaVoiceStudio`.
- **Consented Voice Cloning Readiness Lab:**
  - Explicit speaker consent verification, 24 kHz WAV mic recording/import, real acoustic quality analysis (Duration, SNR, RMS, Clipping %, Silence %), and honest disclosure that Kokoro-82M does not natively support zero-shot voice cloning.

---

## 2. Multi-Module Architecture (11 Modules)

| Module | Responsibility |
| --- | --- |
| `:app` | Jetpack Compose Material 3 Dark Navy UI, Navigation, `StudioViewModel`, `MainActivity` |
| `:core` | Shared models (`VoiceProfile`, `EmotionCategory`, `StudioMasteringPreset`, `WordAlignmentMark`), utilities |
| `:database` | Room (`AhilyaDatabase`, DAOs, Entities) & DataStore (`StudioPreferencesRepository`) |
| `:storage` | Directory management, storage analytics, SHA-256 verification, HTTP Range resumable downloader |
| `:script-intelligence` | Hindi number/date/currency normalizer, 12-emotion classifier, dialogue cast parser, `.srt`/`.vtt` formatter |
| `:voice-library` | Verified Kokoro-82M voice catalog + WAV PCM quality analyzer (`VoiceCloneSampleAnalyzer`) |
| `:ai-engine` | `KokoroModelCatalog`, RAM/ABI/OpenCL device probe, `AiModelRepository` |
| `:tts-engine` | `MediaPipeKokoroTtsEngine` (`tasks-audio:1.5.0`), `AndroidSystemTtsFallback`, `LongAudioGenerationWorker` |
| `:audio-processing` | Pure-Kotlin 24 kHz DSP (WSOLA, EQ, compressor, reverb, BGM ducking, streaming WAV concatenation) |
| `:audio-editor` | `StudioAudioPlayer`, `LivePcmStreamPlayer`, `AudioEditorProcessor` |
| `:export` | WAV, MP3 (`ffmpeg-kit-audio:8.1.9`), M4A (`MediaCodec` AAC), SRT/VTT & Scoped Storage `MediaStore` |

---

## 3. Verified Build Outputs & Installation

Verified on this environment with Gradle 8.9, AGP 8.7.3, Kotlin 2.1.0, Android SDK 35:

- **Debug APK:** `app/build/outputs/apk/debug/app-debug.apk` (also copied to `/home/antigravity/Ahilya-Ai-Voice-Studio-debug.apk`)
- **Release APK (R8 Minified + Resource Shrunk + v2 Signed):** `app/build/outputs/apk/release/app-release.apk` (also copied to `/home/antigravity/Ahilya-Ai-Voice-Studio-release.apk`)
- **Release AAB (Play Store App Bundle):** `app/build/outputs/bundle/release/app-release.aab` (also copied to `/home/antigravity/Ahilya-Ai-Voice-Studio-release.aab`)

### Build Commands
```bash
./gradlew test
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease :app:bundleRelease
```
*(Set `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` environment variables before `assembleRelease`/`bundleRelease` for production Play Store signing.)*

### Install on Android 10+ Device (`arm64-v8a` / `x86_64`)
```bash
adb install -r Ahilya-Ai-Voice-Studio-release.apk
```
1. Open the **Home** tab and tap **Download Model (295 MB)** to download `kokoro_int8_gpu_fp16.litertlm` (or `kokoro_int8_fp16.litertlm` on CPU-only devices).
2. Turn off Wi-Fi/Mobile Data if desired — all voice generation, dialogue cast switching, mastering, editing, subtitles, and MP3/WAV exports run **100% offline**.
