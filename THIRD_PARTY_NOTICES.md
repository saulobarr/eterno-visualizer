# Third-party open-source techniques used by Eterno Studio

This file documents source-code techniques adapted for the experimental
native .viz renderer. It is **not** an assertion of source compatibility
with every Avee v10 template.

## Avee Open Player — 1.0.34 source release

- Copyright 2019 Avee Player.
- Code reference: https://github.com/jhedev96/AveeOpenPlayer
- Original classes:
  - `app/src/main/java/com/aveeopen/comp/Visualizer/Graphic/RenderState.java`
    (`setBlendMode` switch).
  - `app/src/main/java/com/aveeopen/comp/Visualizer/Elements/Segment/SegmentPathCircle.java`
    (circle measured-bounds geometry and sample points).
- License: Apache License, Version 2.0. See `licenses/APACHE-2.0.txt`.
- The Kotlin `AveeVizBlendModes` and `AveeVizCircleGeometry` are
  modifications/adaptations to Eterno's GLES 3.0 premultiplied-alpha pipeline;
  these files are **not verbatim** copies of the original classes.

**Version limitation:** The published source is Avee 1.0.34 and may not
include v10 scene effects or their newer implementation. In particular, the
newer template's `AudioProvider`, `BlurEffect`, `RgbSplitEffect`,
`MotionBlurEffect` and `MaskImage` semantics are **not** established by
this old codebase. We must not claim perfect parity based on the license
or source availability alone.

## GPUImage for Android — Gaussian filter

- Copyright (C) 2018 CyberAgent, Inc.
- Source repository:
  https://github.com/wasabeef/android-gpuimage
- File: `library/src/main/java/jp/co/cyberagent/android/gpuimage/filter/GPUImageGaussianBlurFilter.java`
- License: Apache License, Version 2.0. See `licenses/APACHE-2.0.txt`.
- Adaptation: 9-tap Gaussian coefficients and two-pass horizontal/vertical
  sampling in `AveeGlesGaussianPass.kt`, adapted from GLES2 with straight
  RGB to GLES3 with premultiplied RGBA and reusable FBO textures.

GPUImage is an **effects/filter reference**. It is not the Avee visualizer
engine. Eterno reuses the permissively licensed filtering technique, not its
app shell or build setup. This adaptation remains an approximation for
Avee's multistage colored `BlurEffect` until validated against source frames.

## Source template and media

The user supplied their `Template_Aveeplayer.viz` to test/import. The
embedded PNG/JPEGs in the template are **not** automatically Apache-2.0
licensed by these third-party source projects. Eterno imports and displays
the user's assets from the original ZIP and does not distribute those assets
as library examples or inside the signed Beta APK.

## License terms

The corresponding full Apache License 2.0 is reproduced in
`licenses/APACHE-2.0.txt`. Retain notices if these ports are redistributed.


## Eterno Studio V2 — código novo
Os shaders de pós-processamento, efeitos de transição, geometria de 3DBOX, algoritmo de ritmo, sistema de temas, cache e spool de exportação desta iteração foram implementados no próprio repositório, sem copiar pacote externo. Licenças de código aberto da base anterior continuam documentadas no diretório `licenses/` e em avisos anteriores. Novas dependências externas de efeitos não foram adicionadas nesta iteração. Qualquer port futuro exige verificação de licença e atribuição antes do merge.

## Fontes do Ambient Studio (SIL Open Font License 1.1)

Embutidas em `app/src/main/assets/ambient/fonts/`, obtidas do repositório oficial `github.com/google/fonts` (diretório `ofl/`). O texto completo da licença de cada família está em `app/src/main/assets/ambient/fonts/licenses/` (também empacotado no APK) e em `licenses/OFL-1.1.txt`.

| Família | Arquivo | Copyright | Modificação |
|---|---|---|---|
| Playfair Display | playfair_display.ttf | The Playfair Display Project Authors | original (Reserved Font Name) |
| Libre Baskerville | libre_baskerville.ttf | The Libre Baskerville Project Authors | original (Reserved Font Name) |
| Berkshire Swash | berkshire_swash.ttf | Brian J. Bonislawsky (Astigmatic) | original (Reserved Font Name) |
| Abril Fatface | abril_fatface.ttf | TypeTogether | original (Reserved Font Name) |
| DM Serif Display | dm_serif_display.ttf | Adobe / Colophon | original (Reserved Font Name) |
| Cinzel Decorative | cinzel_decorative_bold.ttf | Natanael Gama | original (Reserved Font Name) |
| Cinzel | cinzel.ttf | The Cinzel Project Authors | subset latino (sem nome reservado) |
| Cormorant Garamond | cormorant_garamond.ttf | The Cormorant Project Authors | subset latino (sem nome reservado) |
| Great Vibes | great_vibes.ttf | The Great Vibes Pro Project Authors | subset latino (sem nome reservado) |
| Oswald | oswald.ttf | The Oswald Project Authors | subset latino (sem nome reservado) |
| Bodoni Moda | bodoni_moda.ttf | The Bodoni Moda Project Authors | subset latino (sem nome reservado) |

As fontes não são vendidas isoladamente; estão empacotadas no aplicativo, o que a OFL permite. Fontes com Reserved Font Name são distribuídas sem nenhuma modificação.
