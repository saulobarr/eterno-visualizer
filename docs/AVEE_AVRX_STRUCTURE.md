# Estrutura do Avee Player (AVRX) — o que o app de origem realmente faz

Levantado em 22/11 a partir de `AVRX.zip` (o mod do Avee Player que o fundador usa para
exportar os `.viz`), de `exem.viz` / `visualizer_19(2).viz` e do parser que já existe no
Eterno (`AveeCompositionGraph`, `AveeVizAudioRouter`, `AveeGlesBarsPass`).

Serve para responder uma pergunta só: **por que o anel/barras de referência bate forte e o
nosso ficava fraco?** A resposta está nos `AudioProvider`, não no desenho.

## 1. O que vem dentro de `AVRX.zip`

```
AVRX.zip
└── AVRX.apk
    ├── res/raw/visualizer_0..17.json   18 presets de fábrica (mesmo formato do .viz)
    ├── res/raw/*.frag, *.vert          só os efeitos de pós: blur, blurh/blurv, fxaa,
    │                                   rgb split, fisheye, motion blur, buffer
    └── (sem shader de bars)            o desenho das barras é feito em código/GL_LINES,
                                        não há fragment shader de spectrum no APK
```

O `.viz` exportado é um **zip** com `scene.json` + as imagens usadas (PNG) e, às vezes, um
`visualizer_NN.json` extra. Exemplo real (`exem.viz`): `scene.json` (790 KB), 20 PNGs e
`visualizer_88.json`.

## 2. Esquema do `scene.json`

```
{ "ver": 10, "template": 14, "objType": "Root",
  "compositions": [ { "objType": "Composition", "_name": "Composition",
                      "v": "...", "introBlendMode": "...", "introFadeDuration": 0.5,
                      "elements": [ ... ] } ] }
```

- `compositions[0]` é a cena; as outras são texturas/recortes referenciados por `img`.
- Cada elemento tem `objType` (tipo), `_id`, `_name`, `tag` e **as propriedades embrulhadas**:

```
"scale": { "v": "0.370000 0.370000", "t": "f2 0.0 2.0", "o": 8, "tag": "0_general" }
            valor                      tipo + faixa      ordem   grupo da UI
```

Tipos vistos: `b` (bool), `f` (float), `f2` (par), `i` (int), `sel` (lista fixa),
`ptxt` (texto), `crgba` (cor, `-1` = automático), `mvarf` (`Constant 0.0 1.0`,
`TotalTime ...` = animação), `_child` (sub-objeto com as próprias propriedades), `img`.

Tipos de nó vistos nos presets e no `.viz`: `Root`, `Composition`, `Image`, `Text`, `Bars`,
`AudioProvider`, `AppLogo`, `Particles`, `3DBox`, `DummyElement`, `ColorCorrection`,
`BlurEffect`, `MotionBlurEffect`, `RgbSplitEffect`, `MirrorEffect`, `LiquifyEffect`,
`GodraysEffect`. (`3DBox` é um cubo/plano cuja textura é **outra composição**:
`TargetImage = "composition:2"`.)

## 3. O nó `Bars` (o spectrum)

| propriedade | exemplo (`exem.viz`) | o que é |
|---|---|---|
| `ShapePath` | `Circle` | caminho onde as amostras são distribuídas: `HorizontalLine`, `Circle`, `SidedPolygon`, `Letter`, `MultiLetter` |
| `Segment1` / `Segment2` | `Line` / `None` | renderizador de cada segmento: `None`, `Bars`, `Line`, `SharpBars`, `RoundBars` |
| `scale` | `0.37 0.37` | tamanho do caminho |
| `heightScale` | `0.95` | altura máxima da amostra |
| `minHeightScale` / `maxHeightScale` | `0.009` / `1.0` | piso e teto da altura |
| `softness` | `0` | borrão do traço |
| `audioProviderIndex` | `1..6` | qual `AudioProvider` alimenta este nó |
| `reactionDelay` / `reactionAccumulatedDelay` | `0..1` / `0..3` | atraso por quadro (camadas "fantasma") |
| `Segment1.colorFrom/colorTo` | `-1` | cor do traço (`-1` = automático) |
| `Segment1.barHeightMultiplier` | `1` | multiplicador da altura |
| `Segment1.fixedHeight` | `0` | altura fixa (sem áudio) |
| `Segment1.mirror` / `flipEveryOther` | `0` / `0` | espelhar / alternar o lado |

**Não existe "número de barras" no nó.** A contagem vem do `AudioProvider.sampleOutCount`.

