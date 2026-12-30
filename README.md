# Eterno Studio

**A music visualizer and video studio that runs entirely on an Android phone.**

Eterno Studio turns a song into a finished music video, with reactive spectrums, layered scenes, kinetic lyrics and an MP4 export, without a desktop computer, an account or an internet connection.

> **Project status: early and experimental.** Eterno Studio is built and tested by one person on a single mid-range phone (Redmi Note 14). It has bugs, rough edges and features that change quickly. It is not yet the quality it is aiming for. Expect breaking changes and treat every build as a preview.

---

## Why this exists

I started editing videos and making music as a kid, teaching myself on whatever hardware I had. Today I'm a computer engineering student in Cabo Verde. I develop on an old laptop with 4 GB of RAM and test everything on my phone.

Most professional audiovisual tools assume a powerful computer and a paid license. Eterno Studio starts from the opposite assumption. The phone in your pocket already has a capable GPU and a hardware video encoder, and that should be enough to make something beautiful.

The constraints shape the engineering. Heavy work is split into small steps, the renderer is deterministic, and every effect has to fit a phone's thermal and memory budget.

## What it does today

Everything below is in the `main` branch (`1.72.0-spectrum-custom`). Items marked *in review* live in open pull requests and are not merged yet.

**Audio analysis**
- Offline analysis of the whole track (kick, snare, hi-hat, drops, BPM, musical key, section map and beat grid) with microsecond timestamps, independent of the frame rate (`BeatSyncCore`, `BeatSyncRhythmCore`).
- Results are cached per track. Kicks can be edited by hand, grid-locked, and output latency can be calibrated by tapping.

**Rendering**
- An OpenGL ES 3.0 renderer. **The same renderer draws the live preview and the exported video**, and everything animates from media time, so the preview matches the MP4.
- Templates and scenes across **YouTube (16:9)**, **Shorts/TikTok (9:16)** and **Spectrum**, including signature scenes (**Paredão de Som**, **Painel Turbo / Redline**, **Gaiola de Lasers**, **Player Preto**, **Player Brutalista OLED**, **Saulo Songs**, **Spectrum Circular**, **Coroa Neon**, **Capa em Órbita**, **Barras do Baile**), **Feline**, **Feline Reborn**, **Phonk Pulse**, **Cyber Reactor**, Cover Stage templates and Lyrics Studio.
- The **Spectrum Circular / Saulo Songs** ring is deeply customizable: template/disc size and position, 32–256 bars with a fill control that closes them into a solid breathing ring, free HEX colours (bars, tip, glow) plus a gradient around the circle, sensitivity, attack/fall smoothing, rotation, centre modes (cover, logo, name, crowned SS, none), backgrounds (depth, pure black, blurred cover) and one-tap presets (Avee Clássico, Anel Sólido, Neon Marca, Saulo Songs).
- A deterministic post-processing chain: tone mapping, flares, camera shake, optical refraction shockwave, lens raindrops, transitions and optional 1.5× SSAA on Máximo export.
- Every GLSL shader is compiled and linked in CI with `glslang`, so a broken shader fails the build.

**Editing**
- Layers with pose keyframes and easing curves, global parameter automation, undo/redo, channel kits, and complete ZIP backups with embedded media.
- Projects are saved locally as versioned JSON, plus portable JSON and complete ZIP backups.

**Lyrics Studio**
- Timed lyrics with kinetic animation (position, size, rotation, glow, spacing, shadow, text FX, procedural worlds) usable standalone or as an overlay over Cover Stage and signature scenes.
- Export to `.lrc` and `.srt`.

**Export**
- MP4 (H.264 / HEVC + AAC) through MediaCodec/MediaMuxer in a foreground service, supporting long mixes up to 120 minutes, quick 5-second drop previews, and optional YouTube -14 LUFS loudness normalization.
- Presets from 720p up to 4K, offered only when the device's encoder reports support. Vertical (9:16), square (1:1), landscape (16:9), best-moments Shorts and batch exports.
- An output validator checks the finished file.

**Experimental `.viz` import**
- Opens visualizer templates in the `.viz` format and rebuilds their scene graph on the GPU.
- This is an **approximate, independent reconstruction**. Many effects are missing or look different. Imported files and their images stay on the device.

**Privacy**
- The app requests the normal `INTERNET` permission **only** to read the public GitHub `beta` release metadata and show an optional in-app notice when a newer Beta APK is available. It never uploads user files, audio, projects, or analytics, and never downloads or installs APKs automatically.

## Architecture

```
audio file ──► BeatSync (PCM decode → FFT → onset/BPM) ──► event timeline (µs)
                                                              │
project JSON ──► composition model (layers, keyframes) ───────┤
                                                              ▼
                                    EternoGpuRenderer (OpenGL ES 3.0)
                                      │                     │
                               live preview          EGL surface → MediaCodec
                            (player position)        (fixed frame time) → MP4
```

