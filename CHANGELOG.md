# Changelog — Eterno Studio

Mudanças técnicas registradas em ordem cronológica, separando código, CI e teste real no dispositivo.

## [1.4.1 · barras automáticas, exportação com/sem áudio, até 280 min] — 2026-12-03

- **Barras automáticas (não ao vivo):** em Efeitos → Barras de música → Movimento: "Automático". As barras se movem sozinhas, sem depender do áudio (ondas suaves + batida), com velocidade, energia, batida, ritmo (BPM) e "Variar padrão". Fecham o loop sem emenda, então a exportação continua rápida (reaproveita o loop). "Música (ao vivo)" continua como antes.
- **Exportar com ou sem áudio:** escolha clara "Com áudio / Sem áudio (só imagem)". Sem áudio, a duração pode ser "Igual à playlist" (mantém destaque e barras ao vivo no tempo certo) ou fixa.
- **Até 280 minutos** (com e sem áudio; opções sem áudio de 240 e 280 min). Cache de áudio subiu para 512 MiB. No Android 10 ou anterior o gravador de MP4 para em 4 GB (fonte: AOSP MPEG4Writer android-10); nesses aparelhos vídeos muito longos recebem bitrate menor para não serem cortados. Android 11+ segue o limite do armazenamento.
- Testes: 561. **Não testado no Redmi.**

## [1.4.0 · Ambient Studio: template de artista, barras de música, exportação até 3 h] — 2026-12-01

- **Exportação cortada em 40 min (relato do fundador):** a duração vinha dos metadados do arquivo, que em MP3 VBR podem estar muito errados. Agora a duração é medida percorrendo o áudio até o último quadro, a mixagem decodifica até o fim do arquivo e o vídeo dura o que o áudio realmente dura. Limite total: **3 horas** (com e sem áudio; opções sem áudio de 2 h e 3 h). Aviso quando a playlist passa de 3 h.
- **Nomes das músicas só na aba Texto:** a caixa de nome saiu da aba Música. Na aba Texto: um campo por música, ou capítulos "tempo + nome" para um arquivo único (linhas incompletas não somem mais enquanto se digita), e os timestamps com botão de copiar.
- **Barras de música** (prévia = MP4): o áudio é analisado uma vez (FFT, 48 faixas de 40 Hz a 12 kHz, 30 quadros/s, cache em disco) e as barras seguem a música. Estilos Barras, Espelhadas, Arredondadas, Pontos e Linha; cor, quantidade, altura, sensibilidade, opacidade, brilho, reflexo, posição. Com barras, a exportação desenha todos os quadros direto no MP4 final (mais lenta que o modo loop).
- **Template novo "Artist Christmas Album":** vermelho aveludado, título grande no alto à esquerda, lista à esquerda, foto do artista à direita com borda suave, nome do artista embaixo à direita, azevinho e sinos, barras no rodapé. Seção "Artista" na aba Texto: nome, linha acima do nome, foto (troca a silhueta), tamanho/posição/borda da foto, fonte, cor e contorno do nome. Arte original (SVG próprio).
- **Mais personalização:** cor e contorno do título; borda suave em qualquer imagem; **câmera** lenta sobre o cenário (Aproximação, Deriva, Flutuar, Órbita) sem mexer nos textos, fechando o loop sem emenda.
- Testes: 558 (novos em `AmbientArtistSpectrumTest`). **Não testado no Redmi.**

## [1.3.1 · correção: app fechava ao escolher os templates novos] — 2026-12-01

- **Causa:** com filtro ligado, a prévia roda na GPU numa thread própria e consultava o ExoPlayer a cada quadro. O ExoPlayer só aceita a thread em que foi criado e lança "Player is accessed on the wrong thread", o que derrubava o app repetidamente. Só os templates novos ligam filtro, por isso só eles quebravam.
- **Correção:** a prévia lê uma cópia segura da posição do player (atualizada na thread principal e extrapolada pelo tempo). Erros de GPU na prévia com filtro passam a ser capturados e mostrados como aviso, sem fechar o app. Teste de regressão `previewClockNeverTouchesThePlayerOffItsThread`.

## [1.3.0 · Ambient Studio: projetos salvos sozinhos, tela cheia, filtros em GPU e 5 templates LAB] — 2026-12-01

- **Projetos:** o Ambient Studio abre na biblioteca de projetos ("Eterno 00", "Eterno 01"…), com abrir, renomear, duplicar e excluir com confirmação. Cada alteração é salva sozinha (gravação atômica) e também ao sair. O rascunho antigo vira "Eterno 00". O nome "Eterno Beta" saiu: agora é **Ambient Studio**.
- **Tela cheia no editor:** as barras do sistema ficam escondidas enquanto se edita (deslize para mostrá-las por um instante); voltam ao sair.
- **Destaque da música atual:** interruptor claro no topo da aba Texto para ligar/desligar.
- **Filtros em GPU** (prévia = MP4): VHS, TV de tubo (CRT), Super 8, Filme 16 mm, Technicolor, Sépia, Preto e branco, Golden hour, Inverno frio, Natal quente, Retrô desbotado, Sonho suave, Noir; intensidade e modo confortável (sem cintilação). Aba Efeitos agora também no modo Simples (só filtros).
- **5 templates novos (LAB · em refinamento):** Christmas VHS (com carimbo de videocassete), Old Christmas TV, Super 8 Home Movie, Vintage Christmas 1950s, Golden Christmas. Notas da revisão 7,0–7,5: abaixo do mínimo 8, por isso marcados como LAB.
- Categoria nova "Analógico". Testes: 543 (novos em `AmbientStudioV3Test`). **Não testado no Redmi.**

## [1.2.0 · Ambient Studio: contraste, motor de playlists, destaque da música atual e tipografia] — 2026-12-01

