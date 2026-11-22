# ETERNO_STATE — registro contínuo do projeto

**Atualizado:** 2026-11-19. **Fase ativa:** Fase 0 do documento-mestre v2.0 (baseline e diagnóstico), com a Fase 1 começando pelos blocos que não mudam o visual.

## Base
- `main` = `0.6.5.1-rain` (versionCode 44), commit `5cdf6e3`.
- Marco congelado: branch `baseline/0.6.5.1` (o proxy do agente não permite criar tags; a branch cumpre o papel).
- Provas no Redmi desta base: dois MP4 1080×1920 a 30 FPS exportados em 14/11 (Feline e Phonk Pulse), 450 quadros exatos em 15 s, cor BT.709.
- Não confirmado no Redmi: renderizador `.viz` experimental, 60 FPS na prévia, 2K e 4K.
- Branch sem mesclar: `feat/ears-layers` (orelhas em camadas e no formato do desenho) — aguarda decisão do fundador.

## Decisões vinculantes
1. Preservar `VisualizerProjectStore`, `active_visual`, backups, Aura, Feline, Phonk Pulse, prévia e MP4.
2. Toda mudança de comportamento atrás de chave, com o caminho antigo como padrão até o aceite no Redmi.
3. Animação sempre por tempo absoluto da mídia; nada por contagem de quadros.
4. Sem alocações por quadro em loops críticos novos.
5. Wrapper Gradle 8.14.2 com SHA-256 verificado; CI usa `./gradlew`.
6. Projetos `.viz` preservados integralmente; o renderizador experimental é de melhor esforço.
7. Código de terceiros somente com licença verificada e atribuição.

## Fase 0 — blocos
- [x] 0.1 Base congelada (`baseline/0.6.5.1`), este arquivo e o README atualizados.
- [ ] 0.2 CI compila todos os shaders GLSL ES do código (`tools/shaders/`); emulador com quadros de referência fica para a próxima etapa.
- [x] 0.3 Auditoria de sync (`tools/sync_audit/`). Redmi 15/11, Feline 720×1280 30 FPS: áudio a 1,6 ms dos kicks reais; imagem−som mediana +5,3 ms, p95 19,8 ms (meta 33,3); 1890/1890 quadros. Pendência: kicks fracos (0,35) só 2/20 visíveis → bloco 1.2.
- [ ] 0.4 Diagnóstico `.viz`: teste da cortina de introdução no Redmi, correção do alpha ao quadrado.
- [ ] 0.5 Linha de base de desempenho. Redmi 15/11, Feline, Equilibrado (limite 30 FPS), bloom ligado, ~30 s:
  - pausado: 29 FPS · quadro p50/p95 33,7/35,0 ms · 0 travadas · heap 25 MB · CPU p50/p95/p99 5,2/8,1/10,5 ms;
  - tocando: 27 FPS · quadro p50/p95 33,5/59,7 ms · 2 travadas · heap 27 MB · CPU 5,0/11,2/13,6 ms.
  - Phonk Pulse, música real (crimson_echo slowed), Equilibrado: 29 FPS · 33,7/50,0 ms · 1 travada · CPU 5,7/11,6 ms; no pico do drop 22 FPS · 34,2/69,4 ms · 8 travadas · CPU p50 10,4 / p95 17,1 ms · heap 36 MB. O Phonk no drop é o caso mais pesado medido até agora.
  - Feline em Máximo, música real (Slide Magnifical slowed): quase sempre 59 FPS · 16,9/21–24 ms · 0–1 travada · CPU p50 ~6 ms. Em trechos intensos, 48–50 FPS com 9 travadas (p95 38–46 ms). Com a forma grande cobrindo a tela (0:58), quadro p50 19,9 ms com CPU 6,7 ms: aí o gargalo é a GPU (área preenchida + bloom), não a CPU.
  - Leitura: no Feline a CPU usa ~1/6 do orçamento; o p95 de 59,7 ms são quadros que perderam a vez (2 intervalos). Máximo medido (abaixo).
- [ ] 0.6 Faixas de teste escolhidas pelo fundador.

