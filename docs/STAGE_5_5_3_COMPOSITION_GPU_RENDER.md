# Eterno Studio 5.5.3 — VIZ GPU scene graph, experimental

**Base:** `feat/5.5.2-viz-universal-import-compositions`. **Branch:** `feat/5.5.3-viz-composition-render-pipeline`.
**Beta:** versionCode 23; installs over prior signed Beta only after GitHub Actions passes.

## What changed

This milestone implements the first **actual composition-driven renderer**, not another stylized shader based on Aura.

1. `AveeRenderPlanner`: detects `composition:N` dependencies in customImage, MaskImage, TargetImage/targetImage and integer sourceCompositionIndex; resolves them **before consumers**, records hidden/unreachable nodes and cycles/invalid references, retains original element ordering.
2. `AveeGlesCompositionRunner`: for every reachable composition, draws the original ordered elements into a GLES3 RGBA8 framebuffer, reusing framebuffer allocations when no parent still needs an intermediate texture. The principal composition is copied into the same scene target used by preview and offline MP4.
3. `AveeGlesImagePass`: decodes **actual embedded PNG/JPEG images** by the manifest written in 5.5.2. Supports `local:name` sources, `composition:N` images, internalres:white/black/transparent/vignette80/particle_circle_blur4, original position, scale, rotation, native aspect-ratio fit/cover, HSVA tint/alpha, blend (Alpha/PreMulAlpha, Screen, Add) and masks sourced from composition textures. No fake imported replacement artwork.
4. `AveeGlesBarsPass`: renders each visible **ShapePath=Circle, Segment1=Line Bars** node as its own PCM-FFT-driven circle. Reads position, scale, ShapePath.radius/gap, heightScale, minHeightScale, audioProviderIndex, Segment1.colorFrom/colorTo/fixedHeight/barHeightMultiplier. Distinct layer colors and edit visibility apply to the renderer.
5. `AveeGlesParticlesPass`: particle emitters read source `CountLimit`, `spawnTime`, `lifetime`, `Speed`, `particleScale`, start/end sizes, HSVA colors, transparency, gravity and position. Particle seeds derive from media time/IDs for reproducible seek/MP4. Local custom sprite assets, ForceField, trails and 3D perspective are **not** fully reproduced yet.
6. `AveeGlesEffectPass`: **functional approximations** of Mirror, Blur, RGB Split, Motion Blur, Edge, FOV, Color Correction and Liquify. Their composition texture references and certain source parameters are used, but algorithms are NOT guaranteed visually equivalent to Avee, particularly temporal MotionBlur and source-specific audio measurements.
7. In the **Composições** tab, `Renderizador .viz experimental` is **OFF BY DEFAULT**. Switching it on selects this native scene executor; old Aura/Crimson/Reference renderers are not mixed on top. The same setting persists in project JSON v3 so offline MP4 can use this route. The inspector explicitly shows effect-family gaps.

## Actual VIZ sample analysis

The supplied `Template_Aveeplayer.viz` has 22 compositions, with 18 reachable from composition #0 through 18 references (all DAG edges; no cycles). Comp #0 uses MotionBlur of comp #1 → RGB Split of comp #2 → MotionBlur of comp #3 → Blur of comp #4 → Blur of comp #5. Comp #5 references wallpaper comp #6, ring-derivative comp #12, identity comp #15. Comp #12 has an image of comp #19 (Mirror) whose source is comp #7 (the **six independent Bars**). Effects are **compositional links**, not independent stickers.

The other .viz examples also have valid dependency DAGs (32/23/29 total comps, 24/19/28 reachable from #0 in the current input). All four original .viz packages are available for Redmi comparison.

## Real limitations

**Do not call this a complete Avee player emulator or "100% fidelity".**

- `Text`, `AppLogo`, `AudioProvider` dedicated render classes and unknown effect types are **not yet drawn by the native executor**. `Particles` now render as a deterministic v10-derived approximation, with incomplete ForceField/trails/local image/perspective support. Their original nodes and source parameters remain in the .viz archive and inspector, and are explicitly reported, not deleted.
- FX currently use simple one-pass substitutes, not exact Avee pipelines; Motion Blur has no temporal accumulation; mirror/blur/color kernels and masks need parity tests.
- The ring FFT is from Eterno PCM (64 bands), not a reconstruction of 7 individual Avee AudioProviders/normalizers. Bars per provider index differ by frequency offset; this is not the complete Avee audio graph.
- Image `ColorTo` animation, secondary shape mask types, non-listed internalres sources and full Av ee transform measure methods are incomplete.
- The EGL shader was **not rendered in this chat**; CI compiles Kotlin and runs JVM tests, not GL program runtime on Redmi.
- Root scene may show incorrect/blanks for projects dominated by unsupported effects. The experimental option prevents damage to the existing preview and export logic.
- Bitmap decode capped at 2048 longest side for the initial GL texture path; encoded output may still be higher resolution but per-asset texture detail is capped. Future stage will improve streaming/texture-resolution diagnostics.
- GPU memory and render-to-texture limits vary by hardware; custom 4K can be rejected by the GPU or codec. Do not claim 4K60 fixed by this renderer.
- Imported assets are app-private and **not yet included in external JSON backup**; keep the original .viz archived separately.

## Acceptance gate (before merge)

1. Back up project JSON, **do not uninstall old Beta**.
2. Install v23 signed experimental build only after successful GitHub Actions.
3. Import each of the four .viz, enable native mode in Composições. Compare same timestamps with Avee.
4. Observe original backgrounds/logo assets, distinguish six vs four Bars, check independent visibility controls reflect in preview **and MP4**.
5. Compare FX chain layer order and note mismatches in Mirror, Blur/RGB Split/MotionBlur. Record logcat `EternoViz`, `EternoGPU` on black screen.
6. Check that **native renderer OFF** retains 5.5.2 reference shader and Aura unchanged.
7. Test 1080p30 H.264 first. Only move to 2K30, 4K, 60fps and manual codec testing after graphics QA.
8. Preserve unknown effects on edit/save/reopen; no destructive deletion of unimplemented nodes.
9. No 100% parity statement until pixel/frame comparisons and 14-family feature coverage.

## Next implementation

- Complete particle force-field physics, multi-sprite texture sources, trails, perspective and verified exact emitter synchronization.
- Original `Text`, `AppLogo` from scene, including timing and masks.
- Per-`AudioProvider` decoding/analysis, SegmentRenderer variants, shapes other than Circle.
- Accurate time-history MotionBlur and FBO multi-pass effects incl source color mapping.
- Correct fallback assets and project packaging; only then production renderer/4K exporter tuning.