- **Contraste corrigido na raiz:** o Material3 usa preto como cor de texto padrão; telas sem `Surface` (o Ambient Studio) mostravam texto preto no fundo escuro. O tema do app agora fornece o texto claro como padrão, e a tela do Ambient usa `Surface`. Teste de regressão.
- **Aba Música nova:** várias músicas de uma vez (arquivos ou biblioteca do celular com seleção múltipla), adicionar a uma playlist existente, remover uma ou várias, subir/descer, renomear, substituir, ouvir uma faixa ou a playlist inteira, forma de onda navegável, corte por faixa, volume, fade in/out, intervalo entre músicas, timestamps do YouTube com botão de copiar. Arquivo único mixado: capítulos "0:00 Título".
- **Destaque da música atual** (prévia e MP4): Dourado, Tocando agora, Sublinhado animado, Holofote, Disco de vinil, Neon suave, Minimalista; cor ativa, opacidade das outras, brilho e velocidade configuráveis; entrada suave na troca de faixa.
- **Exportação segmentada:** com destaque, renderiza 1 s de entrada + 1 loop por música e reutiliza o vídeo até o fim de cada faixa (cena contínua entre músicas). Sem destaque, o caminho de um loop continua igual. Cortes, volumes e fades entram no MP4 (mixagem em streaming para AAC).
- **Tipografia:** 11 fontes OFL embutidas (Playfair Display, Cinzel, Cinzel Decorative, Cormorant Garamond, Great Vibes, DM Serif Display, Abril Fatface, Oswald, Libre Baskerville, Berkshire Swash, Bodoni Moda) e 7 presets que funcionam em qualquer template; espaçamento entre letras, degradê, brilho, contorno e sombra do título; numeração 01/1./I./—; divisores linha, dupla, ornamento e pontos; espaçamento entre linhas.
- **Interface reorganizada:** abas Templates · Cena · Texto · Efeitos · Música · Exportar, seções recolhíveis, modo Simples/Avançado, desfazer/refazer, barra de reprodução sob a prévia, categorias e favoritos de templates, começar do zero, restaurar template.
- Templates aprovados preservados; os três natalinos ganharam identidade tipográfica e destaque por padrão (rascunhos antigos não mudam). Testes: 538 (novos em `AmbientPlaylistTest`). **Não testado no Redmi.**

## [1.1.0 · Ambient Studio: coleções natalinas em camadas] — 2026-12-01

- **Três templates novos** (os cinco aprovados continuam iguais): 06 *Santa's Christmas Collection* (Papai Noel ilustrado, sinos que balançam, guirlanda com luzes, bolas, presentes), 07 *By the Fireplace* (sala com janela vazada e neve real atrás do vidro, lareira com fogo procedural, brasas, velas, meias, árvore com luzes), 08 *Christmas Village* (vila noturna em camadas, janelas que respiram, postes, árvore da praça, estrelas e neve em três profundidades).
- **Composição em camadas (rascunho v2):** elementos editáveis (posição, tamanho, rotação, opacidade, espelhar, sombra, ordem, duplicar, bloquear, remover, PNG próprio), conjuntos de luzes (constante, respiração, cintilar, alternar grupos, onda; paletas quente, vintage, vela, gelo), até 6 camadas de partículas (neve distante/próxima/com vento, tempestade, poeira dourada, brasas, bokeh, estrelas, brilhos) em três planos de profundidade.
- **Sinos:** pêndulo com segunda harmônica, badalada amortecida, laço com balanço atrasado, reflexo que desliza no metal; dois sinos nunca em sincronia.
- **Loop sem emenda garantido por teste** (elementos, luzes e partículas idênticos no início e no fim do ciclo); partículas só reaparecem fora da tela.
- **Tipografia:** faixa própria para a lista, colunas automáticas, tamanho único legível (mínimo 25 px/900), reticências e aviso quando não cabe; numeração automática; moldura decorativa.
- **Exportação:** mantém a reutilização do loop codificado; 1440p quando o encoder declara suporte; duração sem áudio de 15 s a 60 min sem renderizar de novo; bitrate por resolução.
- **Arte original** em `tools/ambient/art` (SVG + geradores), rasterizada com grão de impressão; ferramenta de revisão `tools/ambient/preview.py`; skill `.claude/skills/ambient-studio`.
- Testes: 527 (novos em `AmbientChristmasTest`). **Não testado no Redmi.**

## [1.0.0-revolution · Eterno Studio Revolution — Mundos Generativos SDF, Lyrics Cinético & Pad XY] — 2026-11-26

- **Motor Visual Generativo (`AudioBandSplitter.kt` + `GenerativeWorldShader.kt` + `StudioScene.GENERATIVE_WORLD`)**: ruptura autoral além de barras comuns, usando separação em 4 bandas físicas (Sub-bass 20–90 Hz, Kick/Punch 90–250 Hz, Vocais/Médios, Agudos/Hi-hats) com escalonamento `ECO`/`BALANCED`/`HIGH` e pós-processamento compartilhado (`PostCamera` + `CinemaEngine`):
  - **Void Singularity** (buraco negro SDF com lente gravitacional, disco de acreção em domain warping e anel de fótons),
  - **Liquid Chrome** (escultura 3D SDF raymarched em mercúrio iridescente),
  - **Cyber Overdrive** (túnel hiperespacial hexagonal SDF 3D),
  - **VHS Analog Hell** (plasma sombrio com tracking magnético VHS e glifo geométrico sagrado).
- **Lyrics Studio Cinético (`LyricsStyle.kt`, `LyricsMotion.kt`, `LyricsRenderer.kt`)**:
  - 4 novos movimentos físicos determinísticos (`KINETIC_SLAM`, `GLITCH_SLICE`, `LIQUID_REVEAL`, `KINETIC_BOUNCE`),
  - 4 novos presets tipográficos (`Estúdio Noturno`, `Cyber Glitch`, `Phonk VHS`, `Chrome Lux`),
  - 4 mundos generativos ao vivo integrados ao `BG_FS` do Lyrics Studio com dimming de contraste automático.
- **UX de Estúdio & Faxina**:
  - Novo `StudioXyPad` em `ui/components/EternoAlive.kt` para esculpir **Energia × Caos** com um dedo.
  - Removido código morto `StudioWorkspace.kt` (eliminando 10 exceções de `Color(0x...)` do `DesignSystemContractTest`).
- **Versão 1.0.0-revolution (140).** Verificado localmente (`AudioBandSplitterTest`, `GenerativeWorldTest`, `LyricsKineticTest`, `DesignSystemContractTest`, `:app:assembleDebug`) e no CI. **A validar no Redmi.**

## [0.9.30.0 · Reborn Cinema Engine · Estúdio Noturno Cinema] — 2026-11-26