## 4. O nó `AudioProvider` (é aqui que mora a intensidade)

| propriedade | valor no `.viz` principal | valor nas camadas de eco |
|---|---|---|
| `sampleProvider` | `Spectrum2` | `Spectrum2` |
| `sampleOutCount` | **300** | 300 |
| `lowerHz` / `higherHz` | **20 / 480** | 48 / 480 |
| `hzLinearFactor` | 1 (espaçamento linear em Hz) | 1 |
| `smooth` | **0.563** | **2.5** |
| `filterRadius` / `filterStrength` | **1 / 0.1** | **5 / 0.1** |
| `outputMultiplier` | 1 | 1 |
| `audioDurationMs` | 200 | 200, 151, 131, 121, 110, 100 |
| `beatSmooth` | 0.123 | 0.123 |
| `beatRangeBarFirst/Last`, `beatRangeValueLower/Higher` | 0 / 1, 15 / 8000 | idem |

Leitura: o anel principal **só escuta 20–480 Hz** (bumbo, baixo, corpo do kick), com
**suavização quase nula** (`smooth` 0.56, filtro de raio 1) e piso de altura de 0,9% —
ou seja, 300 traços finos que **disparam junto com o bumbo**. As outras seis camadas usam a
mesma faixa com `smooth` 2.5 e filtro de raio 5 (nuvem macia) e entram com atraso de
100 a 200 ms, o que dá o aspecto "redondo".

O `exem.viz` tem **7 nós `Bars`**: 6 em `Circle`/`Line` (as camadas atrasadas) e 1 em
`SidedPolygon` com `scale 0.5` e `heightScale 0` (moldura parada).

## 5. O que o Eterno já faz e o que falta

Já implementado e conferido com esses arquivos:

- `AveeCompositionGraph` lê `compositions[].elements[]` e resolve `{v,t,o,tag}`.
- `AveeVizAudioRouter` respeita `sampleOutCount`, `lowerHz`, `higherHz`, `smooth`,
  `outputMultiplier`, `freqShift`, `repeatSamples` de cada provider.
- `AveeGlesBarsPass` desenha `Bars` + `ShapePath = Circle` + `Segment1 = Line`
  (raio, gap, `minHeightScale`, `heightScale`, `barHeightMultiplier`, `fixedHeight`,
  `mirror`, `flipEveryOther`, cores).

Diferenças que explicam a intensidade menor (não são bugs do desenho):

1. **Resolução na faixa do bumbo.** Nosso `AudioAnalyzer` entrega 64 bandas **log**
   de 20 Hz a 20 kHz; 20–480 Hz cabe nas primeiras ~10 bandas, e reamostrar 300/64
   pontos dessa faixa interpola poucos valores reais. O Avee parte do FFT/PCM bruto.
2. **Camadas atrasadas.** O `.viz` empilha 6 cópias com 100–200 ms de atraso; o Premium
   desenha uma forma só.
3. **`softness`** (borrão do traço) não é aplicado.

## 6. O que o Premium copiou do reference (22/11)

O `SpectrumPremiumShader` segue a regra do fundador — só o par de orelhas, sem anel — mas a
**altura agora vem da mesma tabela do Avee**, não de uma média do espectro inteiro:

- `uLowHist` (`BeatSyncCore.lowSpectrogram`, já existente no app): **96 barras lineares em
  Hz de 52,5 a 276 Hz**, tilt **+5,4 dB/oitava**, suavização gaussiana de 9 barras
  (sigma 1,4) e follow de 33 ms.
- As **4 capturas** do `.viz` (100, 131, 151 e 200 ms) viraram **4 camadas de orelha**: a
  viva (row 0) e três fantasmas com 40%, 26% e 16% do brilho. Como cada camada tem a sua
  própria altura e inclinação, num ataque a orelha viva puxa à frente e o rastro segue; em
  nota sustentada as quatro se empilham numa forma só — exatamente o comportamento dos
  anéis atrasados.
- `refLevel()` lê a tabela com o mesmo peso por hertz do reference (mais grave primeiro) e
  cai para as 64 bandas log só quando não há histórico (`uHasLow`).
- O kick/beat (`0,55·kick + 0,55·beat + 0,20·intensidade`) continua entrando como
  empurrão imediato, porque o reference puro é atrasado em 100 ms e perderia o soco.

O que **não** foi copiado, de propósito: a geometria de 300 linhas no círculo (o fundador
quer só duas orelhas), `softness` (é 0 no `.viz`) e as camadas extras de `reactionDelay`.
