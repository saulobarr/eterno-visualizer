# Eterno Design System (itens 541 e 565)

Fonte única da aparência do editor. Mudar o visual do app = mudar os tokens,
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
| Haptics | `Haptics.kt` (`EternoHaptics`) | tick (snap, chips) · confirm (ação concluída) · reject (erro) |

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
- Ícone raster pixelado; usar vetor (item 546).
- Animação com duração inventada na tela.

## Proteção

`DesignSystemContractTest` falha o CI se aparecer `Color(0x…)` novo nos arquivos
de interface do editor fora da lista permitida.