- **Cinema Engine (`CinemaEngine.kt` + `FelineAveeShader.POST`)**: motor óptico e de câmera determinístico por tempo de mídia (`Prévia = MP4`, zero alocações por quadro, sem FBO extra) compartilhado por Feline, Feline Reborn, Phonk Pulse e Cyber Reactor:
  - **Modos Cinema (`CinemaMode`):** `Desligado` (caminho legado intacto), `Âmbar Noturno` (`#F8910E`), `Phonk Overdrive` e `EDM Anamórfico`.
  - **Flare anamórfico horizontal** reativo ao kick e estendido no drop (`uCinemaFlare`, `uCinemaFlareColor`, `uCinemaDrop`).
  - **Tone-mapping fílmico ACES** (`filmicToneMap`, `uCinemaFilmic`) controlando picos de brilho e evitando estouro branco sobre o logo.
  - **Aberração cromática radial de lente** (`uCinemaCa`) nas bordas mantendo o centro/logo nítido + **micro-shake de sub-grave amortecido** e **respiração de câmera no drop**.
  - **Barras Cinemascope (2.35:1)** (`uCinemaLetterbox`) que respiram sutilmente no drop; escala automática de custo em `RenderQuality.ECO`.
- **Novo preset flagship `Estúdio Noturno · Cinema` (`StudioPreset.REBORN_CINEMA`)**: une `FELINE_REBORN`, orelhas orgânicas, grade espacial, reflexo molhado, paleta `#FFF2DE` / `#F8910E` / `#160C05` + crista ciano `#58E5ED`, faíscas no disco, timer Cinema e modo `NOCTURNE_AMBER`.
- **UI Estúdio Noturno (`EternoPersonalizationPanel.kt`)**: grupo "Cinema · Phonk / EDM" na aba Efeitos usando estritamente tokens do Design System; controles Reborn liberados também para `CYBER_REACTOR`.
- **Versão 0.9.30.0 (130).** Verificado: testes unitários completos (`CinemaEngineTest`, `DesignSystemContractTest`, `AacPrimingTest`, `CyberReactorTest`, etc.), `:app:assembleDebug` e shaders no CI. **A validar no Redmi.**

## [0.9.28.0 · os três blocos de 22/11 num app só] — 2026-11-22

- Reúne o que ficou em branches separadas, na ordem em que foi escrito: layout do editor por projeto (0.9.26.0), macro "Intensidade dos impactos" no Simples e painéis com `imePadding()` (0.9.27.0) e, do lado do Reborn, o passe FX em meia resolução no Econômico mais a sexta linha "FX (Reborn)" no medidor de custo (0.9.27.0).
- Versão deste merge: 0.9.28.0 (123) — as duas branches de 0.9.27.0 usavam o mesmo `versionCode`, então o merge sobe a numeração para não confundir quem instala os APKs de teste.
- Verificado: testes unitários completos (`:app:testDebugUnitTest`), `:app:assembleDebug` e os shaders. **A medir no Redmi**: os números do medidor com e sem meia resolução no FX, o macro, o teclado no painel e o layout por projeto.

## [GPU LAB · o medidor passa a cronometrar o FX do Reborn] — 2026-11-22

- Achado ao usar o "Medir custo de cada efeito": o passe FX (distorção vítrea, glitch, brasas) não tinha linha própria — o tempo dele caía dentro de "Composição", então era impossível saber se ele pesa ou não, e impossível provar a mudança de hoje para meia resolução no ECO.
- `EffectCostMeter.PASSES` agora tem seis linhas: Bars · Brilho · Fundo · **Composição** · **FX (Reborn)** · Pós/câmera. O renderer fecha o passe da composição antes do FX e o do FX antes do pós.
- Quando o FX não roda (controles em zero, ou cena que não é o Reborn), a linha marca 0,0 ms — o que também serve de confirmação de que o passe está mesmo desligado.
- Texto de ajuda do GPU LAB atualizado explicando as duas coisas.
- Versão 0.9.27.0 (122). Verificado: testes unitários (ordem das linhas no medidor), compilação e shaders. **A medir no Redmi**: números reais de cada passe com e sem meia resolução.

## [Reborn · passe FX em meia resolução no modo Econômico] — 2026-11-22

- Item da fila de desempenho: o passe FX do Reborn era o único que ainda desenhava em resolução cheia. Agora `RenderQuality.fxDivisor` (2 no ECO, 1 nos outros) define o tamanho do alvo do FX; o passe de pós lê essa textura normalizada e amplia na amostragem.
- Efeito: **4× menos pixels** no passe mais caro do Reborn em Econômico (quadro do FX cai para 1/4 da área). Os três efeitos que sobraram nele — distorção vítrea, glitch e brasas — são suaves por natureza, então a meia resolução não muda o desenho, só a borda fina do glitch.
- Sem mudança de visual em Equilibrado e Máximo (`fxDivisor = 1`), e sem alvo extra: o mesmo `rebornFx` só nasce menor; trocar de qualidade recria o alvo do tamanho certo.
- Exportação em ECO usa a mesma regra, então o MP4 continua igual à prévia.
- Versão 0.9.26.0 (121). Verificado: testes unitários (novo teste do divisor em `FelineRebornTest`), compilação e shaders. **Não medido no aparelho**: a economia real de ms no Redmi.
## [E2 · macro "Intensidade dos impactos" no Simples · painel com o teclado aberto] — 2026-11-22

- Pendência do doc do cofundador: o modo Simples não tinha um controle único para "quanto o kick bate". Agora tem **Intensidade dos impactos** em Personalizar → Ritmo: move tranco, zoom, RGB split e motion blur juntos.
- `ImpactMacro` (Kotlin puro): grava o valor nos quatro controles de verdade — não é multiplicador escondido, então o modo Avançado mostra exatamente o que o renderer usa. Um valor comum aparece como está; valores diferentes mostram a média e o texto avisa que arrastar ali iguala os quatro.
- Ficam de fora do macro, de propósito: **Flash no beat** (tem limite de conforto e aviso de fotossensibilidade) e **Quadro de impacto** (escala própria 0–100%). Desligar/solo de cada efeito também fica intacto.
- Pendência do mesmo doc: **campos escondidos pelo teclado** em aparelhos com alvo 35 (a janela não é mais redimensionada pelo sistema) — `imePadding()` no painel do editor, que também hospeda o painel Personalizar, e na tela de exportação. O conteúdo encurta em vez de ficar atrás do teclado.
- Versão 0.9.27.0 (122). Verificado: testes unitários novos (`ImpactMacroTest`, 7 casos) e compilação. **Não verificado no aparelho**: o macro movendo os quatro efeitos no Redmi e o teclado no painel/tela de exportação.
## [E2 · o editor reabre o projeto na aba, no modo e na altura em que você deixou] — 2026-11-22

