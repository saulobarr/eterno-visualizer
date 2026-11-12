# Eterno Studio 5.5.0 — Reference Studio (Beta / Draft)

**Base:** `feat/5.4.8-crimson-studio-quality`. **Branch:** `feat/5.5.0-reference-rebuild`. **APK versionCode:** 22, Beta signature kept from prior builds.

## Product decision

The Redmi review of 5.4.8 rejected the Crimson scene as visually inaccurate and the editor as overcrowded. This is **a new implementation**, not a further recoloring of Crimson or Aura.

We retain:
- `StudioScene.AURA` / `StudioPreset.AURA` and the proven PCM BeatSync engine.
- All old scene IDs and project JSON v3 for backward compatibility, even when old presets are hidden from the new template gallery.
- The same preview/MP4 GPU renderer and deterministic media-time kick/FFT sampling, with an independent shader per scene.

We change:
- **Single primary editor navigation**: Criar, Personalizar, Áudio, Camadas, Projeto. No repeated toolbars above and below the preview.
- Header retains Salvar, MP4 and one overflow menu for Esencial/Avançado, preview focus, fullscreen and canvas ratio. Proportions no longer occupy their own row.
- Dedicated collapsible Personalizar panel: identity/import, palette/HEX, size/motion, source scene component levels, FX/camera. Advanced exposes more, not an unrelated second page.
- Source-based `StudioScene.REFERENCE` / `StudioPreset.AVEE_REFERENCE`, with its own `VizReferenceShader.kt`, not an adapted Aura or Crimson fragment.
- Workspace shows new Reference, Aura, Minimal, Nightdrive and Prism Orb as recommended bases. Old templates are hidden in new-project discovery but their code/scene enum remains to open user projects.

## What was actually read from Template_Aveeplayer.viz

The uploaded file is a ZIP with `scene.json` v10; 22 nested compositions. **Composition #7** has six `Bars`, each `ShapePath Circle`, `Segment1 Line`, `heightScale=.85`, `scale=.37 .37`, `audioProviderIndex=6,5,4,3,2,1`. **Composition #10** has a `{TimeCurrent}` text and two distinct images:
- `1000993067`: transparent SS logo.
- `1000993084`: SAULO SONGS typography on black JPEG.

Other scene layers include particles, blur, mirror, RGB split and motion blur. Four image paths (`9,10,6,7`) contain distinctive curved light streaks. `AveeVizWaveMap.kt` includes 96 alpha-weighted centerline samples from **each of those actual user-supplied wave images**, uploaded as an R8 texture on the GPU. These provide source-specific motion geometry instead of made-up sine-wave bars.

The Reference shader implements six concentric FFT-driven line rings, two mirrored outer streams with variable stroke widths and sweeping silhouettes derived from those samples, top curves, multiple glow layers, dark background noise, particles/rays, timestamped kick ripples and color mapping. The ring has a smaller aperture than Crimson to match the supplied composition.

**Importar artes .viz** opens the user's local `.viz` file, reads and validates `scene.json`, finds the two known identity assets, converts them to transparent alpha masks and stores them privately as PNG. The same masks then alternate based on media time in preview and export. The importer does **not** execute code, load arbitrary scene objects, or support all Avee projects.

### License research

Open-source reference: `https://github.com/jhedev96/AveeOpenPlayer` (Avee Player v1.0.34, copyright Avee Player 2019; Apache License 2.0). We inspected the old `SegmentPathCircle`, `SegmentElement`, `SegmentRendererLine` and `ParticlesElement` classes to understand the element/shape architecture. The Eterno implementation is original Kotlin/GLSL and does **not** copy these Java classes or proprietary shaders. It has a different rendering engine and cannot claim binary .viz compatibility. Keep upstream attribution and license if any source code is transplanted later.

## Export: pixel-perfect resolution policy

