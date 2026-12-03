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
- **Rodada 2 (dez/2026): 1ª geração natalina APROVADA no Redmi** ("em movimento ficou muito melhor que nas imagens"; adorou as velas animadas). Não apagar nenhum template aprovado: refinar, criar variantes. Oportunidades: riqueza dos cenários, acabamento dos personagens, **tipografia**, dinamismo e diversidade estética (vintage, VHS, CRT, Super 8, rádio, trem, NY).
- Régua nova para templates NOVOS (pesos: direção 25, elementos 20, tipografia 20, composição 15, animação 15, acabamento 5): < 7 reprova, 8 = mínimo para entregar, meta 9,5. Não vale retroativamente para os aprovados.
- Aprovado no Redmi: primeira versão do Eterno Beta (PR #127), exportação longa por loop.
- Pedido (dez/2026): tolerância zero a AI slop, nada de clip-art, dourado contido, tipografia legível, cenas vivas.
- Notas da última revisão (preview, antes do Redmi): Santa 6,5 · Lareira 7 · Vila 6,5. Próximo salto de qualidade está na arte (rosto/mãos do Papai Noel, textura de tecido, árvore com mais variação de verde e ornamentos), não em mais efeitos.

## Interface (erros que custaram teste no Redmi)
- **Crash nos templates com filtro (1.3.0):** a prévia `GLSurfaceView` chama o relógio na thread do GL; o relógio lia o ExoPlayer → `IllegalStateException: Player is accessed on the wrong thread` (Media3 1.10 lança por padrão). Regra: renderizador fora da thread principal só lê snapshot (`AmbientPlayback.sample()` na UI + `estimatedPositionUs()`), e todo `onDrawFrame` tem try/catch que avisa em vez de derrubar o app. Teste `AmbientPreviewThreadingTest`.
- **Texto preto invisível:** o `LocalContentColor` padrão do Material3 é preto; tela sem `Surface` herdava preto no fundo escuro. Correção na raiz: `EternoTheme` fornece `LocalContentColor = EternoColors.Text` e a tela do Ambient usa `Surface(contentColor=Text)`. Teste `themeProvidesLightTextByDefault`. Em telas novas: nunca `Color.Black` em texto de interface.
- Interface organizada em abas Templates · Cena · Texto · Efeitos · Música · Exportar, seções recolhíveis (`AmbientSection`), modo Simples/Avançado, desfazer/refazer (`SettingsHistory`, sliders viram um passo).

## Música e exportação dinâmica
- Tudo é playlist (`AmbientTrack`); arquivo único mixado = 1 faixa + marcadores "0:00 Título". Rascunhos v1/v2 migram o áudio antigo para 1 faixa (sem ligar destaque nem lista automática).
- `AmbientPlaylistAudio`: decodifica faixa a faixa → 44,1 kHz estéreo (resampler com fase contínua) → volume/fades → um encoder AAC → spool em disco (teto subiu para 320 MiB: 1 h a 192 kbps passa de 64 MiB). Faixa única sem edição: cópia AAC sem recodificar.
- Destaque da música atual (`AmbientHighlight`): prévia usa o relógio do player (mesma base do MP4). Exportação **segmentada** (`AmbientExportPlan`): por música 1 s de entrada + 1 loop com a música destacada, repetido até o fim da faixa; cada seção num encoder novo (keyframe garantido), loop renderizado a partir da fase em que a faixa começa (cena contínua entre músicas); verifica csd-0/csd-1 iguais entre seções.
- Forma de onda: ~600 pontos por busca (seek) em vez de decodificar 1 h inteira.
- Barra de progresso dentro da faixa NÃO pode estar no loop (muda a cada quadro) — fica fora até existir composição de texto por GPU.

## Tipografia
- 11 fontes OFL em `assets/ambient/fonts` (+ licenças). Fontes com Reserved Font Name vão **sem modificação** (subset conta como modificação); as demais com subset latino.
- Presets (`AmbientTypePreset`) mudam só o texto, nunca a cena. Cada template tem identidade própria (Santa = Editorial, Lareira = Caligrafia, Vila = Serifa vintage). Rascunhos anteriores mantêm as fontes do sistema.
- `tools/ambient/preview.py` desenha com as fontes reais (eixo wght), espaçamento, brilho, contorno, divisores e destaque.

## Rejeitado
- Descompilar ou copiar o Avee / AVRX.apk.
- Robolectric com gráficos nativos para render no JVM (download/rede bloqueados no ambiente; não contornar).
- Templates que são só variação de cor; partículas como círculos coloridos sem comportamento físico.

## Rodada 3 (dez/2026) — fundador aprovou 1.2.0
- Pedidos: interruptor claro para desligar o destaque amarelo; **tela cheia no editor** (a barra de navegação do celular cobria os controles); **projetos salvos sozinhos** com nome "Eterno NN"; o studio deixou de ser "Beta" (agora "Ambient Studio").
- Feito: `AmbientProjectStore` (um JSON por projeto, gravação atômica, rascunho antigo vira "Eterno 00"), biblioteca de projetos ao abrir, autosave com debounce + ao sair; `WindowInsetsControllerCompat` esconde as barras só no editor (deslize mostra por um instante).
- Filtros em GPU (`AmbientFilterPass`, um shader, 13 looks): mesmo código na exportação (substituiu o blit) e na prévia (`GLSurfaceView` só quando há filtro; sem filtro fica o Canvas aprovado). Ruído semeado pelo quadro dentro do loop → filtro também sem emenda. Modo confortável remove cintilação.
- 5 templates novos com filtros (VHS, CRT, Super 8, Vintage 50s, Golden) ficaram entre 7,0 e 7,5 → marcados "LAB · em refinamento" (`AmbientCatalog.LAB`), não como prontos.
- Carimbo (data de câmera) vai no canto inferior esquerdo: no topo colidia com marca/título.

## Notas por rodada (preview, antes do Redmi)
- R1: Santa 6,5 · Lareira 7 · Vila 6,5. R2 (tipografia + destaque): Santa ~7,0 · Lareira ~7,2 · Vila ~7,2.
- R3 (LAB): CRT 7,5 · Vintage 50s 7,3 · Golden 7,3 · VHS 7,0 · Super 8 7,0. O teto atual é a arte vetorial; o próximo salto para ≥ 8 é arte pintada/rasterizada e composições exclusivas (não reaproveitar a mesma sala).

## Rodada 4 (dez/2026) — template de artista, barras, 3 h
- **Corte em 40 min:** não era limite no código, era duração de metadados de MP3 VBR. Regra: duração de áudio = varrer amostras do extractor até o último timestamp (`AmbientPlaylistAudio.durationUs`); decodificar até EOF; vídeo dura o que o áudio dura (`audioEnd`), teto `MAX_TOTAL_US` = 3 h.
- **Nomes/títulos só na aba Texto** (`AmbientSongNamesSection`). Linhas de capítulo ficam em estado local enquanto se digita; só linhas válidas viram marcadores (antes as incompletas sumiam = "caixa bugada").
- **Barras de música:** `AmbientSpectrumAnalyzer` (Hann 2048, salto = 44100/30, 48 bandas log 40 Hz–12 kHz, inclinação +3 dB/oitava acima de 1 kHz, ataque rápido/queda suave) → `AmbientSpectrumTimeline` (1 byte por banda por quadro, cache em disco por conteúdo da playlist). Prévia e MP4 leem o mesmo quadro (posição × 30). Prévia usa intervalo 0 (o player não toca intervalos); exportação usa `gapMs`.
- Barras mudam a cada quadro → **sem reaproveitar loop**: `writeFull` desenha todos os quadros direto no muxer final com o áudio intercalado. `encodeFrames` é o único laço de encoder (loop e completo usam o mesmo, com um `AmbientVideoSink`).
- **Câmera** (`AmbientCamera`): escala ≥ 1 cobre deslocamento + giro (teste garante que nunca aparece a borda); uma volta por loop; texto e barras ficam fora da transformação.
- **Borda suave** (`AmbientElement.fade`): `saveLayer` + gradientes `DST_OUT` no espaço do sprite. Foto comum de artista funciona sem recorte.
- Template Artist Christmas Album: nota 8,0 na revisão (com a silhueta de exemplo; com foto real deve subir). Pontos fracos: miolo vazio entre lista e foto, sinos cortados no topo de propósito.

## Rodada 4b — barras automáticas e 280 min
- Barras "Automático" (`AmbientBarsAuto`): função pura da fase do loop com ciclos inteiros (ondas + batida com batidas inteiras por loop) → reaproveitam o loop na exportação. Só o modo "Música (ao vivo)" força `writeFull`.
- Sem áudio + "Igual à playlist" (`PLAYLIST_LENGTH`): a playlist dá o tempo (destaque, barras ao vivo) sem trilha de áudio no MP4.
- MP4 > 4 GB: Android 11+ usa o limite do sistema de arquivos (co64); Android ≤ 10 para em 4 GB → `bitrateFor(width, duração)` reduz o bitrate só lá. Cartão FAT32 ainda limita a 4 GB em qualquer versão.

## Próximos passos conhecidos
- Moldura física de TV editável por cima do CRT (precisa de passe de sobreposição depois do filtro).
- Templates Deluxe (meta ≥ 8): arte rasterizada pintada (personagem, tecidos), mais camadas de profundidade, fumaça de chaminé, cortinas com movimento.
- Arrastar e soltar na playlist (hoje: subir/descer e seleção múltipla).
- Undo/redo e "salvar como template" no Ambient Studio.
- 9:16 e 1:1 (o espaço de design ainda é 16:9 fixo).
- Destaque da música atual exige exportação por segmentos (o loop único não pode mudar de texto).
- Playlist Studio (várias faixas, timestamps, capítulos para o YouTube).