| Area | Where to look |
|---|---|
| Audio analysis | `BeatSync*.kt`, `AudioBandSplitter.kt` |
| Renderer and shaders | `EternoGpuPreview.kt`, `*Shader.kt`, `CinemaEngine.kt`, `LyricsRenderer.kt` |
| Composition model | `CompositionModel.kt`, `KeyframeLanes.kt` |
| Export | `EternoExportEngine.kt`, `EternoExportForegroundService.kt`, `ExportAudioTrack.kt`, `ExportAudioSpool.kt` |
| `.viz` import | `AveeViz*.kt`, `AveeGles*.kt`, `AveeCompositionGraph.kt` |
| Tools | `tools/shaders/check_shaders.py` (GLSL inside Kotlin → glslang), `tools/sync_audit/` (A/V sync measurement) |

**Stack:** Kotlin, Jetpack Compose (Material 3), OpenGL ES 3.0, MediaCodec/MediaMuxer, AndroidX Media3. `minSdk 26`, `targetSdk 35`, `compileSdk 36`, Java 17, Gradle 8.14.2, AGP 8.13. There are no native libraries and no network dependencies.

A more detailed map is in [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md). The development log (in Portuguese) is in [`ETERNO_STATE.md`](ETERNO_STATE.md) and [`CHANGELOG.md`](CHANGELOG.md).

## Building

Requirements: JDK 17 and the Android SDK with API 36.

```bash
git clone https://github.com/saulobarr/eterno-visualizer.git
cd eterno-visualizer
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/` and installs as `com.eterno.visualizer.beta`, next to any other build.

`gradle.properties` caps Gradle at two workers. On a low-memory machine, close other apps and add `--no-daemon`.

Shader check (needs `glslang-tools`):

```bash
python3 tools/shaders/check_shaders.py app/src/main/java
```

CI (`.github/workflows/build.yml`) does the following:
- verifies the Gradle Wrapper checksum;
- compiles every shader;
- runs the unit tests and refuses a build where no tests ran;
- builds the APK.

Signing keys live only in encrypted GitHub Secrets and are never committed.

## Using it

1. Install the preview APK from the [Releases](https://github.com/saulobarr/eterno-visualizer/releases) page, or build it yourself. The release is an **experimental debug build**.
2. Pick a song from your device and choose a template.
3. Adjust it in the editor. The preview is what the export will look like.
4. Export to MP4. Long or high-resolution exports run in a foreground service.

## Roadmap

Rough order, subject to change:

- Test and merge Ambient Studio (long ambient and playlist videos).
- Automation of more parameters (colours, effect strength), not only pose keyframes.
- Manual editing of detected beat events (BeatSync 2.0).
- An export queue that can resume, and short test renders.
- Extract reusable pieces (beat analysis, spectrum, MediaCodec export helpers, the shader checker) into small standalone libraries for other Android developers.

## Known limitations

- Tested mainly on **one device** (Redmi Note 14). Other GPUs and encoders may behave differently, and reports are very welcome.
- `.viz` import is approximate. Several effect types are missing or differ visibly.
- High-resolution and long exports are heavy on mid-range phones (heat, time, storage).
- The interface is in Portuguese only, for now.
- Some recent versions have passed CI but have not yet been verified on the device; `CHANGELOG.md` marks them.

## How it is built

Eterno Studio is a solo project. Much of the code is written together with an AI coding assistant (Claude), and the commits show that co-authorship. Design decisions, testing on the device and the final call on every change are mine.

## Contributing

Bug reports from other phones are the most useful contribution right now.
- [CONTRIBUTING.md](CONTRIBUTING.md): how to report bugs and send changes.
- [Code of Conduct](CODE_OF_CONDUCT.md): please read it first.
- [SECURITY.md](SECURITY.md): how to report a vulnerability privately.

## License

Eterno Studio is free software, released under the **GNU General Public License v3.0** (SPDX: `GPL-3.0-only`). See [`LICENSE`](LICENSE).

Copyright (C) 2026 Saulo (saulobarr) and the Eterno Studio contributors.

You may use, study, modify and redistribute the app. If you distribute a modified version, it must stay under the GPL-3.0, with its source code available.

Third-party code and fonts keep their own licences, listed in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md). The name "Eterno Studio" and the ∞ logo are not covered by any code licence.

---

### Em português

O Eterno Studio é um estúdio de visualização musical e vídeo que roda inteiro no Android, sem computador e sem internet. É um projeto pessoal em fase inicial de testes, com bugs conhecidos. O histórico de desenvolvimento, em português, está em `ETERNO_STATE.md` e `CHANGELOG.md`.