- Existing 480p/720p/1080p/2K/4K presets remain available in vertical/horizontal formats; squares to 1440p.
- **Exact manual dimensions:** free width/height input; e.g. 1890x688 when supported. 1889x688 triggers an explanation and nearest-even recommendation, never silent rounding. Exact requested dimension is passed to `ExportPlan`, renderer viewport/FBO and `MediaFormat`.
- The Android `MediaCodecInfo.VideoCapabilities` + surface colors + bitrates decide whether a candidate codec/dimension/FPS may be selected. This is a compatibility query, **not** a measured promise of real-time 4K60 performance.
- Renderer now renders the full raster natively, eliminating legacy 900px FBO-upscale in MP4. It prefers a native RGBA8 FBO; for UHD it may skip multipass bloom to avoid device memory pressure; if the offscreen FBO cannot allocate, it renders **directly into the encoder EGL surface at native resolution**.
- The encoder must still support the dimensions/FPS/bitrate, and 4K60 may remain unavailable on Redmi. No unsupported formats are claimed as working.
- The two-pass bloom can be absent in direct EGL fallback, so full-resolution preview/export image comparison should record whether bloom was active. It is preferable to silently producing scaled low-resolution pixels.

## QA gates before promoting Draft PR

1. Back up project JSON before installing; do not uninstall 5.4.8 or stable 5.3.
2. Install persistently signed Beta `versionCode=22` **over** the current Beta.
3. New project > Estilos > **Avee · Reference**. Wait until BeatSync is READY, compare reference screenshot/video and source with this new scene at same timestamps.
4. Test six concentric rings: size, attack, kick accuracy, actual outside bars and wave shapes, smoke, particles.
5. Personalizar > Importar artes .viz > choose the user-supplied `Template_Aveeplayer.viz`. Verify exact two identities alternate and their whites recolor to solid red/blue/green.
6. Verify **one** bottom navbar and one header overflow; no duplicated Camadas/Prévia. Switch Essential/Advanced and ensure preview is not cramped.
7. Save/reopen project, import URI remains available; export and compare same timestamps. Note that original `.viz` must be selected on the device and extracted assets are not embedded in JSON backups.
8. Export MP4 1080p30 first; then 2K30 and 60 FPS if supported. Test 4K only with a quick 5-second sample, monitor device temperature and GPU logs. Validate actual video dimensions with MediaInfo/ffprobe.
9. Try custom `1890×688`, then `1889×688`: second must explain even/alignment issue; first may export only if encoder supports it.
10. Compare Aura and an old saved Crimson/Classic project for regression. Do not delete legacy projects or clear app data.
11. On black scene, use `EternoReference` and `EternoGPU` Logcat; on exports, inspect codec exception + supported sizes/FPS.
12. Record pixel-level screenshots and listening to sync. CI JUnit is not a substitute for GPU/codec QA.

## Honest limitations

- Reproducing the 22-component Avee scene with all its transforms, color transitions, precise mask/blend and RGB split/motion blur is still **incomplete**. The reference uses source contours and assets, but is not a full .viz interpreter or a guaranteed 100% clone.
- Shader must compile on Redmi GLES3; Kotlin CI does not validate GPU output. Editing all six rings independently is a future scene-graph milestone.
- Imported logo/name images live in app-private files. Backups need explicit asset bundling before cross-device sharing is reliable.
- Custom sizes outside hardware constraints are rejected; raw arbitrary odd pixel sizes cannot be promised for H.264/H.265 4:2:0.
- Only promote this to the next stage when video comparison, edit workflow and export regressions are accepted.

## Next architecture milestones

1. A general serializable `SceneGraph` with independent components/FX chains and z-order (not just fixed GLSL presets).
2. Per-layer frequency map, smoothing/attack/release, mask/blend, curves, polygon/bar paths, textured images, keyframes and reordering.
3. A broader permitted `.viz` import pipeline mapping supported Avee components, with clear warnings for unsupported effects.
4. Reliable project asset bundling/backups, thumbnails, export presets saved per project and GPU diagnostics.
5. Then, beyond feature parity: original procedural effects, creator marketplace/templates and more efficient GPU workloads.
