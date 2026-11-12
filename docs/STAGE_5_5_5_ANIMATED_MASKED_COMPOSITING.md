# Eterno Studio 5.5.5 — animated TrackPosition and correct Avee mask/color semantics

**Branch:** `fix/5.5.5-viz-track-position-masks` from 5.5.4, before merging into stable.
**Purpose:** address black final scene while isolated composition #8 (Bars), #20 (Mirror), #21 (Particles), and #7 (wallpaper) are being drawn correctly on the user's Redmi.

## Actual cause candidate found in the real user's .viz JSON

The `Template_Aveeplayer.viz` (v10, 22 compositions, 69 elements) has an Image at **composition index 0, element index 10**, tagged `intro black`, on top of all other visible nodes:
- `customImage.v = "internalres:particle_circle_blur4"`
- `Color.v = "0 0 0 1"` (black)
- `blendMode.v = "Alpha"`
- `scale.v = "5 5"` (bigger than frame)
- `position.v = "0.5 0.75"`
- `MeasurePos.measureWhat.v = "TrackPosition"`
- `MeasurePos.A.v = 0`, `MeasurePos.B.v = -35`

**The old GLES image pass ignored `MeasurePos` entirely.** It left the massive black intro overlay stationary at 0.75, over every previously rendered composition. 46 successful draw calls in the last screenshots do not prove their final visibility.

The same animated `intro black` structure exists in `visualizer_21(8)(1).viz` (B=-36). The .viz also uses multiple `maskMode=InvertedTransparency` images, which our image shader previously treated like normal masks. A third issue: image `Color` and particle colors use Avee `chsla4f`, which was being decoded as HSV instead of **HSL**.

## Implementation

1. `AveeVizAnimation.position(...)`: interprets the imported `MeasurePos` `TrackPosition` coefficients as signed offsets scaled by media-progress. It is deterministic at playback seeks and during MP4 export. The approximate mapping `position += (A,B) * (mediaTime / duration)` is provisional until checked against Avee's visual output; it is not represented as exact reverse engineering of Avee's internal measurement.
2. `BeatSyncBridge.trackDurationSeconds()`: reads the real PCM-analyzed timeline duration atomically. Preview and fixed-timestamp MP4 both use the **same** duration, rather than per-session wall clock or hardcoded test-song length. If BeatSync has not finished, progress is conservatively 0 (no guessed duration).
3. `AveeGlesImagePass`: applies the source position animation to all Image nodes; not merely a hardcoded `intro black` special case.
4. Image masks now distinguish `Transparency`, `InvertedTransparency`, `TransparencyAndBlacks`, `TransparencyAndWhites`, internal white/transparent/black resources and composition-backed masks. Missing required composition/local masks are not silently ignored; the node is reported as unavailable instead of rendering as a completely opaque fullscreen overlay.
5. `AveeGlesImagePass` and `AveeGlesParticlesPass`: convert original **HSLA** colors correctly (lightness rather than HSV value).
6. JUnit fixtures reproduce original v10 `MeasurePos A=0,B=-35` with scale 5, test off-canvas position at media 110 s / 172 s, retain unrelated measure modes, clamp invalid progress and inspect mask/shader integration.

## Real gaps and risk

- We have **not validated this specific GL output on the Redmi**. Unit tests and APK compilation confirm Kotlin/packaging only, not exact pixel appearance or native GPU shader execution.
- `TrackPosition` normalization currently uses a best-effort progress mapping; the Avee measurement may differ in pace/units. Do not overstate visual parity. We want comparison screenshots at same music timestamp.
- Source graph and assets remain intact. The edit workspace and previous reference renderer are untouched. Native composition preview is still optional and does not replace Aura.
- This fixes a major **candidate occlusion**, not every cause: other opacity masks, Glow/MotionBlur/RGB pass details, `ColorTo` beat blending, textured image masks and AudioProviders are incomplete. The isolated compositions already running at least demonstrate our FBO renderer can draw GPU content.
- Fixing color math may change colors across all native .viz previews, intentionally, because the previous HSL interpretation was wrong; no effect on old Aura/Crimson shader.

## Test on Redmi

1. Install signed `versionCode 25` over v24 without clearing app data. Importing the original template again is optional; existing scene path persists.
2. Select `Final (1)`, native VIZ render ON, same track at **00:00**, **00:20**, **01:50**. Black intro should transition out over playback if position mapping is now applied.
3. If Final is still black, inspect `Composição 6` (parent elements) and `Composição 11` (text/logo). Capture bottom GLES diagnostics.
4. Verify `Composição 8` (Bars), `Composição 20` (Mirror), `Composição 21` (Particles) are unaffected structurally.
5. Compare colored assets and inverted masked images with Avee; seek same timestamp back/forth to test deterministic animation.
6. Export 5–10 seconds MP4 at 1080p30 and compare to preview; no false "100%" template claims.