- Pendência do doc do cofundador ("Lembrar a aba, o modo e a altura por projeto ao reabrir"): antes, a aba voltava sempre para "Criar" e o modo/altura seguiam uma preferência única do aparelho, então trocar de projeto no meio do trabalho perdia o lugar em que você estava.
- `EditorLayoutMemory` (Kotlin puro, `org.json`): um mapa `id do projeto → {aba, modo, altura}` na preferência `eterno_creative_editor_ui_v1`, lida uma vez ao abrir o editor e regravada quando qualquer um dos três muda. Teto de 80 entradas (a biblioteca guarda 60 projetos); valores fora da faixa são presos, altura desconhecida cai em "Médio" e JSON corrompido é ignorado e regravado.
- Projeto que nunca foi aberto nesta versão não tem entrada: continua abrindo com a preferência do aparelho, exatamente como antes. Sem projeto da biblioteca (`projectId` nulo), nada é escrito.
- É preferência de interface, não dado do projeto: não entra no MP4, no histórico de desfazer, no `.viz` nem no snapshot salvo.
- Versão 0.9.26.0 (121). Verificado: testes unitários novos (`EditorLayoutMemoryTest`, 7 casos) e compilação. **Não verificado no aparelho**: alternar projetos no Redmi e ver o editor voltar no mesmo lugar.

## [B2.1 editor de kicks · E2 Exportação 2.0] — 2026-11-21

- **Editor de kicks** (aba Áudio): faixa com zoom de 2/4/8 s em volta do cursor, energia, grade de batidas e os kicks (ciano = detectado, âmbar = seu, anel vermelho = apagado). Tocar seleciona, arrastar move, dois toques criam, "+ No cursor", Apagar, Desfazer e "Voltar aos kicks detectados"; "Encaixar no tempo" prende em semicolcheias da grade.
- `KickEdits` (puro) guarda adicionados e apagados no projeto (`kickEdits`) e passa por cima da análise no `BeatSyncBridge` (prévia) e no serviço de exportação: o MP4 reage aos mesmos kicks da tela. Trocar de música limpa os ajustes.
- **Fila de exportação**: pedir outro vídeo durante um render coloca na fila (botão "Pôr na fila"); o serviço renderiza um após o outro com "Vídeo N de M" na notificação; um erro encerra só aquele item; cancelar limpa a fila.
- **Prévia rápida de 5 s**: o motor real renderiza 5 s em baixa resolução (mesmo formato, 4 Mbps) no cache do app, sem escolher arquivo, e toca na própria tela de exportação.
- Perfis por plataforma e verificação do arquivo final já existiam (presets + `EternoOutputValidator`).
- Versão 0.9.25.0 (120). Verificado: testes unitários e compilação. **Não verificado no aparelho**: gestos do editor de kicks, fila e prévia no Redmi.

## [Design 1 · "Estúdio noturno"] — 2026-11-21

- Refresh pedido pelo fundador ("parece genérico"), profundidade Evolução, só o ∞ intocável, cor de sinal âmbar/sódio.
- Tokens: grafite quente (OKLCH hue 60) + âmbar `#F8910E` como única cor de sinal + ciano só para áudio; todos os pares de texto passam WCAG AA (tabela em docs/DESIGN_SYSTEM.md).
- Tipografia: Space Grotesk (títulos, wordmark) + Inter (interface) com `tnum`; fontes SIL OFL em `res/font`, licenças em `docs/licenses`.
- Gramática: `EternoBrush` sólido, sem texto em degradê, sem grupos numerados, títulos de seção em caixa normal, selos discretos, um momento animado por tela (hero do Início).
- Versão 0.9.23.0 (118). Verificado: 445 testes; telas renderizadas na JVM (Robolectric). **Não verificado no aparelho**: renderização das fontes e da paleta no Redmi.

## [Reborn · efeitos por camada e contador com efeitos] — 2026-11-21

- Pedido do fundador depois do teste: **VHS só no fundo**, **luz varrendo só na logo e no nome**, **espelho refeito**. Os três saíram do passe `FX` (que trabalha sobre o quadro já composto, por isso pegavam o spectrum) e entraram no `COMPOSE`, onde as camadas ainda estão separadas.
- **VHS** (`uScan`): tremida por linha e faixa de tracking deslocam só a coordenada da amostra do fundo; linhas e escurecimento aplicados ao termo do fundo antes da silhueta. O spectrum, o halo e a logo ficam limpos.
- **Espelho** (`uMirror`): caleidoscópio de seis fatias da textura de atmosfera (fumaça, feixes, foto de fundo), centrado no disco (`uOffset`) e girando a 0,06 rad/s no tempo de mídia; mistura com o fundo original pela força do slider.
- **Luz varrendo** (`uSweep`, `uSweepColor`): banda estreita com halo, pesada por `logo.a * disc`, somada em cor depois da grade.
- O passe `FX` agora só roda com vidro, glitch ou brasas.
- **Contador com efeito** (`timerFx`, `timerProgress`, padrão Clássico e sem barra): shader `TIMER_FX_FS` com o mesmo enquadramento do `TITLE_FS`; Neon, Glitch e Cinema mais barra de progresso. `TimerMotion` (puro) calcula tique do segundo, subida do Cinema, progresso e envelope do kick. Fallback para o contador clássico se o programa não ligar.
- Versão 0.9.22.0 (117). Verificado: shaders 54/54 e 13/13 pares; 445 testes verdes (`TimerFxTest` novo; `FelineRebornTest` exige os três efeitos no COMPOSE e fora do FX). Visual do contador conferido numa réplica Python do shader. **Não verificado no aparelho**: caleidoscópio e VHS no fundo, efeitos do contador.

## [Reborn · camada de efeitos estilo Nova (espelho, luz varrendo, linhas de fita)] — 2026-11-21

