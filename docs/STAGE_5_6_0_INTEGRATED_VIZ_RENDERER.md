# Eterno Studio 5.6.0 — integrated native .viz renderer

## Why one large change

Owner requested that we stop shipping a separate Beta for every black-screen hypothesis and **implement the missing render families together**. Latest real Redmi 5.5.8 output showed red/purple glowing particle chains, but no usable final visualizer. The original template (`Template_Aveeplayer.viz`, Avee v10) includes 22 compositions, 69 elements and 7 root AudioProvider nodes, with Blur, MotionBlur, RGB Split, images, masks, Text and particle sources.

This branch is based on the last successful 5.5.8 Beta, not on stable `main`. VersionCode 29 with the same persistent Beta signing.

## Features integrated into the SAME release

1. **AudioProvider routing** (`AveeVizAudioRouter.kt`): build registry from the root's actual `AudioProvider` nodes, not from root element indices. The source graph has 7 providers but the seventh provider sits after a MotionBlurEffect and thus has a nonmatching element offset. Map each source lowerHz/higherHz, smooth, sampleOutCount, outputMultiplier, frequency shift, repeats onto the current 64-band PCM analyzer. On each Bars element, resolve its `audioProviderIndex` and upload the corresponding spectrum instead of shifting the same FFT by a few bins. Deterministic when seeking/MP4. **Approximate**: Android engine offers 64 bands rather than Avee's 300-bin Spectrum2 with its original FFT filter and beat smoothing.
2. **Segmented Bars** (`AveeGlesBarsPass.kt`): angular sample segments rather than a single sine/continuous ring. Honor `Segment1.mirror`, `flipEveryOther`, `audioProviderIndex`, `sampleOutCount`, gap, `minHeightScale`, `heightScale`, `barHeightMultiplier` and `fixedHeight`, colors, position and radius. Ring geometry is still approximate.
3. **Text layers** (`AveeGlesTextPass.kt`): genuine source `Text` nodes in GL DAG, including `{TimeCurrent}`, `{TimeRemaining}` and `{TimeTotal}` deterministic timestamps. PNG-free GPU texture from Android Canvas, real imported font size/scale/position/color. Fallback to Android italic because user's source custom `5thAgentItalic (1).ttf` is **not bundled** in this archive; editor may later add font assets.
4. **MotionBlur temporal history** (`AveeGlesEffectPass.kt`): each effect node stores its own last composited output texture, sampled **only when media timestamps are forward-contiguous** (0 < delta <= 0.15 seconds). Copy from effect framebuffer after sampling the previous texture, never simultaneous read-write of the same texture. Max four history buffers, limited to <=1920×1080 to protect Redmi memory/2K export; at higher resolutions use existing spatial approximation. Clear history on importing another project, choosing another root or switching debug modes. Temporal coefficients do **not** match Avee exactly.
5. **Effect RGBA correctness**: RGB Split now carries alpha from channel sources, Edge respects source alpha, final effect result always enforces premultiplied alpha `RGB <= A`. This avoids invisible chromatic pixels with wrong alpha being repeatedly composited/darkened.
6. **Animated image wallpaper**: `AveeVizColorAnimation` adds deterministic `BeatRandomShake`, `TotalTime`, `TotalTimeAndBeat` and `TrackPosition` ColorTo interpolation where present, in addition to prior Beat. The actual original C7 image had Lightness 0.129412 as `Color` and 0.772549 as `ColorTo`; previous renderer **always** used the dark initial color. Random behavior seeded by A/B and media timestamp. This is source-driven approximation, not exact Avee beat-shake.
7. **Mask alignment and premultiplied math**: composition masks sampled in global coordinates, local bitmap masks in element-local UV; decode mask brightness as UNpremultiplied RGB (previous code multiplied by alpha twice for black/white mask modes). Handle internal white/black/transparent and inverted transparency explicitly. Respect exactly zero source `scale` (previous clamp to .001 produced unwanted lines).
8. **Unknown album-art mask fallback (other templates)**: some source scenes contain Image compositions with `customImage=""`; only if another Image references one of those compositions as MaskImage do we apply an explicit **neutral white fallback**, recorded in GPU diagnostics. IMPORTANT: in `Template_Aveeplayer.viz`, the two blank Image comps are C17/C18, but the C11 logo MaskImage is `composition:18` (zero-based C19), which contains two `internalres:black` images positioned off-center. **Therefore the neutral-mask fallback does NOT affect the C11 logo in this template.** In `visualizer_22.viz` there is at least one reference to a blank-mask comp (C26). The actual missing album-art texture cannot be claimed reconstructed.
9. **Built-in particles**: the template uses `internalres:particle_circle_w_a_64`; earlier particle renderer rejected this resource and skipped elements. Now GPU procedural shape handles circle ring, hard circle, white and additional soft variations while respecting CountLimit, emitter lifetime/speed/gravity and color parameters. Custom particle sprite parity is still incomplete.
10. **Regressions**: new `AveeVizIntegratedRendererTest.kt` covers AudioProvider indices despite non-AudioProvider root nodes, deterministic frequency filtering, blank mask vs real black masks, beat-timeline wallpaper updates, real TimeCurrent tags, and presence of GPU paths. Previous tests retained and Aula/Aura/export untouched.

## Existing features preserved

- Entire original .viz ZIP, original scene.json, original assets, nested editor properties unchanged
- Only imported scene native mode affected; the existing Aura shader/editor and standard MP4 path untouched
- Existing 5.5.5 animated TrackPosition, 5.5.6 GPU Inspector, 5.5.7 Beat ColorTo, 5.5.8 colored Blur/Shape circle included
- Signed experimental Beta branch; no merge without Redmi QA

## Validation gate

**Do not equate green Kotlin CI with faithful GPU playback.** Test once on Redmi:

1. Install signed 5.6.0 (versionCode29) *over* v28, never wipe data.
2. Load source 22-comp .viz, select **Final(1)** and native rendering ON, leave diagnostics **Original**. Capture preview at 00:55 and 01:15.
3. In **C8**, confirm six segmented Bars now respond differently to the correct providers (not merely same circle copied six times).
4. In **C11**, verify real clock text appears; the masked logos in the 22-comp template may remain hidden because their C19 mask is authored at offscreen positions. Do not claim they were recovered by the neutral-blank-mask fallback.
5. In **Final(1)**, verify no GPU black frame, red/purple glow and wallpaper/tinted colors; compare with original Avee screenshot at same music timestamp. Do not call it faithful unless actual geometry and colors match, not merely visibility.
6. Export 1080p30 short clip and inspect 2K30 with GPU memory on Redmi; temporal history intentionally disabled above 1080p.
7. Regression: turn off experimental mode and verify Aura and original MP4 unaffected.

## Still unsupported/unfaithful (explicit)

- Exact Avee `Spectrum2` FFT/highQualityAudioCapture/beat smoothing; source frequency bands normalized via Eterno's 64-band PCM
- Source-specific 3D particles/forcefields/trails/custom sprite files
- Precise time-based MotionBlur accumulation and Avee-specific shader kernels
- Exact .ttf custom fonts missing from archive
- Exact color-key masks, procedural vignette80 source bitmap, scene-specific color random shake transfer function, and album-art texture missing from source
- PixelEffect and unknown future effects in other .viz files. No claim of universal Avee compatibility.

**Decision:** one integrated branch, one CI and one consolidated Redmi QA, not a new Beta for each hypothesis.
