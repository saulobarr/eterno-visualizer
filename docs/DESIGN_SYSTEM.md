# Eterno Design System (itens 541 e 565)

Fonte única da aparência do editor. **Identidade atual: "Nocturne / Iris"** (direção de arte aprovada pelo fundador em 15/11): grafite e azul-petróleo escuros, violeta `#AC94FF` só para a marca ∞, seleção e ação principal, ciano `#70E7EC` só para áudio/beat. O dourado foi aposentado como cor da interface. Mudar o visual do app = mudar os tokens,
não as telas. Código: `app/src/main/java/com/eterno/visualizer/ui/theme/`.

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