- Pedido do fundador: aproveitar efeitos do **Nova Editor** (NovaVision, editor estilo After Effects no celular). Escolhidos três do vocabulário dele que fazem sentido num visualizer e cabem no passe que já existe — **sem passe novo**, sem alvo novo, sem custo quando desligados (`rebornMirror`, `rebornSweep`, `rebornScan` em zero = o passe FX nem roda).
- **Espelho em seis fatias** (`uMirror`): caleidoscópio por dobra de ângulo — o ângulo é reduzido a uma cunha de 60° e a posição é reconstruída a partir dela, com correção de aspecto; a força mistura o quadro dobrado com o original, então o slider vai de sutil a total.
- **Luz varrendo** (`uSweep`): banda estreita com halo largo atravessando o quadro na diagonal, posição em **tempo de mídia** (prévia = MP4), intensidade modulada pelo kick; cor vem do topo da paleta (`uSweepColor`).
- **Linhas de fita / VHS** (`uScan`): scanlines rolando para cima em tempo de mídia, com escurecimento suave e uma variação lenta de brilho — sem reamostrar o quadro, então não custa uma segunda leitura de textura.
- Ordem no passe: vidro → espelho → glitch → brasas → luz → linhas, tudo dentro do mesmo fragment shader determinístico.
- Persistência em `VisualizerProjectStore` com clamp 0..1; projetos antigos (sem as chaves) abrem com os três desligados.
- UI em Geometria → "Efeitos Reborn", com uma linha de ajuda; versão 0.9.17.0 (112).
- Verificado: shaders 53/53 e 12/12 pares; build e testes verdes, com um teste novo em `FelineRebornTest` (defaults, uniforms presentes no FX, round-trip e clamp). **Não verificado no aparelho**: aparência do espelho, da luz e das linhas, e o custo do passe com os três ligados ao mesmo tempo.

## [Lyrics Studio · a letra sai do app: .lrc e .srt] — 2026-11-21

- **Item 515 (parte 1)**: o Lyrics Studio guardava o tempo das linhas só no projeto. Agora `LyricsWriter` (Kotlin puro, sem Android e sem GL) escreve **LRC** e **SRT** a partir do `LyricsTrack` — o mesmo texto na prévia e no arquivo.
- **LRC**: `[mm:ss.cc]texto`, só linhas com tempo e em ordem de tempo (a ordem de edição não é a ordem de leitura). Quando as palavras foram marcadas, vira **Enhanced LRC** (`[00:05.00]<00:05.00>oi <00:05.40>mundo`), exatamente o formato que o importador já lê — exportar e reimportar devolve os mesmos tempos.
- **SRT**: blocos numerados `HH:MM:SS,mmm --> HH:MM:SS,mmm`, com o início e o fim reais da linha. Marcação de ênfase (`*palavra*`) é nossa, então os asteriscos saem do texto exportado; parênteses (ad-libs) ficam, porque são letra de verdade.
- Lista de palavras desatualizada (texto editado depois do Tap-Sync) é ignorada em vez de partir a linha em pedaços errados.
- UI na aba **Letra**, grupo "Levar a letra para fora": dois botões que abrem o seletor do sistema (`CreateDocument`) e gravam `letra.lrc` / `letra.srt` onde o criador escolher — nada é escrito sem escolha dele, sem permissão de armazenamento.
- Versão 0.9.16.0 (111). Verificado: shaders 53/53; build e testes verdes com 8 testes novos em `LyricsWriterTest` (formato LRC/SRT, ordem, palavras, ênfase, bloco curto, round-trip pelo importador). **Não verificado no aparelho**: o seletor de arquivos e o arquivo aberto num player externo.

## [Feline Reborn · Rodada C: auto-preset por música e sequência de cenas] — 2026-11-21

- **Auto-preset por música** (`autoPresetOnImport`, desligado por padrão): ao carregar uma faixa num projeto aberto, o timeline que o analisador já produz é resumido uma vez em `MusicProfile` (BPM, intensidade média, graves médios, kicks/segundo, drops, duração) e `AutoPreset.choose` decide o template — Aura em faixas calmas e lentas, Phonk Pulse em graves fortes e intensos, Feline Reborn em muitas batidas ou drops (com contraste Magenta em 35%) e Feline no resto. A decisão é função pura do perfil: o mesmo áudio sempre cai no mesmo look, e nada roda por quadro.
- A faixa é aplicada por `AutoPreset.apply`, que usa o `curatedFor` de sempre: identidade do criador (texto, logo, fundo) preservada, e o interruptor da sequência/auto-preset mantido ao trocar de template.
- **Sequência de cenas** (`rebornSequence`, `rebornSequenceSeconds` 3–24 s, padrão 8 s, desligada): lista de planos determinística em `RebornSequence` — a cada bloco de tempo de mídia troca forma (`RebornShape`), fundo (`RebornBackground`) e cor de contraste (`RebornAccent`); o primeiro bloco é sempre o look do criador. Custo zero de GPU: só muda os valores que já eram enviados como uniformes, sem passe novo e sem troca de cena. Hash estável (sem `Random`) → prévia e MP4 cortam no mesmo quadro.
- Persistência em `VisualizerProjectStore` (`autoPresetOnImport`, `rebornSequence`, `rebornSequenceSeconds` com clamp 3–24); projetos antigos abrem com tudo desligado.
- UI em Geometria: chave "Auto-preset por música" acima dos tamanhos; em "Paleta Reborn", bloco "Sequência Reborn" com chave e slider de duração.
- Verificado: shaders 53/53 e 12/12 pares; `:app:testDebugUnitTest :app:assembleDebug` verde, com quatro testes novos em `FelineRebornTest` (perfil musical, decisão/preservação do auto-preset, determinismo da sequência e round-trip/clamp/defaults). **Não verificado no aparelho**: qualidade das escolhas automáticas em faixas reais e o ritmo dos cortes da sequência.

## [Feline Reborn · Rodada C: paleta viva] — 2026-11-21

