# Eterno Studio 5.5.7 — Beat ColorTo in imported Avee images

**Branch:** `fix/5.5.7-viz-color-to-beat-envelope` (based on 5.5.6 inspector, PR #15).
**VersionCode:** 27, persistent Beta signing. Do NOT merge before Redmi output verification.

## Controlled data from the Redmi — 12 November 2026

The original full scene at 00:58 reports:
- C16: mean alpha ~80%, peak luminance 0%; **opaque black effect**.
- C6: peak luminance 19%, visible coverage 4%.
- C5: peak luminance 15%, visible coverage 3%.
- C3: peak luminance 6%, visible coverage 3%.
- C1 final: peak luminance 5%, visible coverage 1%.

With the exact same .viz and timestamp in **Ignorar vinhetas** (5.5.6):
- C16: mean alpha 0%.
- C6: peak luminance 25%, visible coverage 21%.
- C5: peak luminance 23%, visible coverage 23%.
- C3: peak luminance 16%, visible coverage 33%.
- C1 final: peak luminance 16%, visible coverage 33%.

This is a controlled A/B showing the native vignette pass strongly darkens the final. It does **not** prove that Avee should eliminate vignettes or that these are the only source of darkness.

## Verified source JSON, not a guess

The user's `Template_Aveeplayer.viz` contains C16 (JSON composition 15) with **five visible Image nodes**. Each has:
- `customImage=internalres:vignette80`
- `Color = "0 0 0 1"` (black, alpha=1)
- `ColorTo = "0 0 0 0"` (black, alpha=0)
- `MeasureColorBlend.measureWhat = "Beat"`
- `MeasureColorBlend.A = 10, B = 10`
- `blendMode=PreMulAlpha`

The 5.5.6 `AveeGlesImagePass` reads `Color` **only**, and ignores both `ColorTo` and `MeasureColorBlend`. Five unchanging black vignettes accumulate their opacity. C6 includes C16 as `customImage=composition:15`, `blendMode=Alpha`, so the blackout propagates through C6 to the final FX chain.

The wallpaper C7 also uses Color/ColorTo but `BeatRandomShake`; this patch intentionally does **not** pretend to implement that different measurement algorithm.

## Code changes

- `AveeVizColorAnimation.kt` parses original HSL/alpha endpoints. For `MeasureColorBlend=Beat`, it deterministically mixes them using a PCM bass envelope and beat kick, with original `A/B` values as an **approximate normalized gain**, clamped to a sane range.
- Audio sampled from the canonical spectrum at the media timestamp is used even if playback is paused; no wall-clock/random values and no change to the import ZIP.
- Only `AveeGlesImagePass` was changed to apply interpolated tint. `AveeGlesCompositionRunner` forwards the existing spectrum/kick. Aura shader, MP4 codecs and full project import are unchanged.
- Additional optional debug mode `Forçar ColorTo nas imagens com Beat` allows an explicit A/B: force the source-defined transparent endpoint for all Beat-controlled Images. This is **not** a production fix; it helps determine if interpolation is the remaining blocker. The mode applies only to the experimental .viz renderer, and is reversible with `Original`.
- Five JVM tests cover opaque-to-transparent source colors, 0/partial/full Beat intensity, paused deterministic PCM, unrelated measure modes and source-data preservation.

## Important limitations

- The **exact Avee v10 `Beat` measurement mathematics is unverified**. This code is a source-informed preview approximation and needs comparison screenshots from Avee at the same timestamp. We must not advertise parity or say the 5.5.7 fixes all 22 compositions.
- The actual `internalres:vignette80` texture is still procedural approximation; source alpha may differ.
- Some blurred/particle masks and audio providers are still approximate. The existing final image is much fainter than Avee even with vignettes disabled; further work remains.
- This patch changes native VIZ Image colors at runtime only; the original `scene.json` remains intact.
- Export using an experimental diagnostic mode will reflect the temporary mode. Return to `Original (sem alterações)` before production exports.

## Controlled Redmi test

At exactly **00:58** and **Final (1)**, with same .viz and music:
1. `Original (sem alterações)` → `Analisar quadro` → copy complete report; capture preview.
2. `Forçar ColorTo nas imagens com Beat` → analyze/copy/capture.
3. `Ignorar vinhetas` → analyze/copy/capture, serving as upper bound on removed-vignette darkening.
4. Return to `Original`. Verify C8 Bars and C20 Mirror are unaffected, and legacy Aura remains unchanged.

If (2) and (3) have similar results, ColorTo alpha animation is the likely missing mechanism. If (2) changes dramatically relative to (1) but the normal envelope still doesn't match (3), tune the deterministic Beat normalization from actual PCM / Avee samples. If neither (2) nor (3) restores full fidelity, move next to image blend, procedural vignette shape and masks/FX chain. Do not remove the five Image nodes.