## Fase 1 — blocos
- [x] 1.1 Barramento de eventos musicais (`MusicEventBus`), ainda sem template usando.
- [x] 1.2 Analisador 3.0 (`KickPicker` em `BeatSyncCore.kt`, cache `beatsync-v5`). Em 15 cenários sintéticos:
  - chiado a −40 dBFS: 36 kicks falsos → 0; hi-hats sobre sub: 22 → 0; caixa no contratempo: 8 → 0; nota de baixo longa: 5 → 0;
  - 808 de 2 s conta uma vez, com slide também; rolos de semicolcheia a 140 BPM: todos os 16;
  - golpes iguais têm força igual (antes variava 0,35–0,97); kick ~9 dB mais fraco = força ~0,5 e reage ~57% do forte (antes 0%);
  - o primeiro kick depois de silêncio agora reage (antes ficava zerado em parte dos casos).
  - Redmi 15/11 (PR #36): aprovado pelo fundador com a faixa de sync e música real; kick baixo reage menos, kick alto reage mais.

- [x] 1.4 Bars (as "orelhas") copiados do template Avee de referência (`amostra_4.viz`, autorizado pelo fundador em 15/11):
  - 4 Bars em círculo desenhados como linha (branco, preto, branco, preto), espelhados, cada um com o seu provider: captura de 100/131/151/200 ms, 96 bars lineares de 52,5 a 276 Hz (cache `beatsync-v6`);
  - silêncio = só o círculo; beat médio/forte = os bars do lado sobem em direção ao topo (a "orelha"), altura conforme a força; os de baixo variam com o beat;
  - aprovado no Redmi (15/11, PR #37: "ficou perfeito"). Estética fica para depois.
  - A vigiar: Máximo com Slide Magnifical deu 41–45 FPS, CPU p50 5,5–9,6 / p99 até 50 ms, heap 78–79 MB (antes 30–44 MB). Pode ter sido a reanálise da música rodando junto (cache novo); medir de novo numa segunda reprodução. Bloom estourou em branco num pico (2:11), cobrindo o logo.
  - Rejeitados (não refazer): formas fixas de orelha, "orelhas vivas" (radial com base fixa), rig de orelha de gato com chifres.
- [x] 1.5 Zoom, tremida, blur e brilho no mesmo kick dos bars (PR #38, aprovado no Redmi 15/11; heap voltou a 19 MB numa segunda reprodução).
- [x] Estabilidade (PR #39): wake lock na exportação; girar a tela não recria o editor (configChanges). Os commit() de salvar ficam: são de clique do usuário e o resultado é mostrado.
- [x] Desempenho (PR #40, meta b): fundo + neblina em 1/4 da resolução (passe ATMOS, fallback inline); pós-efeito com 1 amostra entre kicks. GPU de referência: COMPOSE 73 → ~30 ms.
- [x] 577/578 Saída de áudio automática (PR #41): Bluetooth > fio > alto-falante via AudioDeviceCallback, aplica a calibração salva. Corrigido: a exportação aplicava ao MP4 o ajuste de sincronia da prévia; agora nunca aplica.
- [x] Meta d (PR #42): além do autosave de 900 ms, o projeto aberto é salvo na hora em ON_STOP.
- [x] 592 Beat tracking por programação dinâmica (PR #43): tempo por autocorrelação (prior 120 BPM) + DP de Ellis; a grade antiga derivava ~3 ms por batida. Fase do beat interpola entre batidas reais. Cache `beatsync-v7`.
- [ ] 0.4 `.viz`: um erro OpenGL antigo (de um passe anterior não fatal) fazia a composição inteira falhar e o quadro ficar preto, mesmo desenhado. Agora a fila de erros é esvaziada antes do blit final.
- [ ] 0.4 `.viz` alpha²: corrigido atrás de uma chave (decisão do fundador 15/11), ligada por padrão; em Composições dá para desligar e comparar com o Avee.
- Ordem combinada (15/11): seguir por fase. Fechar o que falta da Fase 0 e da Fase 1 antes de voltar à Exportação (Fase 4).
- [ ] 0.4 `.viz`: Image com customImage vazio mostra a capa embutida na música (como no Avee); sem capa, não desenha nada.
- [ ] Pedido do fundador (15/11): formato do fundo com foto — "Imagem inteira" (padrão) ou "Espelhada" (o meio-a-meio antigo). Opções sempre que for questão de gosto.
- [ ] Fase 1 · elemento inferior (texto/tempo sob o disco): respira com o mesmo kick, resposta própria mais lenta (ataque ~25 ms, volta ~420 ms, um pequeno balanço): escala +7%, sobe um pouco, mais opaco. Visual dele fica para a Fase 2.
- Teste de aceitação 15/11 (v0.6.8.3): "os mais importantes de boa"; importação .viz fica para depois (mais complexa). Problema relatado: shake só em partes, analisador só pegava beats fortes.
- [x] Analisador geral (aprovado no Redmi 15/11; depois: análise mais profunda para outros gêneros) (10 músicas reais do fundador, `/tmp/songs` na sessão): kicks rejeitados por "sem subida" em mixes densos (808 longo segura o grave). Agora vale a subida do grave OU do punch (120–300 Hz, ≥5 dB); força medida contra os kicks fortes dos ±6 s vizinhos (no máximo 9 dB abaixo dos da música). Kicks detectados: insomnia 14→86, Ainsi 62→112, faixa 6 74→174, Blessed 148→198. Câmera: kicks dão os golpes grandes e o beat contínuo (todo onset, como o Beat do Avee) mantém shake/zoom vivos em qualquer música. Cache `beatsync-v8`.
- **Fase 1 fechada** (15/11), exceto 1.6 Feline Reborn (visual, entra na Fase 2).

## Fase 2 — blocos
- [ ] 529 Câmera com presets (Feline/Phonk): Phonk (golpes, giro e zoom), Cinemático (balanço suave), Sutil, Desligado. Agora com rotação no kick. Em Efeitos → "Câmera".
- [ ] 526 Flash no beat (Efeitos): desligado por padrão; aviso de fotossensibilidade ao ligar; só kicks ≥ 0,5, no máximo ~3/s (intervalo ≥ 350 ms, WCAG 2.3.1), teto de 45% em direção à cor clara. Plano determinístico (prévia = exportação).
- [ ] 522 Deep glow (Feline/Phonk): halo em dois níveis (perto + largo, 1/16 da área), queda natural; sem custo no modo leve.
- [ ] 540 (parte: custo) Botão "Medir custo de cada efeito" no GPU LAB: 90 quadros com glFinish por passe; o diagnóstico mostra ms de bars, brilho, fundo, composição e pós/câmera (estimativa).
- Custo medido no Redmi (Phonk, Máximo, 15/11): Bars 4,5 · Brilho 5,6 · Fundo 3,9 · Composição 11,4 · Pós 2,7 ms; 57–59 FPS; heap 97–107 MB.
- [ ] Composição mais leve: chuva e poeira usam hash de ponto flutuante (sem inteiros), 15 chamadas por pixel; referência: atmos+compose 32,6 → 25,1 ms.
- [x] 528 Quadro de impacto (Redmi 15/11: OK) (Movimento → 03): desligado por padrão, mesmo aviso de fotossensibilidade; só kicks ≥ 0,85, no máximo 1 a cada 1,5 s, ~2 quadros invertidos em alto contraste.
- [x] 527 RGB split direcional (Redmi 15/11: OK): kick separa na direção do tranco da câmera; snare/palma separa na vertical. Sempre ligado, segue o preset de câmera (OFF desliga).
- Redmi 15/11 após #56: Bars 3.6 · Brilho 3.0 · Fundo 2.3 · Composição 6.6 · Pós 2.1 ms (antes 4.5/5.6/3.9/11.4/2.7); 57 FPS; heap 24–29 MB.
- [ ] 521 Motion blur por velocidade: no Pós, o movimento da câmera desde o quadro anterior borra a imagem nessa direção (obturador 180°, limite 2% da tela). Segue o preset de câmera.
- [ ] 534 Partículas 2.0 (1ª parte): faíscas na GPU sem estado (determinísticas, prévia = exportação). Emissor Disco ou Base; cada kick ≥ 0,35 é uma rajada (força define quantidade e velocidade); arrasto, gravidade, vento; quique simples no chão; cor pelo tempo de vida; rastro pela velocidade. Desligado por padrão (Movimento → 03, "Faíscas no kick"). Falta: emissor por texto/máscara.
- [x] 521 e 534 testados no Redmi 15/11: OK ("amei as partículas"). Custos com faíscas no máximo: Bars 4.9 · Brilho 3.7 · Fundo 2.8 · Composição 9.7 · Pós 5.4 ms; 59 FPS; heap 18–20 MB. Pós subiu (2.1 → 5.4) por causa do motion blur → otimizado (0.7.1.2): só velocidade usa 4 amostras em vez de 10; limiar 0,3% da tela. Redmi: continuou 5.7 ms → causa real: toda a matemática da câmera (hashes, exp, sin, shake do quadro anterior) rodava por pixel. 0.7.1.3: PostCamera.kt calcula uma vez por quadro na CPU; o shader só amostra. Remedir. Heap 82–85 MB no mesmo teste (antes 18–29) — observar (pode ser a reanálise do cache v9).
- Análise de gêneros leves (6 faixas do fundador, 15/11): BPM confere com fontes (Love Me Not 114,8 vs 114–115; Life Goes On 79,5 vs ~80; Be My Baby 129). Kicks na batida em todas; Sha La Das é shuffle (kicks em tercinas, grade certa). Insomnia: grade estava 1/16 adiantada → corrigido (alignToKicks), cache v9.
- Redmi 15/11 (0.7.2.0): pilha OK, heap 21–23 MB (normalizou). Pós ainda 5.5 ms → causa: o motion blur seguia também o tremor contínuo do beat, então as amostras espalhadas (cache de textura) rodavam em todo quadro. 0.7.2.1: só o tranco do kick borra.
- [x] 540 Pilha de efeitos (Redmi 15/11: OK) (Movimento → 04): tranco, zoom, RGB split, motion blur, flash, quadro de impacto, faíscas — cada um com liga/desliga, solo (S) e intensidade 0–200%. Split e motion blur separados do preset de câmera. Salvo no projeto.
- Redmi 15/11 (0.7.2.1 pendente de medir): motion blur só no kick.

## Fase 3 — blocos
- Fundador 15/11: templates da Fase 2 (636 Feline Reborn, 637, 638, 641, 646) ficam para a rodada de estética; seguir para a Fase 3.
- [ ] 541/565 Design System: tokens de cor (unificados: 3 vermelhos de erro → 1, roxos de seleção → Selected, etc.), movimento, elevação, raio, haptics; docs/DESIGN_SYSTEM.md com regras certo/errado; DesignSystemContractTest bloqueia Color(0x…) solto nas telas do editor.
- Protótipo (artefato Design "Eterno Studio — Tela inicial e navegação") aprovado pelo fundador e avaliado pelo ChatGPT (doc "Proposta de Redesign", 7,5/10: aprovar direção, evoluir execução). Aplicar: miniaturas reais, waveform+kicks no editor, "Solo" em vez de "S", valor digitável + reset, modo Simples/Avançado, status com texto+ícone, menu duplicar/renomear/excluir. Adiado: "Começar do zero" com camadas livres. Fundador: avisar quando quiser a opinião do ChatGPT.
- [ ] 550/542/561 Navegação em 4 áreas (Início, Criar, Biblioteca, Exportações) + Início novo + Biblioteca com busca, filtros (Todos/Rascunhos/Exportados), ordenação e menu + aba Exportações (status, abrir vídeo, projetos exportados, backup). Projeto ganha exportedAt (status Exportado).
- [ ] Miniaturas reais: a prévia GPU copia o quadro para 270 px (blit + leitura pequena) 4 s depois do play, a cada 20 s tocando e ao Salvar; JPEG em files/thumbs/<id>.jpg; Início e Biblioteca mostram a captura (sem captura: arte do template). Nunca no motor de exportação.
- [ ] Editor (parte 1): linha do tempo com energia + kicks (ciano) no lugar do slider, toque/arraste para ir ao ponto, botão PRÓXIMO KICK; "S" → "Solo"; sliders com valor digitável (toque no número) e restaurar padrão (↺ ou toque duplo no nome).
- Especificação do painel (doc do ChatGPT "Especificação Painel Editor"): 4 abas Visual/Ritmo/Efeitos/Conteúdo; Simples × Avançado (mesmo estado); 3 alturas independentes do modo; não inventar controles; dedup só do que é o mesmo parâmetro; inventário em docs/EDITOR_CONTROLS.md.
- [ ] Painel em 3 alturas (Compacto 156 dp / Médio / Completo) com alça arrastável; Feline: 2ª câmera do composite e split extra passam a obedecer preset + pilha (antes "Tranco" desligado não parava tudo).
- [ ] Abas Visual/Ritmo/Efeitos/Conteúdo + seletor Simples/Avançado no painel (mesmo estado salvo); controles sem efeito no template escondidos; renomes (Pulso no kick, Bars, Brilho...). Tabela em docs/EDITOR_CONTROLS.md.
- [ ] Dedup da pilha: faíscas e flash com um valor só (pilha = liga/desliga/solo + o mesmo slider); quadro de impacto 0–100%.
- [ ] 549 haptics finos (tique ao trocar altura do painel, presets, faíscas, Simples/Avançado; confirmação ao salvar e ao terminar exportação; recusa se salvar falhar) + aviso "Personalizado" no preset de câmera quando a pilha muda a câmera.
- Visão de futuro do ChatGPT (cofundador) recebida 15/11: unificada com o documento-mestre em docs/ROADMAP.md. Próximo: Etapa 1 keyframes (depois do teste da 0.8.8).
- Direção de arte (doc "Direção de Arte / Reformulação Total", fundador + ChatGPT, 15/11): Nocturne/Iris (violeta da marca ∞, ciano para áudio, sem dourado), ícones vetoriais próprios, 5 destinos (Início · Músicas · Criar · Projetos · Exportações), Início editorial, Músicas = biblioteca local via MediaStore. Ordem: tokens+ícones → navegação+Início → Músicas → Editor → Exportação.
- [ ] Redesign passo 1: paleta Nocturne/Iris nos tokens + EternoIcons; emojis/símbolos da navegação e do Início trocados por ícones; "Biblioteca" de projetos vira "Projetos".
- [ ] Redesign passo 2: aba Músicas (MediaStore, READ_MEDIA_AUDIO só ao tocar em Permitir; Todas/Recentes/Artistas/Álbuns/Pastas; busca sem acento; ordenar; tocar; mini-player; Usar no visualizer cria projeto com a faixa; Arquivo = seletor como alternativa). Navegação com 5 destinos. Playlists/capas embutidas ainda não.
- [ ] Redesign passo 3: Início editorial (∞ ETERNO STUDIO, "O som ganha forma.", arte-herói animada leve e estática com animações desligadas, CTA Criar visualizer, Minhas músicas, Continuar criando compacto). Templates saem do topo do Início (ficam em Criar).
- [ ] Redesign passo 4: editor (cabeçalho com nome do projeto, Salvar/Exportar com ícone, ícones vetoriais, abas Visual/Ritmo/Efeitos/Conteúdo com ícone + sublinhado, desfazer/refazer/estilos com ícones) e exportação (título editorial, seleção discreta com ✓, "Ótima compatibilidade", tamanho estimado no rodapé).
- [ ] Etapa 1 keyframes (MVP): Automation.kt (IDs estáveis glow/kickPulse/size, curvas Linear/Constante/Suave, avaliação sem estado), settings.atTime() no renderer (prévia = MP4), ◆ ao lado de Brilho, Pulso no kick e Tamanho; com keyframes o slider grava no ponto atual; losangos na linha do tempo; salvo no projeto; desfazer/refazer pelo histórico.
- [ ] Keyframes parte 2: Bars, Chuva, Fumaça e as intensidades de Tranco/Zoom/RGB split/Motion blur da pilha animáveis (IDs bars, rain, smoke, stackShake, stackZoom, stackSplit, stackBlur); botão ◆ PRÓXIMO na linha do tempo. Efeitos novos (523–539) adiados pelo fundador (16/11).
- [ ] Lyrics Studio etapa 1: colar/importar LRC/SRT/TXT, Tap-to-Sync (MARCAR + desfazer), 10 efeitos (Aparecer, Máquina de escrever, Pop, Slam no kick, Subir, Zoom suave, Glitch, Onda, Karaokê, Flash leve), posição Embaixo (área segura acima dos 22% de baixo)/Centro/Em cima, tamanho; desenhado por cima do quadro final no mesmo renderer (prévia = MP4). Snap à batida (507, ≤120 ms, liga/desliga) e ajuste fino por linha (±0,1 s) entraram em 0.9.6.1. Falta: etapa 2 (alinhamento automático, estilos por papel, ênfase, 30+ efeitos, cache).
- [x] 0.9.7.0 Lyrics Studio separado (pedido do fundador): Início/Criar com dois caminhos (Spectrum e Lyrics); projeto Lyrics próprio (cena LYRICS: só fundo + texto, sem nada do spectrum, mesmo renderer na prévia e no MP4); a letra saiu do editor de spectrum. Motor novo por letra (atlas de glifos GL: preenchimento/contorno/cópia suave → cor, degradê, contorno, sombra com deslocamento e suavidade, brilho, caixa de fundo, destaque). 13 estilos prontos, 11 fontes do sistema + importar .ttf/.otf. 40 entradas/saídas (por letra, palavra ou linha; 5 ordens; 7 curvas; seguir palavras cantadas), 15 movimentos contínuos, transição fluida. Ritmo: artificial por padrão; “Reagir ao beat” com acelerar nos beats fortes (relógio determinístico pelos kicks), pulso, tremor, brilho, ênfase na palavra cantada, fundo pulsa, força mínima. Ferramentas automáticas: distribuir no ritmo (2/4/8 batidas), fechar lacunas, dividir linhas longas, detectar refrão, deslocar tudo; papéis (verso/refrão/ponte/gancho) com visual próprio; ênfase *palavra*/CAIXA ALTA; editor de frases (PR #86 do Codex incorporado + parte e entrada por frase). Fundo: cor, degradê, degradê animado, imagem (escurecer/desfoque), vinheta, granulado. Projetos da etapa 1 migram (efeito/posição/tamanho). CI: retenção de artefatos 5 dias (cota de 500 MB tinha lotado).
- [x] 0.9.7.1 LRC reais do fundador: linha antes de um trecho instrumental não fica mais 37 s na tela (corte em 1,3× a linha típica); refrão reconhece variações com ad-libs entre parênteses e “But/Yes/’Cause” no início (Those Years Are Over: 4 → 14 linhas de refrão).
- [x] 0.9.7.2 Tempo por palavra: Enhanced LRC (<mm:ss.xx> por palavra) e Tap-Sync de palavra no editor de frases (MARCAR palavra a palavra, voltar ao estimado); os tempos acompanham mover/aparar/deslocar; karaokê e “seguir palavras” usam os tempos reais. Ad-libs entre parênteses menores (72%) e suaves, sem os parênteses (liga/desliga). Efeitos em 5 famílias (Suave, Cinematográfico, Agressivo, Glitch, Divertido) + favoritos no aparelho.
- [x] 0.9.7.3 Keyframes no texto: posição X/Y, tamanho, rotação, opacidade, brilho, espaço entre letras, sombra e escurecer fundo animáveis (◇/◆ no próprio controle, mesma Automation do spectrum, losangos na linha do tempo). Curvas novas para todos os keyframes: Acelerar, Desacelerar e Passar e voltar (overshoot).
- [x] 0.9.7.4 Pilha de efeitos do texto (aba Efeitos): Deep Glow (mip largo do canal suave em quad maior), Motion Blur (5 amostras reais no tempo, obturador), Eco (1–6 cópias atrasadas), RGB Split, Light Sweep (faixa de luz, velocidade/largura), Liquid Warp (ondulação no shader). Cada um: liga/desliga, intensidade, parâmetros próprios e “Reage ao beat” (0 = artificial). Sem reordenar (a ordem não muda o resultado, então não haveria controle de verdade).
- [x] 0.9.7.5 Teste do fundador: o projeto Lyrics mostrava o spectrum. Causa: a prévia usava o modo Canvas (motor GPU desligado por padrão), que só desenha espectro. Projetos Lyrics agora sempre usam o motor GPU (e nascem com ele ligado); sem GL ES 3.0, aparece um aviso em vez de um spectrum. A exportação já usava GPU.
- [x] 0.9.7.6 Teste do fundador (2): texto não aparecia e o fundo saía cortado na diagonal. Causas: (1) o shader do texto declarava `uCols` com precisões diferentes no vértice e no fragmento → o driver recusa o programa (o CI só compilava cada estágio sozinho); (2) o fundo desenhava sem VAO próprio e um atributo ligado por outro passe cortava um dos dois triângulos. Correções: precisão highp no fragmento, VAO vazio só para o fundo, cores padrão do degradê animado mais visíveis (projetos com as antigas migram), prévia do Lyrics a 60 fps. CI: check_shaders agora também LIGA cada par VS+FS (10 pares), pegando esse tipo de erro antes do celular.
- [x] 0.9.8.0 (testado no Redmi pelo fundador em 19/11, prévia e exportação iguais) Pedido do fundador após o 1º teste OK: tremor do texto travado no kick (impacto na hora exata do kick, direção por kick, rebote amortecido, sem tremido livre). Fundo ganhou efeitos procedurais (Chuva em 3 camadas com vento, Neve, Estrelas com brilho, Partículas, Bokeh, Vagalumes, Brasas; até 3 juntos; quantidade, velocidade, tamanho, opacidade, cor, ângulo, profundidade), logo ajustável (posição, presets, tamanho, opacidade, rotação, na frente/atrás da letra), Ken Burns na imagem, saturação, tom de cor, luz vazada. Ritmo separado: Letra e Fundo/partículas/logo reagem ao beat de forma independente (cada um com toggle e força mínima própria; “fundo pulsa” antigo migra). Chip FPS liga/desliga o HUD (desligado em projetos novos). Prévia do Lyrics a 60 fps de verdade (o laço pedia 30). Visual do Lyrics Studio renovado (identidade íris→ciano, abas em pílulas, controle segmentado, cartões com borda em degradê, sliders/switches temáticos).
- [x] 0.9.9.0 "App com vida" (aprovado no Redmi pelo fundador em 19/11, "ficou legal") (escolha do fundador 19/11: levar a identidade do Lyrics Studio para o app inteiro; itens 548, 555, 564). Kit compartilhado `ui/components/EternoAlive.kt`: degradê assinatura íris→ciano, cartões com borda em degradê, toque com mola (encolhe 3,5% e volta), entrada escalonada (só os 8 primeiros, 45 ms cada), chips/botão principal/selo do Lyrics, barras "ao vivo", barra de progresso com brilho, estados vazios ilustrados e animados (anéis respirando + dois pontos em órbita). Tudo estático com animações desligadas no Android. Navegação: pílula que cresce sob o ícone, ícone com mola, ponto de exportação pulsando, fade ao trocar de área, tique háptico. Início: saudação pela hora, "forma." no degradê, herói com batida a 96 BPM (barras e halo incham no kick, faíscas em órbita, ∞ em degradê), cartões Spectrum (degradê) e Lyrics (borda). Criar/Projetos/Exportações/Músicas no mesmo visual; estados vazios novos (projetos, busca, exportações, músicas); faixa tocando mostra barras ao vivo. Editor de Spectrum: abas, chips, grupos numerados, sliders e switches iguais ao Lyrics. Splash do Android 12+ e fundo da janela em #090C13 (sem piscar ao abrir). Corrigido: projeto Lyrics aparecia como "Nightdrive" nos cartões. Testes: 363, todos passando (AliveUiTest novo com 4; contrato do design system cobre também Início/Músicas/kit). Verificado em renderização JVM (Robolectric); falta o teste no Redmi.
- [x] 0.9.9.1 P0 Orelhas orgânicas (aprovadas no Redmi em 19/11: Prévia 56 FPS, quadro p50/p95 16,9/24,9 ms, heap 17 MB, CPU p50 6,2 ms) do Feline (documento-mestre v3.1, seção "Reconstrução definitiva"; escolhida pelo fundador em 19/11). Atrás de chave: Ritmo → Orelhas → Clássicas (padrão, inalteradas) / Orgânicas. Modelo `OrganicEars.kt` (CPU, uma vez por quadro, como a PostCamera): a orelha nasce baixa na lateral e estreita, sobe pelo círculo com mola subamortecida (passa ~10% e assenta), alarga ao crescer em gota (borda de cima mais firme, de baixo mais suave), se curva para o topo como chifre conforme se estende, a ponta chicoteia depois do golpe, fica mais pontuda no kick forte; altura proporcional à força (portão suave, nada abaixo de ~0,2); volta amortecida com um rebote leve. Kicks sobrepostos se misturam (soma suave + forma ponderada), sem pulo quando um kick chega na volta do anterior: o quadro de BeatSync agora lista os 4 kicks recentes (janela 1,6 s). Para nos ombros (~52–60° do topo), nunca no topo, onde o par espelhado viraria uma ponta só. Prévia = MP4 (função pura do tempo de mídia). Shader: só um ramo `uEarMode` no MASK; 49/49 shaders, 12/12 pares. Testes: 374 (OrganicEarsTest com 11). Ajuste visual feito numa réplica em Python do shader; falta medir custo e aprovar no Redmi. O documento termina cortado no item 2.2 ("parâmetros independentes para:"): se houver mais texto, revisar.
- [x] 0.9.9.2 Pedido do fundador após o teste da 0.9.9.1 (print antes do beat): orelhas orgânicas mais grossas e com mais curva, "sem exagerar". Nascem cheias (largura de nascimento ~2x: soma dos lados 0,21 → 0,43 rad), crescem menos no pico (para não virar "balde"), ponta mais arredondada (expoente mínimo 1,38 → 1,58), curva de chifre um pouco maior (0,22+0,22s → 0,30+0,26s) e chicote 0,10 → 0,12. Comparado na réplica Python antes/depois.
- [x] 0.9.10.0 L2.1 Timeline de blocos do Lyrics (Parte B do documento-mestre v3.1; escolhida pelo fundador em 19/11). Aba Letra → "Linha do tempo" (grupo 01): cada linha com tempo é um bloco; arrastar move (seleção múltipla move junto), arrastar a borda do bloco selecionado apara, encaixe Livre/Batida/½ batida/Compasso (compasso = 4 batidas da grade rastreada, estimado: ainda sem detecção de downbeat) com tique háptico ao encaixar; pinça e botões ± para zoom, arrastar o fundo rola, a timeline segue a reprodução. Tocar seleciona e leva o cursor ao início do bloco; tocar de novo abre a frase em palavras (zoom automático para caber) e as marcas ciano arrastam cada palavra; toque longo ou "Selecionar vários" junta blocos. Ações: ±10/±50 ms, Dividir no cursor (por palavras), Duplicar (logo depois da seleção), Apagar; início/fim/duração em ms. Ad-libs sobrepostos ficam numa segunda faixa. Índices das linhas não mudam ao mover/aparar (editor de frases e MARCAR continuam apontando para as mesmas linhas). Modelo puro `LyricsTimeline.kt` + UI `LyricsBlockTimeline.kt`. Testes: 389 (LyricsTimelineTest com 15). Gestos verificados com toques simulados (Robolectric, temporário): selecionar, mover com encaixe, aparar, abrir palavras e arrastar palavra, faixa de ad-lib, tocar no vazio, pinça. Achados e corrigidos nessa verificação: (1) o início já na batida era puxado pelo fim; (2) a margem de toque do bloco vizinho ganhava do bloco sob o dedo (agarrar a borda movia o vizinho). Aprovado no Redmi pelo fundador em 19/11 ("Parabéns aprovado"); mesclado no #101.
- [x] 0.9.18.0 (antes 0.9.11.0) L2.2 (aprovado no Redmi pelo fundador: "ficou excelente") "Experimentar sem aplicar" no Lyrics Studio (aceite do documento-mestre: escolher um efeito sem aplicar e voltar atrás). Barra no topo das abas Estilo/Animação/Efeitos/Ritmo/Fundo: com ela ligada, qualquer mudança (estilo pronto, entrada, enquanto aparece, saída, efeitos, ritmo, fundo, keyframes) vai para uma cópia temporária, nunca salva e fora do histórico; a prévia repete a frase em tela (ou a próxima) com entrada e saída, pelo mesmo gancho de tempo de mídia da exportação (o que aparece é o que o MP4 terá). Aplicar = um passo de desfazer; Descartar = projeto intacto. Desfazer/refazer desligados enquanto experimenta; miniatura do projeto não é capturada no loop. Correção junto: com tempo pedido pelo host e sem análise de beat, o renderer agora usa o tempo pedido (antes caía no relógio livre). `LyricsTrial.kt`. Testes: 394 (LyricsTrialTest com 5). Fluxo verificado com toques simulados no painel (temporário): experimentar não toca o projeto, Descartar volta, Aplicar salva uma vez. Fica para depois: miniaturas animadas por efeito na grade (decidido assim por custo de GPU com 40 entradas; reavaliar após o teste).
- [ ] 0.9.19.0 (antes 0.9.12.0) L2.3 ASS + letra reaproveitada por música. Reconciliado com o 0.9.16.0 (`LyricsWriter`, LRC/SRT já na main): o LyricsWriter continua sendo o único exportador de LRC/SRT; este bloco soma (1) **ASS** no mesmo grupo "Levar a letra para fora" (estilo principal: fonte aproximada, tamanho, cores, contorno, sombra, alinhamento/posição, MAIÚSCULAS, karaokê \\k quando há tempo por palavra; sem os asteriscos de ênfase, como no LRC/SRT) e (2) **cache por música**: as linhas sincronizadas ficam no aparelho (files/lyrics_by_song, chave = nome normalizado sem acento/caixa/extensão + duração em segundos); projeto Lyrics novo com a mesma música e sem letra mostra "Esta música já tem letra sincronizada → Usar esta letra" (só texto e tempos). Achado no teste e corrigido: com MAIÚSCULAS o ASS virava \\K (outro efeito).
- [ ] 0.9.20.0 (antes 0.9.13.0) L2.5 Áreas seguras por plataforma. Estilo → Posição → "Guia de área segura na prévia (não sai no vídeo)": Nenhum/TikTok/Reels/Shorts. Faixas cobertas hachuradas em vermelho sobre a prévia (só Compose, nunca no renderer/MP4), escolha guardada no aparelho. Aviso quando a letra cai sob uma faixa ("A letra fica sob “Legenda e música” do TikTok") e "Mover para a área segura" (posição vertical mais próxima livre das faixas). Largura do texto estimada pela linha mais longa (limitada à largura máxima), para não acusar a coluna de botões à toa. Proporções aproximadas (o app avisa). O preset “Embaixo” (y 0,70) fica livre no TikTok e Shorts, mas não no Reels (faixa de baixo maior). `SafeZones.kt`, `SafeZoneOverlay.kt`. Testes: 408 (SafeZonesTest com 6). Desenho conferido em renderização JVM.
- [ ] 0.9.21.0 (antes 0.9.14.0) L2.4 Estilo por palavra. Na linha do tempo, com a frase aberta, tocar numa palavra a seleciona: cor só dela (cor da linha, branco, íris, ciano, dourado, coral, lima) e tamanho (×0,8/×1/×1,25/×1,5), "Limpar". A palavra maior ocupa mais espaço na linha (quebra incluída); a cor substitui o preenchimento e a cor da parte da música. Pela camada de movimento comum (prévia = MP4), sem mexer em shader. Salvo por linha (`LyricLine.looks`, 7º campo da linha no JSON; projetos antigos abrem sem). Dividir no cursor leva cada estilo com a sua palavra. Novo botão "Fechar palavras" (tocar dentro da frase aberta agora escolhe palavra). Testes: 413 (WordLookTest com 5, inclusive o quadro real do LyricsMotion). Toque/escolha verificado com toques simulados (temporário). Revisão de determinismo (subagente): prévia = MP4 confirmado; corrigidos dois casos em que o estilo pulava para a palavra vizinha ("Dividir linhas longas" agora renumera; editar o texto e mudar o número de palavras limpa os estilos da frase). Testes: 439. Fica para depois: fonte por palavra (exige atlas por fonte).
- [ ] 0.9.22.0 Pedido do fundador (21/11) após testar o 0.9.21: efeitos do Reborn cada um na sua camada + contador com efeitos. (1) **VHS só no fundo**: linhas, faixa de tracking rolando e tremida por linha mexem só na amostra do fundo, antes do spectrum (antes cobria o quadro todo). (2) **Luz varrendo só na logo e no nome**, pesada pelo alfa da logo dentro do disco. (3) **Espelho refeito** ("não ficou bom"): agora é um caleidoscópio **só do fundo**, centrado no disco e girando devagar no tempo de mídia; o spectrum e a logo ficam limpos (antes espelhava o quadro inteiro, inclusive o spectrum). Os três saíram do passe FX de tela cheia e foram para o COMPOSE; o FX só roda com vidro/glitch/brasas. (4) **Contador com efeito** (Conteúdo → Contador de tempo → Efeito do contador): Clássico (padrão, inalterado), Neon (halo suave na cor da paleta, acende a cada segundo e no kick), Glitch (fatias e cores separadas tingidas pela paleta no kick e, mais leve, na virada do segundo), Cinema (os números sobem a cada segundo com fade e uma luz varrendo) + "Barra de progresso da música" (trilha, preenchimento em degradê da paleta, cabeça brilhante no kick). Shader próprio `TIMER_FX_FS` com o mesmo enquadramento do título; se o driver recusar, volta o contador clássico. Tudo pelo tempo de mídia e kicks analisados (prévia = MP4). Shaders 54/54, 13/13 pares. Testes: 445 (TimerFxTest com 6; FelineRebornTest agora exige os três efeitos no COMPOSE e fora do FX). Visual do contador conferido numa réplica Python do shader (corrigidos: Neon parecia cópias fantasmas, Glitch usava RGB puro). Não visto no aparelho: caleidoscópio do fundo e VHS no fundo.
- [ ] 0.9.23.0 Design 1 "Estúdio noturno" (refresh pedido pelo fundador em 21/11: "parece genérico"; profundidade Evolução; intocável: o ∞; cor escolhida: âmbar/sódio). Diagnóstico: boa parte do genérico vinha de marcas típicas de design gerado — violeta "de IA", degradê íris→ciano em tudo, texto em degradê, grupos numerados 01/02, caixa-alta espaçada, brilho na interface, fonte do sistema. Feito: tokens novos (grafite quente + âmbar `#F8910E` + ciano só para áudio; OKLCH e WCAG em docs/DESIGN_SYSTEM.md), Space Grotesk nos títulos/wordmark + Inter na interface com algarismos tabulares (SIL OFL, licenças em docs/licenses), `EternoBrush` sólido (os componentes trocaram de uma vez), manchete do Início sem palavra destacada, hero com barras neutras e só o ∞ em âmbar, grupos sem numeração (Lyrics e Personalizar), títulos de seção em caixa normal, selos discretos, entradas animadas removidas do Início/Criar (fica o hero). Telas renderizadas na JVM para conferir. Testes: 445. Auditoria de interação (mesmo bloco): chips com 48 dp de toque (36 dp visuais), dica de gestos da linha do tempo que some depois do primeiro arraste, zoom (−, +, ⌖) dentro da linha do tempo, perto do gesto. Próximo (Design 2): editor do Spectrum e tela de exportação na mesma gramática.
- [ ] 0.9.24.0 Design 2: editor do Spectrum e tela de exportação na gramática "Estúdio noturno" (fundador: "pode fazer por completo"). As cores já vinham dos tokens do Design 1; aqui saíram a caixa-alta espaçada ("ETERNO / LIVE" → "Tela cheia", seletor de altura do painel, títulos de seção do editor e da exportação em caixa normal na cor do texto, com Reborn/VHS/GPU preservados) e o selo "● LIVE" da prévia virou "Ao vivo". `StudioWorkspace.kt` (cabeçalho antigo "STUDIO 5.5 / WORKSPACE 01" com degradê) não é chamado por nenhuma tela: marcado como legado, candidato a remoção. Testes: 445.
- BACKLOG (fundador 15/11, para depois, sem pressa): personalização avançada em todos os elementos — partículas (quantidade, ponto de emissão escolhido na tela, etc.), bars e demais camadas com controles finos ("mexer em um ponto específico"). Fazer com calma depois do 540 (pilha de efeitos).
- Frente adiantada antes (15/11): Exportação 2.0. Já existiam: perfis, lote, serviço em 1º plano, compartilhar, melhor trecho (583/607).
- [ ] Export 2.0 · recorte do melhor trecho começa exatamente 1 compasso (4 batidas da grade rastreada) antes do drop, para o vídeo abrir no pulso e o drop cair no tempo forte.
- Teste geral 15/11 (v0.6.7.6, PRs #39–#43): aprovado pelo fundador, "tudo normal".
- Modo de trabalho (15/11): o fundador testa em lote; avisar quando for hora de um teste geral.

## Auditoria externa (21/11)

Verificado em máquina Linux (JDK 17 + SDK 36), sem aparelho: `:app:testDebugUnitTest` = 81 classes / 389 testes verdes (0 falhas, 0 erros), `:app:assembleDebug` OK, nenhum `TODO/FIXME/HACK` no código de produção, árvore limpa. Não executado: `tools/shaders/check_shaders.py` (falta `glslang`) e qualquer coisa em aparelho (GLES, MediaCodec, MediaStore, renderização visual).

Feito nesta rodada:
- [x] `RECORD_AUDIO` pedido no primeiro playback (player/editor com sessão de áudio), uma vez por processo, em vez de na abertura; análise PCM e exportação seguem sem ele.
- [x] `rememberReducedMotion()` observa a escala de animação: desligar as animações do Android vale na hora.

Em aberto, em ordem sugerida:
- [ ] Estado do app inteiro em `remember` dentro de `EternoApp()` (18 `remember`, ~600 linhas, sem ViewModel): morte de processo perde o estado não salvo. Extrair para ViewModel/estado próprio antes de qualquer mudança grande de interface.
- [ ] `EternoGpuPreview.kt` (2803 linhas, um `EternoGpuRenderer` com as 5 famílias de desenho) e `VisualizerEditor.kt` (1755): fatiar por template em PRs move-only, sem mudança de comportamento.
- [ ] Decidir i18n: ~500 textos em português no código (157 em `VisualizerEditor.kt`, 115 em `LyricsStudioPanel.kt`) contra 35 em `strings.xml`. Ou assumir pt-BR only e limpar a meia-migração, ou mover os textos.
- [ ] Migração de pacotes parada: 112 `.kt` na raiz do pacote contra 3 em `render/`, 1 em `ui/components`, 8 em `ui/theme`.
- [ ] STATE e documento-mestre longos (2059 linhas): separar "itens abertos" (o que o agente lê) de um arquivo de histórico.

### Segunda rodada (21/11, código lido a fundo)

Feito:
- [x] Removidos `EternoHome()`/`HomeFeature()` (127 linhas mortas) que mostravam "v0.4.1", "GPU LAB 05.0" e Lyrics/Export como "planejados".
- [x] Voltar do sistema no editor: sai da tela cheia ou chama `onBack` (salva o projeto); antes fechava o app.
- [x] Autosave grava em `Dispatchers.IO`; `StudioProjectLibrary.save()` marcado como bloqueante na KDoc.
- [x] `StrictMode` de disco em debug/Beta (`adb logcat -s StrictMode`); release inalterado.

Em aberto (novos achados, em ordem sugerida):
- [ ] Autosaves restantes ainda são síncronos na main: `saveActiveProject()` (botão Salvar, ON_STOP, voltar), `rename`, `duplicate`, `delete` e `StudioProjectLibrary.list()` (refaz o parse do índice JSON de até 60 projetos; ~17 chamadas em `MainActivity`). Próximo passo: índice em memória + `apply()` no caminho de UI, `commit()` só no ON_STOP.
- [ ] Release sem R8: `isMinifyEnabled = false`, sem `proguard-rules.pro` e sem `shrinkResources`; o APK debug (17 MB) é o que o CI publica. Medir `assembleRelease` antes de ligar.
- [ ] Sem gate de lint no CI: `lint { abortOnError = true }` ou `lintRelease`.
- [ ] `compileSdk 36` com `targetSdk 35`: revisar antes de o alvo 36 ser exigido; o app mexe em insets na mão.
- [ ] `tools/shaders/check_shaders.py` só roda no CI (falta `glslang-tools` local): expor como task Gradle para pegar shader quebrado antes do push.
- [ ] `allowBackup="false"` sem `dataExtractionRules`: trocar de celular perde os 60 projetos, exceto pelo backup JSON manual. Decisão de produto.
- [ ] Nenhum teste cobre GLES, MediaCodec, MediaStore ou permissão: um `androidTest` de fumaça (criar projeto → editor → exportação) no Redmi seria o primeiro teste do caminho crítico.

### Quarta rodada (21/11, Feline Reborn e remoção do Avee)

Decisão do fundador: o `SpectrumStyle.AVEE` da rodada anterior ficou simples demais. Remover o estilo e construir o novo visual **em cima do Feline**, sem apagar o Feline original.

Feito:
- [x] **Removido** `SpectrumStyle.AVEE` (enum, `AudioVisualizer.drawAvee` e os dois ramos em `EternoGpuPreview.drawGeometry`). Os seis estilos originais e todos os templates continuam como estavam; o teste `FelineRebornTest` trava a lista de estilos em 6 nomes.
- [x] **Novo `StudioScene.FELINE_REBORN` + `StudioPreset.FELINE_REBORN`** ("Feline Reborn", item 636 do documento-mestre), ao lado do Feline — o original não foi alterado em nenhuma linha do shader nem do preset.
- [x] `FelineRebornShader.kt` com MASK e COMPOSE próprios, reaproveitando `ATMOS` e `POST` do Feline. Máscara: 64 bandas espelhadas por 180°, pontas luminosas, eco do espectro 131 ms atrás, orelhas clássicas/orgânicas no kick, onda de choque e raios (canais R=silhueta, G=barras, B=choque, A=energia). Compose: barras coloridas por energia/ângulo, choque tingido, raios, brilho girando no disco, granulado, chuva/poeira/fumaça/logos/aro/vinheta do Feline.
- [x] Renderer: programas novos ligados em `runCatching` separado, com fallback para o mask/compose do Feline se o driver recusar o shader novo; `uThickness` (Espessura) controla a largura das barras. Prévia GPU e MP4 usam o mesmo caminho.
- [x] UI: seletor de cenas em Geometria ("Feline Reborn" / "Espectro radial, raios e grão"), destaque no catálogo e na Início, lista de Criar, `presetFor` e miniatura própria; o painel Personalizar trata o Reborn como Feline (logos, fundo, orelhas, câmera).
- [x] Gate de shader rodando local: `glslangValidator` obtido sem sudo (pacote npm `glslang-validator-prebuilt-predownloaded`, binário em `~/tools/bin/glslangValidator`) → `python3 tools/shaders/check_shaders.py app/src/main/java` = **51/51 shaders** e **12/12 pares**.
- [x] `./gradlew :app:testDebugUnitTest :app:assembleDebug` verde.

Em aberto:
- [ ] Aprovar o Reborn no Redmi: prévia Equilibrado e Máximo, um MP4 exportado e o custo por quadro (a máscara nova faz mais trabalho que o Feline: 64 bandas + 4 orelhas).
- [ ] Se o custo passar do orçamento em Máximo, reduzir para 32 bandas em `RenderQuality.ECO` (hoje a qualidade só muda o tamanho dos FBOs).
- [ ] Decidir se o Reborn ganha paleta própria por padrão (hoje usa o gradiente frio definido no preset) e se o Feline antigo fica como legado oculto ou não.
- [ ] `glslangValidator` não fica instalado no CI desta máquina: repetir o download se o workspace for recriado (o CI do GitHub já instala `glslang-tools`).

### Quinta rodada (21/11, texto sobre a logo no Reborn)

Aprovação do fundador: o Reborn foi "o melhor spectrum que o app já teve". Correção pedida: na aba de logo e texto, o nome aparecia desenhado por cima da logo; logo e texto devem poder ser desligados separadamente.

Feito:
- [x] **Causa raiz**: `drawTitle` desviava a identidade para o shader só em `FELINE` e `PHONK_PULSE`. `FELINE_REBORN` caía no passe de texto genérico, que desenhava o nome **por cima** da composição inteira. O Reborn entrou na mesma lista; agora a identidade sai uma única vez, dentro do shader.
- [x] Duas chaves novas em `VisualizerSettings`, ambas `true` por padrão (projetos antigos abrem iguais): `centerLogoEnabled` (imagem do Logo 1) e `centerNameTextEnabled` (nome/texto, inclusive a arte vinda do `.viz`). `centerTextEnabled` continua sendo o master da camada de título.
- [x] Renderer: `drawFelin` passa `uHasLogoA`/`uHasLogoB` conforme as chaves; `drawCrimsonIdentity` e `drawReferenceIdentity` desligam logo ou nome separadamente; o passe genérico de título sai quando o texto está desligado; a transição de templates só alterna logo↔texto se a logo estiver ligada.
- [x] Persistência em `VisualizerProjectStore` (save/load) e UI em Personalizar → Conteúdo: "Mostrar texto / nome" (Textos) e "Mostrar logo (imagem)" (Imagens), com aviso do que está oculto.
- [x] Teste novo em `FelineRebornTest`: default ligado e round-trip independente das duas chaves.
- [x] `./gradlew :app:testDebugUnitTest :app:assembleDebug` verde.

Em aberto:
- [ ] Ver no Redmi: Reborn com só logo, só texto e os dois (alternando), na prévia e num MP4.
- [ ] Os controles de tamanho ("Tamanho do Logo 1", "Tamanho do Logo 2 / nome") continuam separados por arte; se o fundador quiser, dá para expor escala também no modo Simples.

### Sexta rodada (21/11, Reborn Rodada A: formas, pico e colapso no drop)

Aprovação do fundador para seguir com a Rodada A em cima do Reborn (sem criar outra cena).

Feito:
- [x] `RebornShape` (BARS/WAVE/DOTS) lido pela `MASK` via `uShape`: barras fatiadas, contorno espelhado contínuo ou nós por banda. `COMPOSE` e `POST` inalterados.
- [x] `uPeak` + `rebornPeakHold`: linha de pico acima das bandas usando a linha de histórico de 131 ms (`uLowHist`), sem estado entre quadros.
- [x] `uDrop` + `rebornDropCollapse`: `MusicEventBus.envelope(DROP, ...)` alimenta o colapso do espectro e um anel de choque; `DROP_RESPONSE` (20 ms / 850 ms) vive em `FelineRebornShader`. É o primeiro template a consumir o barramento.
- [x] Persistência (`VisualizerProjectStore`), UI em Geometria (chips de forma + duas chaves) e dois testes novos em `FelineRebornTest` (defaults/round-trip e uniformes).
- [x] Documentação em `CHANGELOG.md` e neste arquivo.

Em aberto:
- [ ] Ver no Redmi as três formas, o pico e o colapso no drop (prévia e MP4) e medir o custo por quadro; os chips ficam em Geometria → "Espectro Reborn".
- [ ] Se o custo apertar em ECO, reduzir bandas (32) antes de mexer nas formas.
- [ ] Rodadas B (fundo/túnel, reflexo) e C (paleta multi-stop, auto-preset, sequência de cenas) continuam não iniciadas.

### Oitava rodada (21/11, Reborn Rodada D: distorção, glitch e brasas)

Feito:
- [x] `FelineRebornShader.FX` em resolução cheia, entre compose e post; só roda quando algum dos três controles é maior que zero (alvo full-res alocado sob demanda).
- [x] Distorção vítrea (barril + onda), glitch (fatias + tear + RGB split) e brasas (duas camadas em cell space), todos pelo tempo de mídia → mesma coisa na prévia e no MP4.
- [x] Persistência com clamp, UI em Geometria → "Efeitos Reborn" e dois testes novos em `FelineRebornTest`.

Em aberto:
- [ ] Testar no Redmi: aparência e custo dos três efeitos (o glitch é o mais barato; a distorção reamostra o quadro inteiro).
- [ ] Se o custo apertar, limitar o passe FX a `RenderQuality.ECO` desligado por padrão ou rodar em meia resolução.
- [ ] Rodada C (paleta multi-stop, auto-preset por música, sequência de cenas) continua não iniciada.

### Sétima rodada (21/11, Reborn Rodada B: fundo, reflexo e dolly)

Continuação autorizada pelo fundador depois da Rodada A.

Feito:
- [x] `RebornBackground` (ATMOS/GRID/STARS) com passe próprio `FelineRebornShader.ATMOS` em 1/4 de resolução: atmosfera aprovada, piso em perspectiva + túnel de anéis, ou estrelas em paralaxe com nebulosa. Fallback para o ATMOS do Feline se o link falhar.
- [x] `rebornFloorReflection`: espelho no `COMPOSE` (silhueta + halo abaixo do horizonte, comprimidos e com ondulação), sem passe extra.
- [x] `rebornDolly`: zoom lento determinístico pelo tempo de mídia (0..1, 0 = parado), aplicado ao `uScale` só no Reborn.
- [x] Persistência com clamp, UI em Geometria → "Fundo Reborn" (chips + chave + slider) e dois testes novos em `FelineRebornTest`.

Em aberto:
- [ ] Ver no Redmi: grade, estrelas, reflexo e dolly na prévia e num MP4; medir custo por quadro (o ATMOS novo continua em 1/4 de resolução; o reflexo só custa na metade inferior).
- [ ] Decidir padrões de fábrica do Reborn (hoje: atmosfera, sem reflexo, dolly parado) depois do teste visual.
- [ ] Rodada C (paleta multi-stop, auto-preset por música, sequência de cenas) continua não iniciada.

### Nona rodada (21/11, Reborn Rodada C: paleta viva)

Fechamento da Rodada C na parte de cor (auto-preset por música e sequência de cenas ficam para depois).

Feito:
- [x] Quarto stop de cor (`RebornAccent`: Magenta, Ouro, Ciano, Sangue, Prata) misturado nos picos e no crest da onda de choque, limitado a 85% para não apagar a paleta base.
- [x] Deriva de matiz (`hueRotate` por Rodrigues, eixo cinza) na grade e no stop de contraste, com duas senoides no tempo de mídia; determinística e sem estado entre quadros.
- [x] Defaults em zero mantêm o look aprovado pixel a pixel; o shader do Feline não recebe os uniformes novos.
- [x] Persistência com clamp, UI em Geometria → "Paleta Reborn" e dois testes novos em `FelineRebornTest` (uniformes/blend e defaults/round-trip/clamp).
- [x] Documentação em `CHANGELOG.md` e neste arquivo; versão 0.9.14.0 (109).

Em aberto:
- [ ] Ver no Redmi o contraste nos cinco stops e a deriva em clipes longos (prévia e MP4); se a deriva enjoar, o slider já permite voltar a zero.
- [ ] Rodada C restante: auto-preset por música e sequência de cenas (mais invasivos; precisam de decisão do fundador).

### Décima rodada (21/11, Reborn Rodada C: auto-preset e sequência)

Fechamento da Rodada C. Ambas as partes são opcionais e desligadas por padrão.

Feito:
- [x] `MusicProfile.from(timeline)`: BPM, intensidade média, graves médios, kicks/segundo, drops e duração, calculados uma vez por importação (nunca por quadro).
- [x] `AutoPreset.choose`: Aura (calma), Phonk Pulse (graves fortes), Feline Reborn (muitos kicks/drops, contraste Magenta 35%) ou Feline. `AutoPreset.apply` mantém identidade e interruptores.
- [x] Sequência de cenas em `RebornSequence`: cortes determinísticos de 3–24 s que trocam forma, fundo e contraste; o primeiro bloco é o look do criador; nenhum uniforme novo e nenhum passe extra.
- [x] Persistência com clamp, UI (auto-preset acima dos tamanhos; sequência em "Paleta Reborn") e quatro testes novos.
- [x] Documentação em `CHANGELOG.md` e neste arquivo; versão 0.9.15.0 (110).

Em aberto:
- [x] Teste no Redmi: aprovado pelo fundador em 21/11 (APK `0.9.15.0-reborn-c`, `x8wwod.apk`).
- [ ] Calibrar os limites em `AutoPreset.choose` só se aparecer escolha errada em uso real.
- [ ] Rodada C encerrada; próximas frentes ficam a critério do fundador (padrões de fábrica, custo do FX em ECO, ou nova rodada de conteúdo).

### Décima primeira rodada (21/11, aprovação do teste e fecho das rodadas A/B/C/D)

O fundador testou o APK no Redmi e aprovou o conjunto das Rodadas A, B, C e D (formas/pico/drop, fundo/reflexo/dolly, paleta viva, auto-preset por música, sequência de cenas, efeitos em shader).

Estado:
- [x] APK de referência aprovado: `0.9.15.0-reborn-c`, versionCode 110, 15.779.555 bytes, sha256 `94a32f80e881e3212886d19201c60f3953c91070bd13c32ecd14a3536b20cbf0`, link https://files.catbox.moe/x8wwod.apk (conferido no download: mesmo hash do build local).
- [x] Sem mudança de código nesta rodada: só o registro da aprovação.
- [ ] Nada commitado nem enviado ao GitHub; as Rodadas A/B/C/D seguem como alterações locais aguardando ordem do fundador.
- [ ] `artifacts/` continua fora do controle de versão.

Em aberto:
- [ ] Quando o fundador pedir: commit (mensagem `feat(...)` em pt-BR) e push para `main`.
- [ ] Opcional: promover os padrões do Reborn (paleta, sequência, auto-preset) de "desligado" para "ligado" se o teste de uso real confirmar que valem como fábrica.

## Achados da auditoria (14–15/11)
- Áudio do MP4 começa 45–55 ms depois da imagem (atraso inicial do encoder AAC não compensado).
- Blend "Alpha" do `.viz` multiplica o alpha por ele mesmo a cada composição. → chave de correção em 0.6.7.8.
- Cortina preta de introdução do template de referência cobre a tela por 7–9% da música.
- Rotação reinicia o editor (estado em `remember`). → corrigido em 0.6.7.2 (configChanges); morte do processo ainda perde o estado não salvo.
- Exportação sem wake lock (→ corrigido em 0.6.7.2); validador aceita 10% de erro de duração.

### Décima segunda rodada (21/11, Lyrics Studio: exportar letra em .lrc e .srt)

Pedido do fundador ("o Lyrics Studio provavelmente precisa de um upgrade", limite diário curto). Escolhido o buraco mais concreto e de menor risco: **item 515 — levar a letra para fora**.

Feito:
- [x] `LyricsWriter.kt` (Kotlin puro): `toLrc` (com Enhanced LRC quando as palavras foram marcadas) e `toSrt`; `LyricFormat` para a UI. Só linhas com tempo, ordenadas pelo tempo, tempos negativos presos em zero.
- [x] Round-trip: o LRC exportado passa de volta pelo `LyricsParser` com os mesmos inícios e textos (testado).
- [x] Ênfase `*palavra*` sai sem asteriscos; ad-libs entre parênteses ficam.
- [x] UI: aba Letra → grupo "Levar a letra para fora" com "Salvar .lrc" e "Salvar .srt" via seletor do sistema (`CreateDocument`), sem permissão de armazenamento.
- [x] Versão 0.9.16.0 (111); docs em `CHANGELOG.md` e neste arquivo; 8 testes novos em `LyricsWriterTest`.

Em aberto:
- [ ] Testar no Redmi: abrir o `.lrc` num player (Musicolet, Poweramp) e o `.srt` num editor de vídeo, e ver se as palavras do Enhanced LRC aparecem no karaokê de algum player.
- [x] Item 515 fechado em outra frente (0.9.19.0, L2.3): `.ass` com o estilo do texto e `\k` por palavra em `LyricsExport.ass`, mais o cache por música em `LyricsSongCache`. Nada a fazer aqui — este bloco foi reconciliado com o `LyricsWriter` (LRC/SRT).
- [ ] Sobre "efeitos do Nova editor": nenhum app desse nome existe no repositório nem nas referências do projeto, então nada foi copiado. Para trazer efeitos de um editor externo, mandar o nome do efeito (ou um print) e ele entra como chave nova no Reborn ou no Lyrics.
- [ ] Nada pendente de commit: esta rodada foi commitada e enviada junto do commit das Rodadas A–D (ver "Em aberto" da décima primeira rodada).

### Décima terceira rodada (21/11, efeitos estilo Nova Editor)

O fundador esclareceu que **Nova Editor é o app da NovaVision** (editor de vídeo estilo After Effects no celular: camadas, keyframes, 1.400+ efeitos, presets, máscaras/tiles, efeitos de tempo e twixtor).

Feito:
- [x] Três efeitos do vocabulário dele no passe FX do Reborn, desligados por padrão: **espelho em seis fatias** (`rebornMirror`), **luz varrendo** (`rebornSweep`) e **linhas de fita/VHS** (`rebornScan`).
- [x] Sem passe novo: entram no `FelineRebornShader.FX` que já existia; com os seis controles do passe em zero ele não roda e o alvo full-res nem é alocado.
- [x] Espelho por dobra de ângulo (cunha de 60°) com correção de aspecto e mistura pela força; luz com posição em tempo de mídia e cor do topo da paleta; linhas com rolagem em tempo de mídia e escurecimento suave.
- [x] Persistência com clamp, UI em Geometria → "Efeitos Reborn", versão 0.9.17.0 (112), docs em `CHANGELOG.md` e neste arquivo, teste novo em `FelineRebornTest`.

Em aberto:
- [ ] Testar no Redmi: aparência dos três e custo com todos ligados (o passe FX é o único full-res do Reborn).
- [ ] Se o espelho cortar o logo/texto central de forma estranha, mover a dobra para antes da composição ou limitar a força a 60%.
- [ ] Do catálogo do Nova, ficam para uma próxima rodada os que exigem estrutura nova: **efeitos de tempo** (`CC Wide Time`, `S_TimeSlice`) precisam de histórico de quadros; **twixtor/optical flow** precisa de estimativa de movimento; **máscaras/tiles** precisam de uma máscara no pipeline — nenhum cabe num passe de fragment único.

### Décima quarta rodada (22/11, alinhamento com a main e docs corrigidos)

- [x] Tentativa de fechar a exportação do item 515 em `.ass` — e o achado: **a outra frente já entregou isso na 0.9.19.0 (L2.3)**, em `LyricsExport.ass`, com o estilo real do texto (fonte, tamanho, cores, contorno, sombra, posição, MAIÚSCULAS) e `\k` por palavra, mais o cache por música (`LyricsSongCache`). O commit local desta sessão era redundante: foi **descartado** em favor da implementação da main, mais completa.
- [x] Docs desatualizados corrigidos: o master ainda dizia "falta ASS" no item 515 e esta lista ainda pedia `.ass`/cache. Agora os dois aparecem como feitos, com as versões.
- [x] Lição para as próximas rodadas: antes de escolher a próxima tarefa, `git fetch` na `main` — existem duas frentes escrevendo ao mesmo tempo.

Em aberto:
- [ ] O grupo "Levar a letra para fora" tem três botões numa linha só; se no Redmi o rótulo apertar, quebrar em duas colunas (dois por linha).
- [ ] Próximas frentes reais: custo do passe FX em ECO, efeitos de tempo do Nova (histórico de quadros), máscaras/tiles, alinhamento automático da letra (502–506).

### Décima sexta rodada (22/11, bloco: medidor de custo com o FX separado)

- [x] Item 540, parte que faltava: o botão "Medir custo de cada efeito" já existia, mas o passe FX não tinha linha própria — entrava em "Composição". Sem isso não havia como medir a economia da rodada anterior.
- [x] `EffectCostMeter.PASSES` com seis passos na ordem de desenho (Bars, Brilho, Fundo, Composição, FX (Reborn), Pós/câmera) e o renderer fechando cada um no lugar certo (`endPass(3)` antes do FX, `endPass(4)` depois, `endPass(5)` no fim do pós).
- [x] FX desligado → linha em 0,0 ms, o que também confirma que o passe não está rodando.
- [x] Teste novo da ordem das linhas, texto de ajuda do GPU LAB, versão 0.9.27.0 (122).

Em aberto:
- [ ] Medir no Redmi (Feline Reborn, distorção + glitch + brasas): Equilibrado/Máximo versus Econômico, para ver em ms a diferença da meia resolução.
- [ ] Se o FX aparecer caro demais mesmo em ECO, o próximo passo é desligá-lo em ECO por completo (atrás de chave) — decisão que só vale com número na mão.

### Décima quinta rodada (22/11, bloco: passe FX do Reborn em meia resolução no ECO)

Regra do projeto respeitada: bloco único, atrás de chave (a chave é a própria qualidade), caminho antigo intacto em Equilibrado/Máximo.

Feito:
- [x] `RenderQuality.fxDivisor` (ECO = 2, BALANCED/HIGH = 1) — contrato testável, em vez de um número solto no renderer.
- [x] `EternoGpuPreview`: o alvo do FX nasce em `fullW/divisor` × `fullH/divisor`, e a comparação de recriação usa esse tamanho; o passe de pós continua em resolução cheia e amplia na amostragem.
- [x] Nenhum alvo novo, nenhum uniform novo, nenhum shader alterado: 4× menos pixels no único passe full-res do Reborn em Econômico.
- [x] Teste novo em `FelineRebornTest` (divisor por qualidade e o piso de 2 px) e versão 0.9.26.0 (121).

Em aberto:
- [ ] **Medir no Redmi** (a afirmação é de pixels, não de ms): comparar Prévia em Econômico com distorção + glitch + brasas ligados, antes e depois, olhando o HUD de quadro.
- [ ] Se o glitch ficar grosso demais em ECO, a alternativa é manter a meia resolução só para vidro/brasas e desenhar o glitch num passe fino — não fazer sem ver no aparelho.
- [ ] Próxima da mesma família: `ATMOS` e o passe de brilho já são fracionários; o que resta em resolução cheia é o COMPOSE.

Relatório completo: documento "Eterno Studio — mapa, auditoria e plano das Fases 0 e 1".
- [ ] 0.9.25.0 — B2.1 editor de kicks na aba Áudio (ver, criar, mover, apagar; salvo no projeto e usado no MP4) + E2 fila de exportação e prévia rápida de 5 s no app.

### Décima sétima rodada (22/11, E2: layout do editor por projeto)

Pendência do doc do cofundador (E2): "Lembrar a aba, o modo e a altura por projeto ao reabrir". Antes a aba voltava sempre para "Criar"; modo e altura eram uma preferência única do aparelho.

Feito:
- [x] `EditorLayoutMemory.kt` (Kotlin puro): mapa `id do projeto → {aba, modo, altura}` guardado na preferência `eterno_creative_editor_ui_v1` (chave `layouts`). Lido uma vez ao abrir o editor, regravado por um `LaunchedEffect` quando aba, modo ou altura mudam.
- [x] Limites: teto de 80 entradas, aba presa em 0..7, altura desconhecida cai em "Médio", JSON corrompido é ignorado e regravado, `projectId` nulo/vazio nunca escreve.
- [x] Projeto sem entrada continua abrindo com a preferência do aparelho — caminho antigo intacto. É preferência de interface: não entra no MP4, no histórico, no `.viz` nem no snapshot.
- [x] `VisualizerEditor` recebe `projectId` (`MainActivity` passa `activeProjectId`).
- [x] Testes novos em `EditorLayoutMemoryTest` (7 casos); versão 0.9.26.0 (121); docs em `CHANGELOG.md`.

Em aberto:
- [ ] Ver no Redmi: abrir dois projetos diferentes e conferir que cada um volta na sua aba/modo/altura; projeto novo abre como antes.
- [ ] Se o fundador preferir modo/altura globais (um só ajuste para o app inteiro), reverter só essas duas linhas e manter a aba por projeto.
### Décima oitava rodada (22/11, E2: macro dos impactos no Simples + painel com teclado)

Fechamento das duas últimas pendências do doc E2 do cofundador.

Feito:
- [x] `ImpactMacro.kt` (Kotlin puro): nível = valor comum dos quatro efeitos (ou a média quando diferem); `apply` grava o valor em tranco, zoom, RGB split e motion blur. Escreve nos controles reais, não é multiplicador escondido — Avançado mostra o que o renderer usa. Ignora Flash (limite de conforto/fotossensibilidade), Quadro de impacto (escala própria 0–100%) e Faíscas; preserva desligar/solo.
- [x] UI: Personalizar → Ritmo → grupo "Reação à música", **"Intensidade dos impactos"** só no modo Simples, com ↺ em 100% e texto que avisa quando os quatro estão diferentes ("arrastar aqui iguala os quatro").
- [x] Teclado: `imePadding()` no painel do editor (que hospeda o Personalizar) e na tela de exportação. Com alvo 35 a janela não é mais redimensionada pelo sistema, então os campos numérico/HEX podiam ficar atrás do teclado.
- [x] Testes novos em `ImpactMacroTest` (7 casos); versão 0.9.27.0 (122); CHANGELOG e item do documento-mestre marcados.

Em aberto:
- [ ] Ver no Redmi: macro no Simples movendo os quatro juntos e o Avançado mostrando os mesmos valores; teclado abrindo sobre o painel e sobre "Início (s)"/"Fim (s)" da exportação.
- [ ] Nota de versões: esta branch sai da `main` em 0.9.27.0 (122) e a branch `feat/editor-layout-memory` está em 0.9.26.0 (121); ao mesclar as duas, vale o maior `versionCode`.
### Décima nona rodada (22/11, merge das três branches na main)

O fundador autorizou ("Pode mesclar"). Entraram, nesta ordem, sem perder nenhum registro:
- [x] `feat/editor-layout-memory` — aba, modo e altura por projeto (`EditorLayoutMemory`).
- [x] `feat/impact-macro-ime` — macro "Intensidade dos impactos" no Simples (`ImpactMacro`) e `imePadding()` no painel do editor/Personalizar e na exportação.
- [x] `feat/reborn-fx-eco` — passe FX do Reborn em meia resolução no Econômico (`RenderQuality.fxDivisor`) e sexta linha "FX (Reborn)" no medidor de custo.
- Conflitos: só em documentação (`CHANGELOG.md`, `ETERNO_STATE.md`, `docs/ETERNO_MASTER_v3.md`) e no `versionCode`. Resolvidos mantendo os três registros; o app passa a **0.9.28.0 (123)** porque duas branches usavam 122 com nomes diferentes.
- Verificado na `main` depois do merge: testes unitários, `assembleDebug` e os shaders.

Pendências de teste no Redmi (nada disso foi visto em aparelho):
- [ ] Dois projetos abrindo cada um na sua aba/modo/altura.
- [ ] Macro no Simples movendo os quatro impactos juntos; valores iguais no modo Avançado.
- [ ] Teclado abrindo sobre o painel e sobre "Início (s)"/"Fim (s)" sem esconder campos.
- [ ] Medidor de custo: FX (Reborn) em Econômico contra Equilibrado/Máximo, com distorção + glitch + brasas ligados.

### Vigésima rodada (22/11, Mapa da música)

Ideia 729 do catálogo ("estrutura musical automática") — o app passa a saber em que parte da música está.

Feito:
- [x] `SongStructure.kt` (Kotlin puro): compassos pela grade detectada (4 tempos), energia + densidade de kicks por compasso, suavização, cortes nos percentis 25/85 da própria faixa. Kinds: Intro, Base, Build, Drop, Quebra, Final. Seção com menos de 2 compassos é absorvida; vizinhas iguais são fundidas; música com menos de 4 s vira uma seção só.
- [x] `SongMapCard` na aba Áudio, acima dos kicks: faixas coloridas por parte, curva de energia e cursor; toque pula para o ponto, encaixado na batida. Read-only de propósito (não muda a análise, então prévia = MP4).
- [x] `SongStructureTest` (10 casos); versão 0.9.29.0 (124); item 729 marcado no documento-mestre.

Em aberto:
- [ ] Ver no Redmi: cores/legenda legíveis, toque precisando pular para o começo da seção, e se o mapa de phonk/funk/trap reais bate com o ouvido. Se errar muito, o ajuste é nos percentis (`.25`/`.85`) ou no `EDGE_FRACTION`, não na ideia.

Próximo passo natural (não feito): usar o mapa para escrever automação — o macro "Intensidade dos impactos" seguindo a seção (build subindo, drop no talo, quebra baixando) num botão só.

### Vigésima primeira rodada (22/11, Seguir a música)

O mapa da música virou roteiro: um botão escreve automação nos impactos.

Feito:
- [x] `SongChoreography.kt` (Kotlin puro): 2 chaves por seção (começo e fim), então a seção **segura** o nível — drop no talo do começo ao fim do drop, sem escorregar. Só o build sobe (1,05 → 1,65) até 1 ms antes do drop. Níveis: intro .55 · base 1.00 · drop 1.92 · quebra .60 · final .45.
- [x] Escreve nas pistas reais de keyframes: `STACK_SHAKE/ZOOM/SPLIT/BLUR` (as mesmas que o macro dos impactos move à mão). Preserva outras pistas; reaplicar substitui só essas quatro.
- [x] Botão **Seguir a música** no cartão do mapa, com aviso "já está seguindo o mapa" e o texto de que substitui os keyframes dos impactos.
- [x] `SongChoreographyTest` (9 casos), incluindo o valor que o renderer resolve em cada instante; versão 0.9.30.0 (125).

Confirmação técnica: automação **já** era aplicada no renderer (`s = s.atTime(mediaTimeMs)` em `EternoGpuPreview`), então os keyframes daqui valem em prévia e MP4. Minha suspeita inicial de que eram inertes estava errada.

Em aberto:
- [ ] Ouvir no Redmi: build subindo e drop segurando no talo; se exagerar, baixar `DROP` para ~1.7.
- [ ] Decisão do fundador: quando o drop chega, o visual deve **bater mais forte** (o que está aqui) ou **abrir/iluminar** (menos tremor, mais brilho)? Hoje só o primeiro.

### Vigésima segunda rodada (22/11, Spectrum Premium)

Cena nova inspirada no espectro do Avee Player, sobre o motor do Feline que já foi aprovado — sem tocar no Feline, no Feline Reborn nem no Phonk Pulse.

Feito:
- [x] `SpectrumPremiumShader.kt`: MASK (64 barras radiais espelhadas, sem anel/moldura/contorno, ataque direto das bandas, teto a ~86% do espaço, ponta arredondada, eco de 131 ms, picos, shockwave e raios) + COMPOSE (fundo/fumaça/poeira, silhueta, barras com paleta ao longo do comprimento, picos brancos, halo de dois níveis, logos, grão, vinheta). ATMOS e POST são os do Feline, compartilhados.
- [x] `StudioScene.SPECTRUM_PREMIUM` + `StudioPreset.SPECTRUM_PREMIUM` (identidade do criador preservada, composição limpa: o shader manda no visual).
- [x] Renderer: programs próprios compilados separadamente (se falharem, a cena cai no Feline em vez de tela preta); usa os mesmos alvos/blur do Feline, então não há passe extra nem alvo novo. `uDrop` vem da mesma dobra do Reborn.
- [x] UI: seletor de cenas, galeria de templates (primeiro), lista de bases do Estúdio, miniatura e "Tamanho do núcleo".
- [x] `SpectrumPremiumTest` (6 casos, incluindo o contrato de uniforms e a promessa de "bordas normais"); 510 testes, 0 falhas; shaders 56/56 e 13/13. Versão 0.9.31.0 (126).

Em aberto:
- [ ] Ver no Redmi: aparência, se o eco e os picos leem bem, e o custo de GPU (barras mais altas preenchem mais área que o Feline).
- [ ] Ajustes finos ficam em `SpectrumPremiumShader.MASK`: `0.78` (curva de altura), `2.45` (alcance), `edge * 0.95` (teto) e `bw` (largura).

### Vigésima terceira rodada (22/11, Premium com duas orelhas)

Segunda passada do Spectrum Premium, a partir do teste do fundador no Redmi ("o spectrum é bom, mas tem bars demais").

Feito:
- [x] `SpectrumPremiumShader.MASK` reescrito: duas orelhas espelhadas (uma lâmina lisa cada, ou quatro fios finos no modo barrinhas), crescendo de dentro da cabeça com ataque direto das bandas; eco dos 131 ms virou anel interno; kick com uma shockwave só (raios removidos). Sem anel, moldura ou contorno desenhado.
- [x] `PremiumEarStyle` (`CLEAN` padrão, `BARS`) e `premiumMist` (padrão .45) em `VisualizerSettings`, com escrita/leitura no `VisualizerProjectStore` e defaults para projetos antigos.
- [x] `COMPOSE`: névoa de três nuvens pequenas atravessando na frente da cena (`mistPuff`, posição sorteada do tempo de mídia), paleta da orelha por altura; grão, vinheta, logos e flash mantidos.
- [x] Renderer: `uEarStyle` no MASK e `uMist` no COMPOSE, sem passe nem alvo novo.
- [x] Editor: chips "Orelhas Premium" e slider "Névoa passando na frente" na aba Geometria; subtítulo da cena; miniatura do template redesenhada com as duas orelhas.
- [x] Painel de personalização: `isFeline` passou a incluir `SPECTRUM_PREMIUM` — logo, imagem de fundo, câmera, chuva, fumaça, faíscas, flash, quadro de impacto e pilha de efeitos valem para os quatro templates do motor Feline. Premium também aparece no atalho "Editar componentes".
- [x] `SpectrumPremiumTest`: 7 casos (identidade, lookup, shaders alheios, round-trip, round-trip das opções novas, contrato de uniforms e a promessa de duas orelhas limpas + névoa). Versão 0.9.32.0 (127).

Em aberto:
- [ ] Ver no Redmi: se as duas orelhas leem como o exemplo (silhueta + halo), se a névoa está discreta o bastante e o custo de GPU (COMPOSE ganhou 3 puffs de 2 ruídos cada).
- [ ] Ajuste fino em `SpectrumPremiumShader.MASK`: `room`, `lean`, `w0` (largura) e `2.15 * R` (alcance); a névoa fica em `mistPuff` (velocidade/opacidade).
- [ ] Original e Aura continuam sem logo/imagem: usam outro passe de identidade; se o fundador quiser, é um bloco próprio.

### Vigésima quarta rodada (22/11, Premium como círculo limpo)

Terceira passada do Premium. O fundador testou as orelhas e disse que ficou pior; pediu círculo redondo como o do Feline, barras atrás dos círculos, sem barrinhas. Os dois `.viz` que ele citou não chegaram no workspace, então a geometria veio da descrição.

Feito:
- [x] `SpectrumPremiumShader.MASK` reescrito do zero: um disco limpo (mesma escala/posição do Feline) + anel de spectrum **contínuo**, espelhado nos 180°, lido com 5 taps (`bandSmooth`) para não mostrar degraus entre as 64 bandas. O anel começa na borda do disco com `smoothstep(R - 0.012R, R + 0.004R, r)` e `body = max(body, ring)`, então o disco fica na frente da base do anel. Sem `blade`, sem `uEarStyle`, sem `bu * 64.0`.
- [x] Teto suave (`span * (1 - exp(-ext/span))`) com limite do frame, ombro `0.62 + 0.38 * smoothstep(...)` para o contorno ficar redondo, respiração lenta em tempo de mídia e `dropPull` no drop. Eco de 131 ms vira anel interno; kick com uma shockwave.
- [x] `COMPOSE`: aro fino do círculo (`rim`, agora sim uma linha), paleta pelo raio do anel (`bandT`), ponta branca-quente, brilho de seda no disco, névoa (`mistPuff`/`uMist`) mantida.
- [x] `PremiumEarStyle` removido de `VisualizerSettings`, `VisualizerProjectStore`, `EternoGpuPreview`, `VisualizerEditor` e testes; sobrou o slider de névoa. `SpectrumPremiumTest` reescrito (7 casos, agora com a promessa de círculo limpo + anel atrás).
- [x] Miniatura do template e subtítulo do preset atualizados. Versão 0.9.33.0 (128). Shaders 56/56 e 13/13.

Em aberto:
- [ ] Ver no Redmi: se o anel lê como "barras atrás do círculo", se em música calma ele fica elegante (sem sumir) e o custo de GPU.
- [ ] Ajuste fino em `MASK`: `1.15 * uEarLevel` (alcance), `shoulder` (redondeza), `0.035 * R` (base) e `crestW` (espessura da ponta). Névoa em `mistPuff`.
- [x] Os `.viz` chegaram na `main` (`exem.viz`, `visualizer_19(2).viz`). Medidos: `Bars` com `ShapePath = Circle`, `Segment1 = Line`, `sampleOutCount = 300`, `scale 0.37`, `heightScale 0.85–0.95`, `minHeightScale 0.009`, várias cópias atrasadas 100–200 ms e Blur/Edge em volta.

### Vigésima quinta rodada (22/11, Premium com anel de linhas finas)

Com os `.viz` medidos, a geometria foi trocada para a do Avee Player em vez da minha estimativa.

Feito:
- [x] `MASK`: o anel contínuo virou **160 linhas finas espelhadas** (`const float N = 160.0`, `Segment1 = Line` do Avee). Altura por ângulo com `bandSmooth` em 5 taps; espessura constante em tela (`lineW = 0.0009 + 0.0007 * uThickness`, ~1,5 px no mask de meia resolução) para nunca ler como barra.
- [x] Altura: `0.045 + 0.62 * uEarLevel * h * shoulder` (era 1,15), ombro 0,66–1,00 e teto suave; no drop recolhe 72%. O disco continua desenhado na frente da base das linhas (barras atrás do círculo).
- [x] Ponte das pontas em `heat` (cap quente) para as linhas não terminarem secas; paleta por raio no COMPOSE mantida.
- [x] Versão 0.9.34.0 (129). Shaders 56/56 e 13/13; testes verdes.

Em aberto:
- [ ] Ver no Redmi: nitidez das 160 linhas no mask de meia resolução (se tremer, mexer em `lineW` e `aa * 0.8`) e o custo de GPU.
- [ ] Se o fundador quiser literalmente as camadas atrasadas do `.viz`, dá para desenhar 2–3 anéis de linhas extras usando as linhas 100/151/200 ms do `uLowHist` (hoje só a de 131 ms vira eco interno).

### Vigésima sexta rodada (22/11, Premium com intensidade e shake)

O fundador aprovou o desenho e apontou o que faltava: nos kicks/beats fortes as linhas continuavam baixas, sem intensidade. Regra dele: **se o áudio é baixo, fica baixo ou quase invisível; se tem um pouquinho de beat, tem shake para não ficar sem movimento**.

Feito:
- [x] `punch` no MASK: `0.62·uKick + 0.58·uBeat + 0.18·uIntensity` empurra **todas** as linhas de uma vez. Alcance virou `0.020 + 1.25·lvl·h·shoulder + 0.70·lvl·punch·shoulder` (antes só `0.045 + 0.62·lvl·h·shoulder`): no kick forte o anel chega ao teto suave do quadro.
- [x] Base da altura em 2% do raio (o `minHeightScale` 0,009 do `.viz`) e curva `pow(…, 0.72)` nas bandas: áudio baixo → anel baixo/quase invisível, mas nunca travado.
- [x] Shake por linha: `seed = hash21(slot)`, dois senos por `uMediaSec`; `shake = (0.018 + 0.090·punch)·lvl·audible·tremble` entra no `ext` e as linhas também deslizam de lado (`sway`, até ~0,65 de slot). `audible = smoothstep(0.006, 0.090, hv)`: qualquer som mantém o tremor, silêncio deixa quase parado.
- [x] Brilho pela altura (`grade = 0.55 + 0.75·h + 0.55·punch`) no `light`/`energy`/`heat`; no COMPOSE o `glowHit` do kick também acende o anel (`g`, `col`).
- [x] `lineW = 0.0012 + 0.0009·uThickness` para a linha não dissolver em meia resolução. `SpectrumPremiumTest`: 8 casos, novo `barsPunchWithTheHitAndNeverFreeze`. Versão 0.9.35.0 (130).

Em aberto:
- [ ] Ver no Redmi: se o kick realmente leva o anel ao topo e se o tremor lê como movimento (não como ruído).
- [ ] Ajuste fino se precisar: `1.25` (altura do spectrum), `0.70` (empurrão do kick), `0.018 + 0.090` (tremor) e `0.020` (base).

### Vigésima sétima rodada (22/11, Premium com duas orelhas de verdade)

O fundador rejeitou o anel de linhas: "continua fazendo círculo em vez da orelha, parece outro círculo duplicado do círculo preto do meio". Regra dele: **somente DUAS orelhas**, que sobem no beat forte e somem no fraco/nulo, e mais intensidade.

Feito:
- [x] Anel de 160 linhas e eco interno de 131 ms **removidos** do `MASK`. Sobrou o disco + `earShape()`.
- [x] `earShape()`: cone com base larga e ponta fina (`pow(1−s, 0.55)`), base em `0.55·R`/`0.54·R` (em cima do disco) e eixo curvando para fora (`xc = baseX + lean·(0.25·s + 0.75·s²)`). Largura proporcional à altura (`0.46·len + 0.20·len·espessura`, teto `0.50·R`): nunca vira fio.
- [x] Intensidade: `hit = 1.00·kick + 1.10·beat + 0.30·intensidade`, `drive = 0.45·spectrum + 1.05·hit`, `f = pow((drive − 0.10)/0.90, 0.80)`, `len = 1.70·R·nível·f` com teto de quadro. Kick/beat forte → topo do quadro; sem áudio → `f` = 0 e a orelha fica dentro do disco, invisível.
- [x] Brilho pela altura (`grade = 0.40 + 1.10·f`, mais forte na ponta), raiz escura (`outside = smoothstep(0.86·R, 1.02·R, r)`), duas pontas quentes; `sway`/`breathe` leves em tempo de mídia.
- [x] COMPOSE mais intenso: halo `1.20 + 0.95·beat + 1.55·glowHit`, aro `0.62 + 0.42·beat + 0.30·glowHit`, luz das orelhas `1.30 + 0.95·beat + 1.10·glowHit`, paleta do raio em `1.5·R`.
- [x] Silhueta conferida fora do app (réplica em numpy do mask, f = 0 → 1,1): disco + duas orelhas com entalhe central, pontas finas, sumindo em f = 0.
- [x] `SpectrumPremiumTest`: `sceneIsOneHeadWithExactlyTwoEars` (conta 3 ocorrências de `earShape(`, proíbe `N = 160`, `blade`, `uLowHist`) e `earsRiseOnTheHitAndVanishInSilence`. Versão 0.9.36.0 (131).

Em aberto:
- [ ] Ver no Redmi: se o par lê como orelha no tamanho da tela e se o kick leva as duas ao topo.
- [ ] Ajuste fino: `1.70` (altura máxima), `0.50·R` (largura), `1.00/1.10` (peso do kick/beat), `0.10` (porta do silêncio).

### Levantamento (22/11, estrutura do Avee Player a partir do AVRX.zip)

O fundador subiu o APK do Avee Player para eu ver a estrutura de origem. `AVRX.zip` = `AVRX.apk`; em `res/raw/` estão os 18 presets de fábrica (`visualizer_0..17.json`, mesmo esquema do `.viz`) e **só** os shaders de pós — não há shader de spectrum, as barras são `GL_LINES` em código.

Achados (detalhados em `docs/AVEE_AVRX_STRUCTURE.md`):
- [x] Esquema: `Root → compositions[] → elements[]`, cada propriedade em `{v, t, o, tag}`. Tipos de nó: `Bars`, `AudioProvider`, `Composition`, `Image`, `Text`, `3DBox`, `Particles`, efeitos.
- [x] `Bars` não tem contagem de barras: `ShapePath` (Circle), `Segment1` (Line), `scale 0,37`, `heightScale 0,95`, `minHeightScale 0,009`, `audioProviderIndex`.
- [x] **A intensidade vem do `AudioProvider`**: o anel principal escuta **20–480 Hz**, `sampleOutCount 300`, `smooth 0,563`, filtro raio 1; as 6 camadas de eco usam 48–480 Hz com `smooth 2,5`/raio 5 e atrasos 200/151/131/121/110/100 ms.
- [x] Nosso gargalo: o `AudioAnalyzer` tem 64 bandas **log** de 20 Hz–20 kHz, então 20–480 Hz são ~10 bandas — reamostrar 300/64 pontos dessa faixa interpola pouco dado real.
- [x] O que já está fiel: `AveeCompositionGraph`, `AveeVizAudioRouter` (respeita `lowerHz/higherHz/smooth/outputMultiplier`) e `AveeGlesBarsPass` (Circle + Line, raio, gap, min/heightScale, multiplicador, cores).
- [ ] Se o fundador quiser, o próximo passo é a orelha do Premium usar a mesma faixa do reference (20–480 Hz) ponderando as bandas baixas — é o que faz o bumbo levantar o desenho no Avee. Nada foi alterado no shader nesta rodada.

### Vigésima oitava rodada (22/11, Premium lendo a tabela do Avee)

Pedido do fundador: fidelidade máxima à estrutura do Avee ("copie a estrutura, é a melhor que tem"). A orelha deixou de tirar a altura de uma média do espectro e passou a ler **a mesma tabela do reference**.

Feito:
- [x] `lowBar(x,row)` / `lowE(row)`: leem `uLowHist` — 96 barras lineares de **52,5 a 276 Hz**, tilt +5,4 dB/oct e suavização de 9 barras já assados no `BeatSyncCore.lowSpectrogram` (o app já copiava esse pipeline). Pesos `0.30/0.28/0.24/0.18` com mais grave primeiro, como o `hzLinearFactor = 1` do `.viz`.
- [x] As 4 capturas (100/131/151/200 ms) viraram **4 camadas de orelha** (`for (int l = 0; l < 4; l++)`), com brilho 100/40/26/16% e cada uma com a própria altura e inclinação → rastro no ataque, forma única em nota sustentada.
- [x] `refLevel(row)` com fallback (`fallbackE()`, bandas log 41–480 Hz) quando `uHasLow` é falso.
- [x] `hit = 0.55·kick + 0.55·beat + 0.20·intensidade` somado ao `drive`; `len = 1.70·R·nível·f`, piso de silêncio em 0,10.
- [x] `SpectrumPremiumTest`: novo `earsReadTheReferenceLowTableInFourCaptures`; lista de uniforms do MASK voltou a exigir `uLowHist`/`uHasLow`. Versão 0.9.37.0 (132).
- [x] `docs/AVEE_AVRX_STRUCTURE.md` §6: o que foi copiado do reference e o que ficou de fora de propósito.

Em aberto:
- [ ] Redmi: se o par sobe como no Avee e se o rastro das 4 capturas lê como movimento.
- [ ] Ajuste fino: `0.55` (peso do hit), `1.70` (altura máxima), ganhos dos fantasmas.
- [ ] Ideia para outro bloco: usar as 18 compositions de fábrica do `AVRX.apk` (`res/raw/visualizer_*.json`) como templates importáveis.

### Vigésima nona rodada (22/11, Spectrum Premium apagado)

O fundador testou e reprovou: "ficou ruim kkkkkkk". Pediu para apagar o Premium e colocar o `.viz` de verdade dentro do app.

Feito:
- [x] Apagados: `SpectrumPremiumShader.kt`, `SpectrumPremiumTest.kt`, `StudioScene.SPECTRUM_PREMIUM`, `StudioPreset.SPECTRUM_PREMIUM`, `premiumMaskProgram`/`premiumComposeProgram` e todos os ramos no `EternoGpuPreview`, `premiumMist` (settings/store/editor), entradas nas listas (Início, galeria, workspace, miniatura, painel, editor de cenas).
- [x] Migração: `VisualizerProjectStore.REMOVED_SCENES = setOf("SPECTRUM_PREMIUM")` → projeto antigo abre em Feline, preservado.
- [x] Versão 0.9.38.0 (133).

Continuado na mesma rodada (o `completo.viz` não existe no repositório; o fundador escolheu o `exem.viz`):
- [x] `exem.viz` → `app/src/main/assets/avee/exem.viz` (5,8 MB, `scene.json` + 20 artes).
- [x] `AveeFullVizArchive.importAsset()`: o asset passa pelo mesmo arquivo sem perdas da importação (`ingest()` compartilhado com o caminho `content://`).
- [x] `BundledAveeViz`: lista os `.viz` do APK, ingere uma vez e reusa via marcador `files/avee_bundled_scenes.json`.
- [x] `MainActivity`: na primeira abertura, sem `.viz` escolhido, aponta `referenceScenePath` + `nativeVizPreviewEnabled` para o embutido.
- [x] `StudioPreset.AVEE_REFERENCE.curatedFor` preserva `referenceScenePath`, `referenceSceneEditsPath` e `nativeVizPreviewEnabled` — antes aplicar o template zerava o caminho, então a cena nunca abria.
- [x] `BundledAveeVizTest` (3 casos). Versão 0.9.39.0 (134), 507 testes verdes, asset dentro do APK.

Em aberto:
- [ ] Redmi: o `.viz` de 22 composições roda sem tela preta? FPS?
- [ ] Quando o `completo.viz` chegar, é só substituir o arquivo em `assets/avee/`.
