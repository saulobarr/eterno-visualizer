# Eterno Studio 5.5.6 — GPU Frame Inspector (P0)

**Branch:** `feat/5.5.6-viz-gpu-frame-inspector` (base: `fix/5.5.5-viz-track-position-masks`).
**Beta versionCode:** 26, same signing/package. **DO NOT merge without Redmi validation.**

## Why we did NOT add another visualizer effect

From the user's Redmi screenshots, the original Avee `.viz` is preserved (22 compositions, 69 elements), and isolated C8 (Bars), C20 (Mirror), C21 (Particles), C7 (wallpaper) render actual visual content. Final C1 is near-black even with 46 successful draw calls and 3 skipped. Other screenshots show only faint logos through RGB/MotionBlur. Thus a `draw()==true` counter is insufficient.

Claude's independent 12 Nov 2026 review (of the TXT and five screenshots, NOT of the repository) recommends **measure per-composition luminance/alpha**, then non-destructive bisect; do not blindly guess that TrackPosition fixes all issues. This branch implements that P0 plan directly in OpenGL ES 3 on the Redmi.

## Implemented

### 1. Pixel signal meter per FBO, only on demand

`AveeGlesFrameInspector` samples the actual GL FBO texture after all elements of each reachable composition. A GLES3 shader reduces to a 16×16 RGBA8 image, 64 source samples for each of 256 cells. The packed output channels are (mean premultiplied luminance, maximum luminance, mean alpha, maximum alpha). CPU reads **1024 bytes/FBO** using `glReadPixels`.

- Sampling occurs ONLY after pressing `Analisar quadro`, for one rendered frame; no continuous expensive readback.
- The shader uses actual FBOs in the existing dependency order (not screenshots of a fake mock image).
- Each composition is reported with brightness mean/peak, alpha mean, fraction of blocks with brightness above 0.025, and a flag `ESCURA` if virtually no bright pixels.
- Original FBO, viewport, shader, active texture binding and blending state are restored after the probe.
- The panel exposes `Copiar diagnóstico completo` to send a plain-text report directly in chat; Android internal storage path is not copied.
- Source-file import and project edits remain unchanged; Aura and standard renderer never request probes.

### 2. Isolated A/B checks in the renderer (not in the `.viz` JSON)

The **Composições → Diagnóstico GPU** dropdown has six options:
- `Original (sem alterações)`: baseline, default 0.
- `Ignorar discos pretos grandes`: skips only black `particle_circle_blur4` images with scale >= 1.8 and HSL lightness <= 0.04; this targets the huge `intro black` and black matte in comp 5.
- `Ocultar imagens com máscara`: omit only Image layers with a non-empty MaskImage; do **not** draw previously masked black fullscreen overlays as unmasked opaque layers. The other Image layers continue unchanged.
- `Ignorar Blur / RGB / Motion FX`: passes source composition unchanged through supported FX wrappers, instead of the effect kernel; useful for testing whether bloom/motion passes kill the signal.
- `Ignorar vinhetas`: skips only `internalres:vignette80` images.
- `Remover tonalização de imagens`: sets image tint to neutral white in the GPU only.

All modes are reversible. The original scene JSON, original ZIP, hidden layers and unknown effect parameters are preserved byte-for-byte. Only the experimental VIZ renderer is affected, including its diagnostic MP4 if exported while a mode is enabled. **Return to `Original` before judging output quality.**

### 3. New tests

JUnit covers representative real source JSON patterns (black 5x scale image, vignette, dark wallpaper, bright particle), no mutation of original graph, mode isolation, reports of dark vs visible pixels, copy text without device-private path and versionCode-independent settings persistence.

## Test procedure for the Redmi

1. Back up settings/projects. Install Beta 5.5.6 (`versionCode=26`) over existing Beta (do NOT uninstall).
2. Load `Template_Aveeplayer.viz`; turn ON native `.viz` render, select **Final (1)**. Seek to **00:52** or **01:32**.
3. Leave dropdown at **Original (sem alterações)** and press **Analisar quadro**. Tap **Copiar diagnóstico completo** and paste the text into the ChatGPT conversation.
4. At the SAME track timestamp, select **Ignorar discos pretos grandes**, press **Analisar quadro**, copy/paste output. Note whether wallpaper and circular Bars reappear visibly.
5. Repeat (separately, not cumulatively) with **Ocultar imagens com máscara** and **Ignorar Blur / RGB / Motion FX**; copy results.
6. If all still black, test **Remover tonalização de imagens**. This distinguishes source color darkening from masks/FX.
7. Return dropdown to **Original**. Verify isolated C8/C20/C21 still behave as in 5.5.5. Do not change or save scene properties during tests.
8. **Do not call the visualizer 100% compatible** until real pixel/frame tests pass and all native Avee effect families are supported.

## How to read the report

- If C6 is already dark, compare its image tint (Color/ColorTo) and source asset.
- If C6 is visible but C5 abruptly black, check masks from particle comps 13/14, the black disk overlay, and screen/image scale.
- If C5 visible but C4/C3/C2/C1 black, focus on FX semantics, premultiplied blending, masks in postpasses, and blur sample widths.
- If C5/C1 report alpha near 1 but luminance near 0, look for a black overlay rather than no draw calls.
- If both alpha and luminance near 0, the source render is transparent/missing.

Sampling is approximate; low peak does not by itself establish the precise bug. 16×16 sampling is for localization, not comparing fidelity.

## Open issues

- Inspect the exact Avee `mvarf`, `ColorTo`, image mask and `particle_circle_blur4` semantics before changing visuals.
- Implement pixel-known self-tests for Alpha/Add/Screen; current JUnit tests cannot execute GLES shader programs on the user's phone.
- Correct source-relative v10 transforms and audio providers; implement temporal MotionBlur once the signal is visible.
- Better UI: make diagnostics copyable and reset modes automatically before export if needed. Export is NOT protected from experimental modes; users must reset manually.
- This branch does not update Node/Ubuntu GitHub Actions warnings (as agreed with the user).

**Goal:** know exactly where the rendered signal dies on the user's device before attempting a speculative full-renderer rewrite.