- **Quarto stop de cor** (`rebornAccent`, `rebornAccentMix`): o `COMPOSE` ganhou `uAccentColor`/`uAccent`. O stop entra só na geometria mais quente — `smoothstep(0.30, 1.0, max(energy, barLight))` — e no crest da onda de choque, limitado a 85% para a paleta base continuar legível. Cinco stops curados: Magenta, Ouro, Ciano, Sangue e Prata.
- **Deriva de matiz** (`rebornHueDrift`): `hueRotate` por Rodrigues em torno do eixo cinza, aplicada à grade e ao stop de contraste com duas senoides incomensuráveis no tempo de mídia (0,13 e 0,041 rad/s). É rotação de cor, não animação de geometria: prévia e MP4 continuam idênticos e não há estado entre quadros.
- **Defaults preservam o look aprovado**: contraste 0 e deriva 0 não alteram nenhum pixel; o shader do Feline original não tem esses uniformes, então ele segue intocado.
- Persistência em `VisualizerProjectStore` (`rebornAccent`, `rebornAccentMix`, `rebornHueDrift` com clamp 0..1); projetos antigos abrem na paleta aprovada, sem contraste e sem deriva.
- UI em Geometria → "Paleta Reborn": chips de contraste, slider "Contraste da paleta" e slider "Deriva de matiz".
- Verificado: shaders 53/53 e 12/12 pares; `:app:testDebugUnitTest :app:assembleDebug` verde, com dois testes novos em `FelineRebornTest`. **Não verificado no aparelho**: aparência do contraste e da deriva, e se a deriva incomoda em clipes longos.

## [Feline Reborn · Rodada D: distorção, glitch e brasas] — 2026-11-21

- Novo passe `FelineRebornShader.FX` (resolução cheia), entre o compose/sparks e o post: lê o quadro composto, aplica os efeitos e devolve o resultado para o mesmo caminho de câmera/grade. Com os três controles em zero o passe **não roda** (e o alvo full-res nem é alocado), então o visual aprovado e o custo das rodadas A/B ficam intactos.
- **Distorção vítrea** (`rebornDistortion`): barril suave + onda viajante no UV, modulada pelo beat; o UV é preso na borda para não puxar lixo de fora. **Glitch** (`rebornGlitch`): 46 fatias horizontais deslocadas por hash no tempo, blocos de tear e separação RGB de até 4 px relativos. **Brasas** (`rebornEmbers`): duas camadas de partículas em cell space subindo com deriva, cintilação e cor da paleta (stop do meio), somando luz com o kick.
- Determinístico: hash e `sin` sobre `uTime`/`uMediaSec` (tempo de mídia), sem estado entre quadros — prévia e MP4 batem. Sem alocação por quadro (arrays de uniforms fixos; o alvo FX é criado uma vez por tamanho).
- Persistência com clamp 0..1 em `VisualizerProjectStore`; projetos antigos abrem com os três em zero.
- UI em Geometria → "Efeitos Reborn": sliders Distorção vítrea, Glitch e Brasas.
- Verificado: shaders 53/53 e 13/13 pares; `:app:testDebugUnitTest :app:assembleDebug` verde, com dois testes novos em `FelineRebornTest`. **Não verificado no aparelho**: aparência e custo dos três efeitos; o passe extra é o primeiro desde o Reborn que custa uma passagem full-res quando ligado.

## [Feline Reborn · Rodada B: fundo, reflexo no chão e dolly] — 2026-11-21

- **Fundo selecionável** (`RebornBackground`) sem tocar no Feline: o Reborn ganhou um passe de atmosfera próprio (`FelineRebornShader.ATMOS`), com o mesmo contrato do ATMOS compartilhado (R = luminância do fundo, G = névoa) e desenhado em 1/4 de resolução como antes. `ATMOS` é o visual já aprovado (fumaça e feixes do Feline, inclusive a foto de fundo); `GRID` desenha piso em perspectiva com linhas convergindo no horizonte e anéis de túnel afastando-se do núcleo; `STARS` desenha três camadas de estrelas em paralaxe com cintilação e nebulosa de `fbm`. Se o shader novo não ligar no driver, a cena cai no ATMOS do Feline automaticamente.
- **Reflexo no chão** (`rebornFloorReflection`, desligado por padrão): espelho barato dentro do `COMPOSE` — a silhueta e o halo logo acima do horizonte são amostrados de novo abaixo dele, comprimidos e desvanecendo, com ondulação de piso molhado. Nenhum passe ou alvo novo, custo de duas leituras de textura por pixel da metade inferior.
- **Câmera dolly** (`rebornDolly`, 0 = parada por padrão): zoom lento em função do tempo de mídia (`sin` de 0,45 rad/s, até ±7%), então prévia e MP4 continuam idênticos. Entra no mesmo `uScale` do raio, junto com o tamanho do núcleo.
- Persistência em `VisualizerProjectStore` (`rebornBackground`, `rebornFloorReflection`, `rebornDolly` com clamp 0..1); projetos sem essas chaves abrem na atmosfera aprovada, sem reflexo e sem dolly.
- UI em Geometria → "Fundo Reborn": chips Atmosfera/Grade/Estrelas, chave "Reflexo no chão" e slider "Câmera dolly".
- Verificado: shaders 52/52 e 13/13 pares; `:app:testDebugUnitTest :app:assembleDebug` verde, com dois testes novos em `FelineRebornTest` (uniformes do ATMOS/reflexo e round-trip/clamp/defaults). **Não verificado no aparelho**: aparência da grade, das estrelas, do reflexo e do dolly, e o custo por quadro.

## [Feline Reborn · Rodada A: formas, pico e colapso no drop] — 2026-11-21

- **Mesmo Reborn, três leituras das mesmas 64 bandas** (`RebornShape`): `BARS` (o aprovado, com fatias e topo luminoso), `WAVE` (contorno espelhado contínuo, sem degraus entre bandas) e `DOTS` (um nó redondo por banda, no lugar da barra). A geometria continua na `MASK`; `COMPOSE` e `POST` não mudaram.
- **Linha de pico** (`rebornPeakHold`, ligada por padrão): usa a linha de histórico de 131 ms que o Feline já envia para a GPU como peak-hold barato — a linha fica no mais alto entre agora e um instante atrás, um pouco acima do topo das bandas, e desce junto com elas. Não guarda estado entre quadros.
- **Colapso no drop** (`rebornDropCollapse`, ligado por padrão): `MusicEventBus` (até agora sem nenhum template consumindo) passa a alimentar o Reborn. O envelope dos eventos `DROP` da análise encolhe o espectro para dentro do disco e acende um anel de choque; como o envelope é função pura do tempo de mídia, prévia e MP4 caem no mesmo quadro.
- Resposta do drop em `FelineRebornShader.DROP_RESPONSE` (ataque 20 ms, saída 850 ms), compartilhada pelo renderer.
- Persistência em `VisualizerProjectStore` (`rebornShape`, `rebornPeakHold`, `rebornDropCollapse`); projetos antigos, sem essas chaves, abrem no Reborn aprovado (barras, pico e colapso ligados).
- UI em Geometria, só quando a cena é o Reborn: chips Barras/Onda/Pontos e duas chaves ("Linha de pico", "Colapso no drop").
- O Feline original continua intocado: os uniformes novos simplesmente não existem no shader dele.
- Verificado: shaders 51/51 e 12/12 pares; `:app:testDebugUnitTest :app:assembleDebug` verde, com dois testes novos (round-trip/defaults e uniformes da Rodada A). **Não verificado no aparelho**: aparência das três formas, do pico e do colapso, e custo por quadro.

