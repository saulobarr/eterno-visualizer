# Eterno Studio 5.6.1 — OSS GLES effects and source-derived template reconstruction

## Outcome sought

The owner sees nearly all-black output with template import in 5.6.0. Previous green CI tests prove code compilation, not GPU quality on the Redmi. The 12 Nov 2026 screenshot at **01:59 / 01:59** is at the track END (audio amplitude may vanish), and must not be used alone to establish mid-track behavior; earlier screenshots in 5.5.8 showed red/purple artifacts at ~00:55 but lacked a recognizable full template.

The owner explicitly requested researching internet/open-source effects, reusing code if permitted, and alternatively reconstructing a similar template using the **same original layers/assets**, rather than launching another narrow black-screen hypothesis Beta.

## What was verified externally

1. **Avee Open Player 1.0.34** source release (Apache-2.0):
   - https://github.com/jhedev96/AveeOpenPlayer
   - `Graphic/RenderState.java` has distinct blend modes:
     - Alpha: GLES `SRC_ALPHA, ONE_MINUS_SRC_ALPHA`
     - Screen: `ONE, ONE_MINUS_SRC_COLOR`
     - Add: `ONE, ONE`
     - Over: `ONE, ZERO`
     - PreMulAlpha: `ONE, ONE_MINUS_SRC_ALPHA`
   - `Segment/SegmentPathCircle.java` computes circle radius from **minimum dimension of the measured rectangle**, then 0.5 × radius, and angular path points based on sin/cos. Earlier Eterno used `.242` times viewport height, exaggerating circles on a portrait screen.
   - This source is an OLD Avee version: **do not assume it includes the full v10 .viz engine or proprietary newer effects.** Apache-2.0 grants rights to adapt the published version only; no attempt to bypass software licensing/protection.

2. **GPUImage for Android**, CyberAgent Java GL filters (Apache-2.0):
   - https://github.com/wasabeef/android-gpuimage
   - `GPUImageGaussianBlurFilter.java`: 9-tap Gaussian weights `(.05,.09,.12,.15,.18,.15,.12,.09,.05)`, separable horizontal and vertical.
   - Eterno ports this as native GLES3, sampling **premultiplied RGBA**, preserving alpha and reusing 2 FBOs. Downsample >1080p for Redmi memory.

Original template resources are user-provided `Template_Aveeplayer.viz` with actual JPEG wallpaper (720×1280, dark skulls) and transparent PNG logo. They are loaded through the app's existing `AveeFullVizArchive` and **not bundled in the APK**.

Source code attributions are in `THIRD_PARTY_NOTICES.md` and original-license comments; full license + notices bundled under APK `assets/`.

## Implemented code

- `AveeGlesGaussianPass.kt`: real 2-pass GPU filter replacing inline-only 7-tap blur in `AveeGlesEffectPass` for BlurEffect; supports original source-driven tint layers, keeps existing inline path as GPU-failure fallback; restores GL state to avoid corrupting the composition FBO. Gaussian pass is adapted from GPUImage Apache2.
- `AveeVizBlendModes.kt`: Avee v1.0.34 blend states adapted for Eterno's premultiplied RGB. For `Alpha`, premultiplication has occurred in shader so RGB source factor becomes ONE; **alpha** uses SRC_ALPHA, preserving the original Alpha vs PreMulAlpha distinction. Uses Over replacement rather than treating it as Alpha. Changes across Image, Effect, Bars, Particles and Text; no change to legacy Aura.
- `AveeVizCircleGeometry.kt`: source-informed min-bounds radius for portrait and correct minimum bar height scaling; replaces hard-coded 0.242 radius and 0.008 height multiplier in Bars.
- **Optional alternate mode** `AveeVizDebugMode.SOURCE_RECONSTRUCTION`: **Recriar visual com camadas originais**.
  - Separately collects the imported source **local background, local foreground logo, original circle Bars and AudioProviders, source particles and Text**.
  - Reads original BlurEffect red/purple `layerColor`, creates **temporary glow clones** of source Bars with original colors (half transparent), without changing source objects.
  - Draws those selected source elements **directly** to the root canvas to bypass the unsupported/incorrect complex masks and multistage FX.
  - Background uses neutral tint deliberately to show the actual dark wallpaper even when its `BeatRandomShake` is only approximate. Foreground's original composition mask is bypassed **only in this explicitly labelled alternative**; original Native renderer still uses the mask.
  - Uses existing GPU rendering and same export path; works even at end of track as a static source-derived visual when audio amplitude is zero.
  - This mode is **NOT faithful Avee rendering**, but a **usable approximate recreation** using actual template layers/assets, as the owner suggested.
  - Original `.viz` archive and JSON remain 100% unchanged; mode persists as a setting, user can switch back to `Original`.
- `AveeVizLicensedAlgorithmsTest.kt` and `AveeVizSourceReconstructionTest.kt`: deterministic geometry, distinct alpha blend factors, exact 9-tap source kernel, legal notices, source graph preservation, alternate scene asset selection and mode opt-in.
- Version `0.5.6.1-viz-source-port`, versionCode **30**, same permanent Beta signing as 5.6.0.

## Strict non-claims / gaps

- This does NOT implement the full newer Avee v10 internal engine nor guarantee all 22 compositions match pixels on a 2026 Avee client. Licensed v1.0.34 source is incomplete for newer masks, FFT, particles, MotionBlur, FOV/RGB shaders.
- The optional reconstructed preview is a **different rendering path**, and its red/purple glow Bars are an **approximate recreation** of the template's BlurEffect (not a copy of its shader).
- Gaussian Blur is technically sound but its radius/tint/threshold could still differ from Avee.
- No screenshot/color calibration from the Redmi performed by CI; tests are JVM tests, not real Adreno pixel tests.
- Audio at exact track end often has no spectrum, regardless of engine. QA must use an active timestamp (e.g. 00:45–00:55).

## QA instructions — ONE consolidated report

1. Save projects; install signed 5.6.1 Beta (versionCode30) **over** previous, do not uninstall. Import the existing source `.viz`.
2. **First compare native mode**: choose `Final (1)`, set mode `Original (sem alterações)`, select a **song playing at 00:45** (not 01:59/01:59), capture 1 screenshot. Does new true Gaussian + blend mapping + corrected Bars bring back original center?
3. **Then use the alternative explicitly requested**: same timestamp, change dropdown to **Recriar visual com camadas originais**, capture 1 screenshot. The real skull wallpaper, circular bars, white logo and audio time should appear; red/purple source-colored glow/particles may be approximate.
4. Do not demand 20 GPU reports. Two screenshots + note whether bar response follows the kick.
5. Check only 1080p30 MP4 **after** native preview passes, because diagnostic mode affects export; reset to `Original` for source-correct export. Test Aura and original non-.viz mode for regressions.
6. Never merge this draft PR until device QA verifies no crash and visual difference. If fallback shows original assets but native mode is still black, focus follow-up on modern v10 postprocessing/mask semantics, not on the importer's integrity.

## Sources and credits

- AveeOpenPlayer 1.0.34: https://github.com/jhedev96/AveeOpenPlayer
- GPUImage Android: https://github.com/wasabeef/android-gpuimage
- Full Apache-2.0: `licenses/APACHE-2.0.txt`
- Attribution: `THIRD_PARTY_NOTICES.md`; bundled APK counterparts under `app/src/main/assets/`

**Status:** experimental. This branch is a source-grounded, non-proprietary reconstruction step, not a final compatible renderer.
