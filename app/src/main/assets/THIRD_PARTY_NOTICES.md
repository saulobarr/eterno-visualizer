# Third-party notices

Eterno Studio is licensed under the GNU General Public License v3.0 (see `LICENSE`). Its own code is original unless listed here; the components below keep their own licences, all compatible with GPL-3.0. This file lists every third-party component that is bundled in the app or adapted into its source, with its licence. The same file is packaged in the APK (`app/src/main/assets/THIRD_PARTY_NOTICES.md`).

## Libraries (Gradle dependencies)

| Component | Licence |
|---|---|
| AndroidX Media3 (ExoPlayer, common) | Apache-2.0 |
| Jetpack Compose (UI, Material 3), AndroidX Activity | Apache-2.0 |
| JUnit 4 *(tests only, not in the APK)* | EPL-1.0 |
| org.json *(tests only, not in the APK)* | JSON License |

## Adapted source code

### Avee Open Player — 1.0.34 source release (Apache-2.0)

- Copyright 2019 Avee Player.
- Code reference: https://github.com/jhedev96/AveeOpenPlayer. The repository's README and file headers state the Apache License 2.0.
- Original classes:
  - `app/src/main/java/com/aveeopen/comp/Visualizer/Graphic/RenderState.java` (`setBlendMode` switch);
  - `app/src/main/java/com/aveeopen/comp/Visualizer/Elements/Segment/SegmentPathCircle.java` (circle bounds geometry and sample points).
- Adapted in `AveeVizBlendModes.kt` and `render/AveeVizCircleGeometry.kt`. These are **modified, not verbatim** files, rewritten for Eterno's GLES 3.0 premultiplied-alpha pipeline.
- Full licence: `licenses/APACHE-2.0.txt`.

**Limitations.** The published source is an old version (1.0.34). It does not establish how newer `.viz` effects behave, so Eterno's `.viz` import is an independent, approximate reconstruction. It is not a copy or a guaranteed match of any other app.

### GPUImage for Android — Gaussian blur filter (Apache-2.0)

- Copyright (C) 2018 CyberAgent, Inc.
- Source: https://github.com/wasabeef/android-gpuimage, file `library/src/main/java/jp/co/cyberagent/android/gpuimage/filter/GPUImageGaussianBlurFilter.java`.
- Adapted in `AveeGlesGaussianPass.kt`: the 9-tap Gaussian coefficients and the two-pass horizontal/vertical sampling, ported from GLES2 with straight RGB to GLES3 with premultiplied RGBA.
- Full licence: `licenses/APACHE-2.0.txt`.

## Fonts (`app/src/main/res/font/`)

| Family | Files | Copyright | Licence |
|---|---|---|---|
| Inter | `inter_*.ttf` | Copyright 2016 The Inter Project Authors (https://github.com/rsms/inter) | OFL-1.1 |
| Space Grotesk | `space_grotesk_*.ttf` | Copyright 2020 The Space Grotesk Project Authors (https://github.com/floriankarsten/space-grotesk) | OFL-1.1 |
| Anton | `anton_regular.ttf` | Copyright 2020 The Anton Project Authors (https://github.com/googlefonts/AntonFont.git) | OFL-1.1 |
| Bangers | `bangers_regular.ttf` | Copyright 2010 The Bangers Project Authors (https://github.com/googlefonts/bangers) | OFL-1.1 |
| Bebas Neue | `bebas_neue.ttf` | Copyright 2019 The Bebas Neue Project Authors (https://github.com/dharmatype/Bebas-Neue) | OFL-1.1 |
| Montserrat | `montserrat_black.ttf`, `montserrat_bold.ttf` | The Montserrat Project Authors (https://github.com/JulietaUla/Montserrat) | OFL-1.1 |
| Oswald | `oswald_bold.ttf` | Copyright 2016 The Oswald Project Authors (https://github.com/googlefonts/OswaldFont) | OFL-1.1 |
| Poppins | `poppins_bold.ttf` | Copyright 2020 The Poppins Project Authors (https://github.com/itfoundry/Poppins) | OFL-1.1 |
| Permanent Marker | `permanent_marker.ttf` | Copyright (c) 2010 by Font Diner, Inc. | **Apache-2.0** |

- All fonts come from the Google Fonts collection (https://github.com/google/fonts).
- The Montserrat, Oswald and Poppins files carry no embedded copyright metadata, so their notices above are taken from the Google Fonts `OFL.txt` of each family.
- The fonts are bundled with the app and are not sold on their own, which the OFL allows. They are not modified or renamed.
- Licence texts:
  - SIL Open Font License 1.1: `app/src/main/assets/licenses/OFL-fonts.txt`, `docs/licenses/OFL-Inter.txt`, `docs/licenses/OFL-SpaceGrotesk.txt`;
  - Apache License 2.0: `licenses/APACHE-2.0.txt` and `app/src/main/assets/licenses/APACHE-2.0.txt`.

## User files

`.viz` templates, images, logos and music that a user imports stay on the device. They are not licensed by, distributed with, or included in this repository or the APK.

## Contributions

Any future port of third-party code or assets needs a licence check and an entry in this file before it is merged. Code decompiled or extracted from other apps is not accepted.