## [Feline Reborn · correção do texto sobre a logo e identidade separada] — 2026-11-21

- **Corrigido** o texto que aparecia em cima da logo no Feline Reborn: o passe de título (`drawTitle`) não incluía `FELINE_REBORN` na lista de cenas que desenham a identidade dentro do próprio shader, então ele desenhava o nome gerado por cima da composição. O Reborn agora segue a mesma regra do Feline e do Phonk Pulse: a identidade (logo e nome) sai só do shader, uma vez.
- **Logo e texto agora são interruptores separados**: `centerLogoEnabled` e `centerNameTextEnabled` (ambos ligados por padrão, então projetos antigos abrem idênticos). "Mostrar nome ou logo" continua sendo o master. Com os dois ligados, logo e nome alternam no mesmo corte diagonal; desligando um, o outro aparece sempre, sem alternância.
- Funciona nas cenas que alternam identidade: Feline, Feline Reborn, Phonk Pulse, Crimson e Referência (prévia GPU e MP4, mesmo caminho); templates também respeitam as duas chaves.
- UI em Personalizar → Conteúdo: "Mostrar texto / nome" no grupo Textos e "Mostrar logo (imagem)" no grupo Imagens, com aviso quando um dos dois está desligado.
- Verificado: `:app:testDebugUnitTest :app:assembleDebug` verde, incluindo um teste novo que trava o round-trip das duas chaves. Aparência não vista em aparelho.

## [Feline Reborn · novo template sobre o pipeline do Feline] — 2026-11-21

- **Removido** o `SpectrumStyle.AVEE` criado na rodada anterior (enum, `AudioVisualizer.drawAvee` e o ramo na geometria GPU), por decisão do fundador: o estilo ficou simples demais. Nenhum dos seis estilos originais (LINEAR, MIRROR, CIRCULAR, RING, WAVE, ORBIT) foi tocado, e `StudioScene`/`StudioPreset` existentes seguem intactos.
- **Novo template `FELINE_REBORN`** ("Feline Reborn"), o item 636 já previsto no documento-mestre. O **Feline original continua sendo o mesmo** — mesmo shader (`FelineAveeShader`), mesmo preset, mesmos projetos salvos; o Reborn é uma cena nova ao lado dele.
- Pipeline próprio em `FelineRebornShader.kt`, com os mesmos quatro passes do Feline (máscara → halo → compose → beat post), mas máscara densa: 64 bandas do espectro por 180° espelhadas, barras com topo suave e ponta luminosa, eco interno do espectro 131 ms atrás, orelhas reativas por cima (clássicas ou orgânicas) e onda de choque + raios no kick. A máscara carrega quatro canais: silhueta (R), luz das barras (G), choque (B) e energia (A).
- `COMPOSE` do Reborn colore as barras pela paleta conforme energia e ângulo, tinge o choque, desenha raios no kick, põe um brilho girando dentro do disco, granulado de filme nos meios-tons e mantém chuva, poeira, fumaça, logos com corte diagonal, aro, vinheta e grade do Feline. O passe `POST` (zoom, borrão radial, shake, RGB split, impact frames) é compartilhado — uma câmera só para as duas cenas.
- Ligado na prévia GPU e na exportação MP4 (mesmo `EternoGpuRenderer`), com fallback: se o shader novo falhar no driver, a cena cai no mask/compose do Feline em vez de preto.
- Entra no seletor de cenas (Geometria), no catálogo/Criar, nos cards da Início e na miniatura própria; usa os controles já existentes (Raio, Espessura, Glow, paleta, câmera, partículas, orelhas).
- Verificado: `glslangValidator` (baixado localmente) compilou **51 de 51 shaders** e ligou **12 de 12 pares VS+FS**; `:app:testDebugUnitTest :app:assembleDebug` verde. **Não verificado visualmente**: sem Redmi/emulador aqui, a aparência e o custo por quadro do Reborn precisam de aprovação no aparelho.

## [Auditoria 21/11 · legado, voltar do sistema e I/O de disco] — 2026-11-21

- Removidos `EternoHome()` e `HomeFeature()` de `MainActivity.kt` (127 linhas nunca chamadas). A tela legada não é usada por nada e ainda exibia "ETERNO VISUALIZER / v0.4.1", "GPU LAB 05.0" e dizia que Lyrics Studio e Video Export estavam "planejados"/"em desenvolvimento". Nenhuma mudança de comportamento: não havia chamada.
- `VisualizerEditor` trata o voltar do sistema: sai da prévia em tela cheia quando ela está aberta e, fora dela, chama o mesmo `onBack` do cabeçalho (que salva o projeto). Antes o gesto fechava o app. A tela de exportação mantém o seu próprio `BackHandler`.
- Autosave de 900 ms passou a serializar e gravar o projeto em `Dispatchers.IO` — o `SharedPreferences.commit()` é bloqueante e rodava na thread principal a cada edição. Só a lista de projetos volta para o estado da UI. `StudioProjectLibrary.save()` agora está documentado como bloqueante, para ninguém chamá-lo na main thread sem intenção.
- `StrictMode` (leitura/escrita de disco, `penaltyLog`) ligado em builds debug/Beta para expor I/O acidental na thread principal; release não muda. Filtrar com `adb logcat -s StrictMode`.
- Verificado: `:app:testDebugUnitTest` = 81 classes / 389 testes verdes (0 falhas, 0 erros) e `:app:assembleDebug` OK. Não verificado em aparelho: voltar no editor, autosave em uso e os avisos do StrictMode.

## [Auditoria 21/11 · permissão de áudio e acessibilidade] — 2026-11-21

