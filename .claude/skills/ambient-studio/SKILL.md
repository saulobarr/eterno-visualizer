---
name: ambient-studio
description: Método, arquitetura e lições do Ambient Studio (Eterno Beta: playlists longas, cenas natalinas em camadas, exportação por loop). Use antes de criar ou mudar templates, elementos, partículas, luzes, arte ou a exportação do Ambient Studio.
---

# Ambient Studio — como trabalhar aqui

Caso de uso real: canal **Skyloom** (playlists natalinas de até 60 min). O vídeo precisa parecer produto comercial, ser legível e exportar rápido no Redmi.

## Arquitetura (o que existe e onde)
- `AmbientBetaScene.kt` — `AmbientConfig` (rascunho JSON v2; v1 continua abrindo), `AmbientPainter` (Canvas, espaço de design 1600×900, 16:9), `AmbientText` (lista legível).
- `AmbientElements.kt` — modelo: `AmbientElement` (sprite/proc, pivô, animação), `AmbientLights`, `AmbientParticleLayer`; JSON com limites; `AmbientEdit` (operações de camada, testadas).
- `AmbientMotion.kt` — **toda** a matemática de movimento, pura e testável (pose de elemento, sinos, luzes, partículas). Preview, exportação e a ferramenta de revisão usam a mesma função.
- `AmbientCompositor.kt` — desenha a composição v2: fundo → partículas traseiras → elementos → luzes → partículas do meio → sobreposição (escurecer, vinheta, grão) → texto → partículas frontais. `AndroidAmbientSprites` é o cache de sprites (o compositor nunca recicla sprites).
- `AmbientChristmas.kt` — templates 06–08 (Santa, Lareira, Vila); posições de luzes calculadas com `mapPoint` a partir das coordenadas do SVG, nunca à mão.
- `AmbientBetaExport.kt` — renderiza **só o loop** (closed GOP, 1 keyframe/s), depois remultiplexa o loop até o fim do áudio ou da duração escolhida. Nunca trocar por renderização quadro a quadro de 1 h.
- `AmbientEditorPanels.kt` — painéis Elementos / Partículas / Luzes.

## Arte (sprites)
- Fontes vetoriais em `tools/ambient/art/*.svg`; geradores procedurais `gen_pine.py` (guirlanda, árvore) e `gen_village.py` (vila + posições das janelas).
- `python3 -I tools/ambient/rasterize.py [nomes]` → PNG com transparência e **grão de impressão** dentro do alfa (tira o aspecto de clip-art vetorial). Tamanhos em `SIZES` (mantenha sprites pequenos pequenos: o APK carrega tudo).
- Estilo: ilustração editorial de cartão vintage. Volume por degradê, luz quente de um lado e fria do outro, paleta contida (champanhe, não dourado berrante).
- **cairosvg não aplica clipPath de forma confiável** — não use clip para luz de borda; pinte o volume no degradê da própria forma.

## Revisão visual obrigatória (antes de mostrar ao fundador)
1. `./gradlew --no-daemon -q :app:testDebugUnitTest --tests '*AmbientFramePlanExportTest*'` → planos de quadro em `app/build/ambient-preview/` (a matemática do app).
2. `python3 -I tools/ambient/preview.py <pasta>` → quadros JPG com os mesmos sprites e a mesma ordem de camadas. Abra e avalie como designer e como espectador do YouTube (nota 0–10, sem autoaprovação).
3. Limite honesto: o preview não é o Skia do Android (fontes DejaVu no lugar de serif/sans do Android). Teste final é no Redmi.

## Regras que já custaram retrabalho
- **Loop sem emenda:** só períodos que dividem o loop (ciclos inteiros). `AmbientChristmasTest` compara u=0 com u→1 para elementos, luzes e partículas.
- Partículas que caem/sobem só "dão a volta" **fora da tela** (spawn com margem); nada de fade no meio do quadro.
- Badalada (CHIME) começa e termina em zero; dois sinos sempre com fase/velocidade diferentes.
- Lista de faixas: **um tamanho para a lista inteira**, mínimo legível `AmbientText.MIN_SIZE`; se não couber, avisar o usuário, nunca encolher linha por linha.
- Luzes grandes (raio > 30) são só brilho, sem "miolo" desenhado (o miolo caiu em cima do rosto do Papai Noel).
- Camada de chão/neve na frente esconde base de árvore e postes: ordem e Y do pivô importam.
- Sem alocação por quadro no compositor (arrays de trabalho como membros).
- 4K desligado por memória (Canvas por software, 4 bitmaps 4K ≈ 130 MB). 1440p só se o encoder AVC declarar o tamanho.

## Decisões e feedback do fundador
- Aprovado no Redmi: primeira versão do Eterno Beta (PR #127), exportação longa por loop.
- Pedido (dez/2026): tolerância zero a AI slop, nada de clip-art, dourado contido, tipografia legível, cenas vivas.
- Notas da última revisão (preview, antes do Redmi): Santa 6,5 · Lareira 7 · Vila 6,5. Próximo salto de qualidade está na arte (rosto/mãos do Papai Noel, textura de tecido, árvore com mais variação de verde e ornamentos), não em mais efeitos.

## Rejeitado
- Descompilar ou copiar o Avee / AVRX.apk.
- Robolectric com gráficos nativos para render no JVM (download/rede bloqueados no ambiente; não contornar).
- Templates que são só variação de cor; partículas como círculos coloridos sem comportamento físico.

## Próximos passos conhecidos
- Undo/redo e "salvar como template" no Ambient Studio.
- 9:16 e 1:1 (o espaço de design ainda é 16:9 fixo).
- Destaque da música atual exige exportação por segmentos (o loop único não pode mudar de texto).
- Playlist Studio (várias faixas, timestamps, capítulos para o YouTube).
