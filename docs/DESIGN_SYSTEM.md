# Eterno Design System (itens 541 e 565)

Fonte única da aparência do app. **Identidade atual: "Estúdio noturno"** (Design 1, aprovada pelo fundador em 21/11 depois do diagnóstico "parece genérico"): grafite quente (um traço de âmbar no preto), **uma cor de sinal — âmbar/sódio `#F8910E`** — para o ∞, a seleção e a ação principal, ciano `#58E5ED` só para áudio/beat. O violeta Nocturne/Iris e o degradê íris→ciano foram aposentados. Mudar o visual do app = mudar os tokens, não as telas. Código: `app/src/main/java/com/eterno/visualizer/ui/theme/`.

### Paleta (OKLCH, todos os pares de texto passam WCAG AA)

| Token | Hex | OKLCH | Uso |
|---|---|---|---|
| neutral-950 / Background | `#100B07` | 0.155 0.012 60 | fundo |
| neutral-900 / Surface | `#1A1511` | 0.200 0.012 60 | superfície |
| neutral-850 / Card | `#221D18` | 0.235 0.012 60 | cartão |
| neutral-800 / Elevated | `#2D2823` | 0.280 0.012 60 | elevado, pressionado |
| neutral-700 / Border, Track | `#423C37` | 0.360 0.012 60 | bordas |
| neutral-400 / Muted | `#96918D` | 0.660 0.008 60 | texto secundário (5,4:1 no cartão) |
| neutral-50 / Text | `#F9F4F0` | 0.970 0.008 60 | texto (17,9:1 no fundo) |
| amber-300 / AccentSoft | `#FFBA70` | 0.85 0.13 62 | texto selecionado, foco |
| amber-500 / Accent | `#F8910E` | 0.75 0.17 62 | ∞, ação principal, seleção (8,4:1) |
| amber-600 / AccentPressed | `#E07B00` | 0.68 0.17 62 | pressionado |
| Live | `#58E5ED` | 0.85 0.12 200 | só áudio/beat |

Aviso (`#EACC56`) é vizinho do âmbar: aviso sempre com ícone + texto.

### Tipografia
Space Grotesk (títulos, wordmark ETERNO) + Inter (interface), ambas SIL OFL (`docs/licenses/`), com algarismos tabulares (`tnum`) para tempo, ms e %. Escala 1,2, base 15 sp.

### Gramática (Design 1)
- Sem degradê, brilho ou texto em degradê no chrome; cor e luz ficam no vídeo e na arte (hero).
- Âmbar sólido só na ação principal e na seleção; selos e ícones de cartão ficam em superfície escura com ícone âmbar.
- Grupos sem numeração "01/02" (não são sequência); títulos de seção em caixa normal, sem caixa-alta espaçada.
- Um momento orquestrado por tela (o hero do Início); nada de entrada animada em cada seção.

## Tokens

| Grupo | Arquivo | Tokens |
|---|---|---|
| Cor | `Color.kt` (`EternoColors`) | Background, Surface, Card, Elevated, Selected, SuccessSurface, Overlay, Scrim · Divider, Border, Track · Accent, OnAccent, Text, Muted · Success, Live, Warning, Caution, Error |
| Tipografia | `Type.kt` (`EternoTypography`) | headlineLarge, titleLarge, titleMedium, bodyLarge, bodyMedium, labelLarge (fonte do sistema; fonte SIL OFL entra no item 557) |
| Espaçamento | `Spacing.kt` (`EternoSpacing`) | Xs 4 · Sm 8 · Md 12 · Lg 16 · Xl 24 · TouchTarget 48 dp |
| Raio | `Motion.kt` (`EternoRadius`) | Small 8 · Medium 14 · Large 22 · Pill |
| Elevação | `Motion.kt` (`EternoElevation`) | Flat 0 · Raised 1 · Overlay 3 · Modal 6 dp |
| Movimento | `Motion.kt` (`EternoMotion`) | Fast 120 · Medium 220 · Slow 360 ms · Standard / Emphasized |
| Ícones | `Icons.kt` (`EternoIcons`) | família vetorial própria, grade 24 dp, traço 1,8, pontas redondas: Home, Music, Create, Projects, Export, Play, Pause, Search, More, Back, Chevron, Save, Share, Infinity, Waveform, Visual, Rhythm, Effects, Content, Image, Check |
| Haptics | `Haptics.kt` (`EternoHaptics`) | tick (snap, chips) · confirm (ação concluída) · reject (erro) |

## Componentes vivos (itens 548 e 555, 0.9.9.0)

`ui/components/EternoAlive.kt` traz a identidade do Lyrics Studio para o app inteiro. Use estes componentes em vez de recriar o visual na tela:

| Componente | Uso |
|---|---|
| `EternoBrush.Signature` / `Edge` / `Hairline` | degradê íris→ciano (ação principal, seleção), borda de cartão ativo, linha fina sobre barras |
| `Modifier.pressable` | todo toque em cartão/botão: encolhe e volta com mola; `haptic = true` só em chips e abas |
| `Modifier.enterStagger(i)` | entrada escalonada; só os 8 primeiros itens animam |
| `GlowCard`, `SignatureButton`, `GhostButton`, `EternoChip`, `SignatureBadge` | cartão, ação principal, ação secundária, filtro, selo com ícone |
| `LiveBars`, `SignatureProgress` | algo tocando (ciano = áudio), progresso de exportação |
| `StudioXyPad` | pad interativo 2D (Energia × Caos) em tokens `Accent`/`Live`/`Border` |
| `EternoEmptyState(EmptyArt.…)` | toda tela vazia (projetos, busca, exportações, músicas) |
| `eternoSliderColors()`, `eternoSwitchColors()` | sliders e switches de todos os editores |

Animação sempre com `rememberReducedMotion()` respeitado: com as animações do Android desligadas, tudo fica estático.

## Regras (guia de estilo, item 565)

**Certo**
- Cores de interface sempre por `EternoColors.*`.
- Item selecionado: fundo `Selected` (ou `Accent` em chips) e texto `OnAccent` sobre `Accent`.
- Texto de erro em `Error`; aviso em `Warning`; observação em `Caution`; ok em `Success`.
- Área de toque mínima de `EternoSpacing.TouchTarget` (48 dp).
- Animações com `EternoMotion` (durações e curvas), haptics só via `EternoHaptics`.
- Rótulos em português claro; termo técnico explicado no toque longo (item 558).

**Errado**
- `Color(0xFF…)` solto numa tela de editor. (Exceção: cores que são do visual —
  paleta de templates, miniaturas, artes de marca — ficam na lista permitida do
  `DesignSystemContractTest`.)
- Duas tonalidades parecidas para a mesma função (ex.: três vermelhos de erro).
- Ícone raster pixelado ou emoji/símbolo de texto como ícone; usar `EternoIcons` (item 546).
- Animação com duração inventada na tela.

## Proteção

`DesignSystemContractTest` falha o CI se aparecer `Color(0x…)` novo nos arquivos
de interface do editor fora da lista permitida.