- `RECORD_AUDIO` passa a ser pedido no primeiro playback (player/editor com sessão de áudio), uma vez por processo, em vez de na abertura do app: o visualizador e a exportação usam a análise PCM do arquivo e não dependem dele.
- `rememberReducedMotion()` observa a escala de animação (`ContentObserver`): desligar "Remover animações" no Android vale na hora, sem reiniciar o app.
- Auditoria externa do código: `:app:testDebugUnitTest` com 81 classes / 389 testes verdes e `:app:assembleDebug` OK (JDK 17 + SDK 36, sem aparelho); gate de shaders e teste no Redmi não executados nessa máquina.

## [Fase 7 · release candidate e regressão] — 2026-11-13

- AAC recodificado agora é gravado em spool temporário até 64 MiB: o encoder não conserva o conteúdo das amostras na RAM. Metadata da amostra é mantida separadamente, com buffer de leitura reutilizável.
- Fallback de metadados opcional para WebM, MediaExtractor obrigatório; testes de spool aprovados CI #423.
- Permissão de notificação pedida quando o usuário exporta (Android 13+).
- Roteiro de QA Redmi e notas da versão candidata publicados. QA físico permanece pendente.

## [Fase 6 · interface profissional] — 2026-11-13

- Tokens Eterno de cor, tipografia, forma e espaçamento, tema Material3 em grafite+cobre.
- Exportação em tela inteira e separada do editor, com retorno seguro enquanto FGS continua.
- Ícone vetorial de exportação, controles prioritários com tamanho mínimo de toque, linguagem mais limpa.
- CI #420 verde. Testes de TalkBack, contraste visual real e extração completa do editor para módulos menores pendentes.

## [Fase 5 · exportação via serviço e codecs por aparelho] — 2026-11-13

- MediaCodecList decide AV1 (MP4 Android 14+), VP9 (WebM sem AAC) e 24/25/30/48/50/60 FPS por capacidades reais.
- Modos CQ/VBR/CBR, GOP editável, payload de exportação versionado.
- Serviço foreground mediaProcessing: progresso e cancelamento; recomputa/reutiliza análise PCM sem depender da Activity.
- Validação real do arquivo via MediaExtractor/MediaMetadataRetriever antes de informar sucesso.
- CI #415 verde. Pendentes: teste Redmi de foreground/codec, conversão de AAC para fluxo limitado em RAM e fila de exportação.

## [Fase 4 · análise de ritmo e calibração] — 2026-11-13

- Eventos multibanda de caixa, hi-hat e drops, BPM e grade temporal com clock determinístico.
- Métrica de precisão/recall e erro de evento em ms com sinais sintéticos; calibração por saída com armazenamento persistente.
- Cache de PCM v2 versionado e protegido por tamanho/cabeçalho, sem alterar schema de projetos existentes.
- Rotas de áudio SNARE, HI_HAT, DROP para camadas e GLSL.
- CI #406 verde; ainda faltam medições reais de latência no Redmi e análise antes/depois de áudio real.

## [Fase 3 · cinco templates premium e 15 transições] — 2026-11-13

- Cinco templates com composições reais, fundos GLSL próprios e miniaturas desenhadas via Compose.
- Importação de imagem de usuário com EXIF, crop proporcional e parallax no BeatSync.
- Transições GPU entre logo e nome com 15 máscaras/distorções, duração e easing editáveis; intro/outro por tempo de mídia.
- CI #399 verde. Aceite visual e exportação de teste por template continuam pendentes de aparelho.

## [Fase 2 · catálogo nativo ampliado] — 2026-11-12

- 11 famílias de elemento com serialização e UI, incluindo BOX3D (wireframe) e FOV (deformação de perspectiva).
- Importação de imagem via SAF, barras duplas e partículas externas independentes.
- Composição .viz admite efeitos extras sem desenhar camadas originais substitutas.
- Testes de catálogo, persistência e projeção; CI #385 verde.
- Pendências: hierarchy/provedores, visual fidelity em GPU e mecanismos avançados de materiais.

## [Fase 2 · marco intermediário] — Efeitos GPU — 2026-11-12

- RANDOMDISPLACEMENT stateless por tempo de mídia e 15 passes GLSL ES 3.0.
- Pool FBO ping-pong e tratamento de falhas de alocação.
- 32 efeitos por projeto, compatíveis com schema v3.
- GitHub Actions #380 verde (testes e APK).
- Faltam validação GPU no Redmi e elementos visuais adicionais.

## [Fase 1] — Render GPU nativo e geometria — 2026-11-12

- Buffer de vértices cresce em saltos geométricos; encerra truncamento silencioso aos 100 mil floats.
- Limite de memória explicitado (6 MiB no vetor de floats; staging/GL adicionais), omissões visíveis no HUD.
- Três testes JVM novos; GitHub Actions `43325766786` aprovado.
- Rendering nativo de exportação e passes FBO do compositor `.viz` mantidos. Ainda falta teste de nitidez em aparelho e instanciamento.

## [Fase 0] — Prompt Mestre V2 — 2026-11-12

- Documentação do projeto, arquitetura, limites de compatibilidade e roteiro para efeitos, templates e codecs.
- Registro operacional `ETERNO_STATE.md`.
- Gradle Wrapper 8.9 **oficial** versionado (JAR SHA-256 confirmado pelo workflow de bootstrap); CI passa a usar `./gradlew`.
- Recursos Android em pt-BR com identidade adaptativa, sem alterar o motor de renderização.
- Migração incremental de `AveeVizCircleGeometry` para `render/`, com importadores e testes adaptados.
- Migração inicial de rótulos do painel Avee para `strings.xml` em pt-BR.
- **Status:** implementar e validar em CI; a Fase 0 não está aprovada sem pipeline verde.

## [0.5.6.2-viz-particles-fix] — base anterior

- Corrigido `uSpriteKind` ausente no fragment shader de partículas GLES 3.0; teste de contrato incluído.
- GitHub Actions: execução da base aprovada.
- Reprodução fiel do `.viz` completo no Redmi: **não confirmada**.

## [0.5.6.1-viz-source-port] — base experimental

- Referência técnica em Avee Open Player (Apache-2.0) para geometria e blend.
- Gaussian Blur em GLES baseado em GPUImage (Apache-2.0).
- Opção separada para recriação aproximada usando camadas originais do `.viz`.

## Linha 5.3–5.6

Consultar `docs/STAGE_*.md`, PRs e GitHub Actions para histórico detalhado. A versão estável e o motor Aura devem continuar preservados.
