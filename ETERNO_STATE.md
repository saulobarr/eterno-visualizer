> **Bloco 88 (1.87.0-sync-nativo, 2027-01-01):** fundador enviou 10 áudios reais e pediu a sincronização ao vivo nativa (tempo real) de volta ao laboratório, escolha na aba Áudio separada da Personalizar, analisador nativo mais complexo calibrado nos áudios sem overfit. Estudo: grave saturado, beat no médio/cowbell, slowed suave, transições. Novo modo 4 · Nativo ao vivo com banda/golpe/soltura/ganho e `attackHitsNative` multibanda adaptativo (só no teste); modos Avee não leem kicks; prévia = MP4; Beta oficial intacto. `SyncNativeBlock188Test`.
>
> **Bloco 87 (1.86.0-sync-lab, 2027-01-01):** vídeo do fundador no Teste Sync — shake só tremendo sem soco no beat e duas linhas rosas retas perto da capa. Causas: shake contínuo senoide×envelope sem ataque; contorno líquido da capa em Infinito duplicando as linhas do anel. Correção só no laboratório: três modos comparáveis (1 Avee puro contínuo, 2 Avee + soco por fluxo de ataque do envelope — padrão, 3 Soco Eterno = soco + tremida), contorno da capa Circular no teste, anel infinito ondulado intacto, prévia = MP4, Beta oficial sem mudança de comportamento. `SyncLabBlock187Test`.
>
> **Teste Sync (2026-12-31):** app separado `com.eterno.visualizer.synctest` (Eterno Teste Sync), release `teste-sync`, só AveePlayer: timeline sem kicks/grade, aba Áudio só Avee, shake contínuo do mesmo envelope das linhas. Não atualiza o Beta oficial nem mexe nos projetos dele. `AveeSyncTestBlock186Test`.
>
> **Bloco 85 (1.85.0-shake-direto, 2026-12-31):** vídeo 16:56 Foretoken Slowed — 1ª metade boa, drop com dois beats simultâneos fora de sincronia. Medição: envelope kick/grave satura no drop (nível 0,7–1,0), detector por nível da 1.84 redisparava na ondulação do 808 a cada ~130 ms (~63 hits vs ~35 beats a ~250 ms). Correção: hits por fluxo de ataque com proeminência, tempo no 1º quadro da subida, sem grade/predição; banda Tudo = fluxo mais forte entre bandas (transiente do cowbell conta), refratário 150 ms com dominante no tempo real, Misto mantém tempo direto. Réplica no áudio do vídeo: 36 hits, 34/35 beats, 2 extras. `ShakeSyncBlock185Test`.

> **Bloco 84 (1.84.0-shake-no-tempo, 2026-12-31):** vídeo 15:41 — linhas infinitas/visualizers perfeitos, shake fora da hora mesmo com Reação ao beat em Tudo. Causa: shake sempre usava kicks detectados, ignorando a fonte escolhida; hits antigos somavam com peso cheio sob o novo. Correção: shake dos ataques do sinal direto (banda escolhida, primeiro quadro da subida, refratário 120 ms), Misto deduplicado 70 ms, Kicks detectados como antes, grade intacta, antigos amortecidos 30%/12%, Cover + catálogo nas outras cenas, prévia = MP4. `ShakeSyncBlock184Test`.

> **Bloco 83 (1.83.0-kicks-no-tempo, 2026-12-31):** prints 14:08/14:12 — kicks automáticos errados/atrasados. Estudo Avee/.viz: beat contínuo, janelas curtas, ataque rápido; sem detector discreto nos templates. Causas: decoder ignorava priming/PTS (deslocava tudo ~23–46 ms), consolidação movia o golpe até 85 ms para o quadro mais forte, refinamento curto/simétrico, caixa sobre 808 virava kick, relógio da prévia arrastado. Correção: PCM alinhado por PTS, ataque mais cedo mantido, refinamento multi-escala 90 ms para trás, regra de caixa, relógio 16 ms error/3, cache v15, cartão com qualidade da grade + **Reanalisar kicks** (manuais ficam). `KickSyncBlock183Test`.

> **Bloco 82 (1.82.0-linha-continua, 2026-12-31):** print 13:17 — Infinito ok, mas as duas linhas cortadas em partes deslocadas. Causa: parâmetro ao longo da linha reaproveitava o perímetro da caixa (`per = fract(...)`), saltando no centro da linha de cima (espectro 0,75→1) e em cada emenda (fase da onda dupla reiniciava). Correção: parâmetro contínuo `infU` sem wrap no CoverStageShader (espectro em triângulo contínuo, fase/cor pelo próprio infU) — linha única sem cortes em qualquer tamanho/posição/tempo, todos os estilos de borda em Infinito; Circular opção, Infinito padrão, selo 30 visível. `LinhaContinuaBlock182Test`.
>
> **Bloco 81 (1.81.0-borda-infinita, 2026-12-31):** print 12:38 a 59% — a borda fechava num quadrado ondulado. Fundador pediu duas linhas retas infinitas e depois a opção: **Formato da borda: Infinito** (padrão, duas linhas retas de ponta a ponta, iguais em qualquer tamanho/posição, nunca fecham) ou **Circular** (contorno fechado ondulado, como no print). Vale no visualizador/contorno líquido e no composite fora do Cover; JSON padrão Infinito. Mesmo bloco: selo 30 sumiu a 59% (compensação de pixel da era do recorte apagava os dígitos na câmera contínua) — selo de volta visível por padrão em qualquer tamanho, número 0–999 padrão 30, tamanho/cor/mostrar-esconder; projeto antigo sem marcador reabre com número ligado.
>
> **Bloco 80 (1.80.0-template-continuo, 2026-12-31):** o fundador corrigiu o conceito (prints 11:29): nada de recortar a imagem pronta e colocar fundo/margem por cima — o template é sempre cheio e contínuo até as bordas da tela. "Tamanho geral" agora move a câmera da cena (campo de visão no vertex shader dos passes finais): diminuir afasta, o conjunto encolhe dentro da cena e aparecem as partes laterais que normalmente ficam fora do limite do celular; posição move câmera/conjunto sem buraco. Composite contínuo não recorta nem pinta margem; Tradicional (contínuo) padrão, Cheio contínuo, Moldura sobre a cena contínua, Refletor só opção explícita antiga com fundo ao redor só dentro dele. Projeto salvo abre cheio sem borda colorida.
>
> **Bloco 79 (1.79.0-sem-refletor, 2026-12-31):** o fundador acertou o diagnóstico — o "bug" era um refletor/espelhamento nas duas bordas ao diminuir o tamanho geral (prints 05:04, 61%), não só o selo 30. Causa: o fundo ao redor "Brilho desfocado" (1.76) amostragava o bloom com UV preso na borda, esticando as linhas neon pela margem; "Cheio" também esticava os pixels da borda. Correção: margem limpa sem amostrar cena/bloom (halo suave da cor de destaque), Tradicional (suave)/Moldura/Cheio sem espelhar e "Refletor (espelhado)" como opção explícita para quem gosta; espelho do catálogo só como efeito explícito desligado por padrão. Projeto antigo perde só o reflexo (bug), ajustes intactos.

# ETERNO_STATE — registro contínuo do projeto

**Atualizado:** 2026-12-30. **Fase ativa:** Fase 1 — evolução visual, novos templates de assinatura, efeitos GPU determinísticos e mixes longos.

- [x] Bloco 78, 1.78.0-catalogo-copiado (versionCode 221): selo 30 de volta, estável (uFrameScale compensa o AA do composite, anel com piso de pixel, dígitos dilatados); catálogo do Barras do Baile copiado e colado (CoverStagePanel idêntico) em todos os templates, cada controle ligado via CoverCatalogFx/overlays liberados; Caleidoscópio reage ao grave contínuo, amplitude dobrada. CatalogoCopiadoBlock178Test (5). **Regra definitiva de arquitetura do painel (fundador):** o catálogo completo do Shorts Barras do Baile / Player Preto é a **base obrigatória idêntica em todos os templates** (Shorts e longos), tudo funcional; personalizações especiais de cada template entram em **seção separada depois da base**, nunca substituindo a base. 
## Bloco 77 — Selo 30 desligado + personalização total sem exceção (30/12)
Fundador testou a 1.76: Shorts melhorou, mas o "30" dentro do círculo aparece de vez em quando e não deveria aparecer; e repetiu que ainda não colocamos o poder de personalização nos outros templates — "TUDO que tem nesse template coloca nos outros, sem exceção".
- [x] Bloco 77, 1.77.0-personalizacao-total (versionCode 220): selo "30" desligado por padrão em toda a família player (`CoverPlayerCustom.badge30`, JSON `playerBadge30` ausente = desligado, toggle "Selo 30 no círculo", uniform `uBadge30`; anel e arco de progresso ficam). Causa: dígitos herdados da Prévia 30s desenhados sempre que os controles estavam ligados, multiplicados pelo fade de abertura/fechamento — apareciam/sumiam com o player. Auditoria controle a controle do Barras do Baile × famílias; grupos compartilhados novos no composite para todos os templates (`TemplateFxCenter/Beat/Stage/Screen` + fundo/partículas estendidos, JSON neutro): Centro, capa e anel; Fundo e distorção; Vinheta, cor no beat e drop; Efeitos 2.0 (+ estilo/cor das partículas); Câmera de cinema, VHS e entrada. `PersonalizationCategory` com 19 categorias cobertas por toda família. Equivalentes de tela inteira onde o Cover usa máscara da capa; extras de conta (tela final, inscreva-se, lista) continuam no Cover. `PersonalizacaoTotalBlock177Test` (8); contratos de versão para 220.
- [ ] Teste no Redmi do bloco 77: baixar o Beta pelo link direto e confirmar que instala sobre o Eterno Studio Beta (só o aparelho confirma atualização por cima e projetos); Barras do Baile sem o 30 e com o selo ligado fixo; um template de cada família mexendo nos grupos novos (centro/anel, distorção, vinheta/cor no beat, Efeitos 2.0, cinema/VHS/fade); projeto antigo abrindo como salvo; exportar trecho e conferir prévia = MP4. Confirmar asset `Eterno-Studio-Beta.apk` na release beta (tamanho/data) antes de entregar.

## Bloco 76 — Personalização completa em todos os templates + acabamento da borda (30/12)
Fundador testou a 1.75: "Não mudou nada, tu só colocou tamanho e posição" — ele pediu TUDO do Barras do Baile/Player Preto em TODOS os templates. Print 23:09: linhas neon douradas cortadas retas nas laterais ao diminuir o tamanho geral. Grupo "Tamanho e posição" travado aberto ocupando espaço.
- [x] Bloco 76, 1.76.0-personalizacao-completa (versionCode 219): auditoria de categorias (capa/centro, fundo, barras/onda, cores, brilho, partículas, reação ao grave, efeitos, textos, tamanho/posição) por família em `PersonalizationCoverage`; grupos compartilhados no composite para todos os templates (`TemplateFxCustom` color/background/particles/reaction, JSON `templateFx` neutro; painel `TemplateFxPanel` pequeno com holder: Cores e brilho, Fundo e atmosfera, Partículas na cor de destaque, Reação ao grave e efeitos com tremida/pulso/RGB/onda de choque/gotas/lente/posterizar; campos antigos reusados sem duplicar); Paredão + Turbo/Laser com tamanho/posição do centro, barras abertas/fechadas (Turbo/Laser, uniforms novos) e tamanho do título; clássicos com espessura/quantidade de barras no Simples; capas sem player com atalhos de cor dos efeitos/anel. "Tamanho e posição" recolhível (nasce aberta, memória por família/cena/estilo via `collapseStateKey` + `PersonalizationGroup(stateKey)`). Acabamento da borda no composite (`edgeFinish` Suave/Moldura/Cheio + `backdrop` Preto/Brilho desfocado/Gradiente/Cor HEX; template novo nasce Suave+desfocado, projeto antigo sem os campos abre Cheio+Preto como salvo; fallback sem composite mantém enquadramento/margem preta). `PersonalizacaoCompletaBlock176Test` (9); contratos de versão para 219.
- [ ] Teste no Redmi do bloco 76: baixar o Beta pelo link direto e confirmar que instala sobre o Eterno Studio Beta (só o aparelho confirma atualização por cima e projetos); Barras do Baile novo diminuindo sem corte reto (Suave), Moldura e Cheio; recolher "Tamanho e posição" e trocar de template sem confundir; um template de cada família mexendo em brilho/saturação/escurecer fundo/partículas/tremida/pulso; Paredão e Turbo/Laser com centro/barras/título; projeto antigo abrindo como salvo; exportar trecho e conferir prévia = MP4. Confirmar asset `Eterno-Studio-Beta.apk` na release beta (tamanho/data) antes de entregar — 1.75 deu 404.

## Bloco 75 — Personalização geral: tamanho em todos os templates (30/12)
Fundador testou a 1.74, aprovou o Caleidoscópio, mas pediu (três vezes) a personalização do tamanho: Barras do Baile gigante cortando bordas/zonas do TikTok (print 19:47), personalização do Caleidoscópio escondida atrás de seção recolhida no Simples com aba "Palco e efeitos" (print 19:51), shake fraco, botões voltar/avançar espelhados.
- [x] Bloco 75, 1.75.0-personalizacao-geral (versionCode 218): holder `TemplateFrameCustom` (tamanho geral 40–135% + posição H/V, JSON `templateFrame`, ausente = 100% centrado = projeto antigo como salvo) aplicado no composite compartilhado (`uTemplateScale`/`uTemplateOffset`, margem preta real, blit fallback honrando enquadramento, prévia = MP4) — funciona em Cover Stage (player e capas), Paredão, Turbo, Laser, Spectrum Circular, Caleidoscópio, Feline e spectrum clássico. Grupo "Tamanho e posição" sempre aberto no topo de Personalizar → Visual (Simples e Avançado) com essenciais por família (barras abertas/fechadas, onda, HEX de destaque, shake do Caleidoscópio); painel completo abaixo; grupos lembram estado por título; aba Caleidoscópio = "Capa e efeitos". Barras do Baile novo nasce 82% + barras 100%. Shake Caleidoscópio padrão novo ~2× (110%) e faixa 0–300% em tremida/distorção/RGB/pulso separados, 0 desliga, sem flash; botões voltar/avançar desespelhados; guias TikTok só em prévia vertical. `PersonalizacaoGeralBlock175Test` (8); contratos de versão para 218.
- [ ] Teste no Redmi do bloco 75: atualizar o Beta (só o aparelho confirma atualização por cima e projetos); Barras do Baile novo com margem + tamanho geral em 40%/82%/135% e posições; Caleidoscópio Shorts e YouTube com tamanho/shake/cor no topo do Simples, shake 0%/110%/300% sem flash, botões na ordem; um template de cada família (Paredão, Turbo ou Laser, Spectrum, Player Preto, capa sem player) encolhendo o conjunto; projeto antigo abrindo como salvo; exportar trecho e conferir prévia = MP4.

## Bloco 74 — Player Caleidoscópio: cartão de vidro sobre a capa espelhada (30/12)
Fundador mandou vídeo de referência (cartão de player de vidro escuro sobre fundo caleidoscópio roxo feito da própria capa espelhada se mexendo; capa grande à esquerda; NOW PLAYING com mini equalizador; título/artista; forma de onda viva com tempo decorrido/restante; coração/voltar/pausar/avançar/fone; barra de volume; cartão treme/distorce no grave com RGB split; fade in/out) e pediu "igualzinho, só que com nossas melhorias" e **tudo personalizável**. Recriado original, sem assets de terceiros, identidade Saulo Songs (SS coroado no canto, série Marca rosa/roxo padrão, Roxo do vídeo como visual pronto).
- [x] Bloco 74, 1.74.0-player-caleidoscopio (versionCode 217): cena nova `KALEIDO_PLAYER` (`KaleidoPlayerShader.kt` um passe determinístico: caleidoscópio procedural da capa com cunhas espelhadas 4–16 girando pelo tempo de mídia + warp líquido no grave, fundos alternativos capa desfocada/preto puro/gradiente da marca, fallback sem capa; cartão glass com sombra/brilho de borda, capa/logo/SS, NOW PLAYING editável + mini EQ do espectro de 64 bandas, título/artista do atlas de texto do player, onda real da fita de intensidade `playerTape` com metade tocada colorida + linha de progresso + relógios decorrido/restante, botões SDF desenhados, volume com knob, tremida CPU + distorção + RGB split 3× só perto do cartão no kick/drop, pulso, fade in/out pela janela exportada `hookWindowUs`; sem flash, fallback escuro+título). Holders `KaleidoPlayerControls` (`card/backdrop/motion/wave/buttons/text/fade`, JSON `kaleidoPlayer` com padrões da referência, projeto antigo abre igual), presets YouTube 16:9 + Shorts 9:16 (cartão acima da legenda do TikTok) em Destaques/YouTube/Shorts/Assinatura, miniaturas próprias, busca "caleidoscopio"/"vidro"/"now playing" sem colidir com "player preto", troca de formato mantendo ajustes, painel PT-BR em seções com holder (visuais prontos Roxo do vídeo/Marca/Hardtekk/Limpo, séries + HEX livre, cartão/fundo/imagem/onda/botões/textos/reação/fade — praticamente cada elemento mostrar/esconder/ajustar), controles inertes escondidos, letra por cima liberada. `KaleidoPlayerBlock174Test` (7); contratos de versão para 217.
- [ ] Teste no Redmi do bloco 74: atualizar o Beta (só o aparelho confirma atualização por cima e projetos); Player Caleidoscópio nos dois formatos com funk e hardtekkk (caleidoscópio girando, cartão tremendo/distorcendo/RGB no drop sem enjoar, onda e tempos andando, fade abrindo/fechando); personalização nos extremos (cartão/capa tamanho e posição, fundo trocando, espelhos/velocidade, esconder cada botão e a onda/textos, HEX livre, tremida/distorção/RGB em 0% e máximo, fade desligado); projeto antigo abrindo igual; exportar trecho com drop e conferir prévia = MP4 nos dois formatos.

## Bloco 73 — Anel sólido padrão, duas logos no centro, tremida e título vivo (30/12)
Fundador aprovou a 1.72.0-spectrum-custom (PR #219, versionCode 215) como excelente; print com Saulo Songs Spectrum em anel sólido branco de ponta vermelha, círculo 83%. Pedidos: sólido como padrão, desempenho sem 200+ barras, estudo .viz a fundo (logos/textos, duas logos com transição constante, shakes/pulsos/glow/distorções leves) e implementação com controles PT-BR.
- **Estudo .viz (só leitura de `scene.json` dos 3 pacotes em `~/workspace/viz-study/`, sem executar código, sem copiar assets/presets):** Genesis = 12 composições nomeadas (00 master, 01 pós prism/bloom RGB+blur, 02 cena, 03 fundo foto, 04 edge light, 05 liquify aura, 06 barras cruas, 07 espelho, 08 raios glow, 09 bokeh, 10 **duas logos centrais** — uma Add (glow) e uma Alpha, escalas ~0,31–0,40 —, 11 HUD com 2 textos: tempo e artista-título). DarkCyan (44 composições, 52 imagens, 8 Bars: 6 Line espelhadas + 2 SharpBars brancas) e amostra_2 (51 composições, centro com 5 imagens empilhadas) repetem o vocabulário: imagens com `measureAnimationSpeed=TotalTimeAndBeat`, cor pulsando no Beat, tremida constante leve (ConstantShake + ConstantShakeRotLess) nas imagens do centro, giro lento TotalTime/TotalTimeAndBeat, entradas por TrackPosition, cópias borradas/aditivas como halo, liquify/RGB split/motion blur/pixel/FOV como distorção leve, e o master com MotionBlur em BeatCamShakeMore (posição) + Beat (escala) + BeatCamShakeRotMore — ou seja, logos/textos parados, o conjunto inteiro treme/pulsa/gira no beat. Barras sólidas lá = 6 Bars empilhados, AudioProviders de 300 amostras (52–500 Hz linear no Genesis; faixas variadas no DarkCyan), capturas 90–200 ms com atrasos escalonados, altura mínima ~0,01 e círculo 0,30–0,37: empilhamento reconstruído aqui num sistema só.
- [x] Bloco 73, 1.73.0-spectrum-duas-logos (versionCode 216): padrão sólido (fill 100%, pontas retas, **80 barras**) nos factories `circular()`/`sauloSongs()` e presets (Avee 96, Anel Sólido 80 — era 192 —, Neon 80 fill 85%, Saulo sólido), padrões neutros dos holders intactos (projeto antigo abre com o salvo; padrão novo só template novo, documentado). Desempenho: interpolação angular smoothstep entre centros de slot (borda contínua em 64–96), bandSmooth 5→3 taps (textura LINEAR), amostragem de barras só no anel alcançável (`nearBars`) e identidade só dentro do disco, fumaça pulada no preto puro; estimativa: ~40% menos amostras de banda por pixel no anel e zero nos cantos/interior do disco; opção 32–256 mantida; prévia = MP4. Centro com duas imagens (`SpectrumRingCenterFx`: logo principal + segunda logo `profileNameImageUri`/capa/nome, transição constante liga/desliga + velocidade + Suave/Zoom/Giro/Virada via `SpectrumRingFx.transitionMix` pelo tempo de mídia, pulso e glow das logos; fallbacks nome/capa), tremida grave/drop (`motion.shake`, padrão moderado 0,45–0,55 nos templates, 0 em projeto antigo), título com pulso/glow/tremida leve (`SpectrumRingTitleFx`, `drawStageFooterTitle` com parâmetros neutros — Paredão/palcos iguais; glow do TITLE_FS sem exigir recolor). Painel PT-BR em seções com holder (DUAS LOGOS NO CENTRO com aviso quando centro não é disco/logo, botões de imagem via `onPickNameArt`), busca "duas logos"/"transicao". Um sistema de barras só, fallback escuro+título, sem flash. `SpectrumTwoLogosBlock173Test` (7); contratos de versão para 216 e contagens 72/192/128 atualizadas.
- [ ] Teste no Redmi do bloco 73: atualizar o Beta (só o aparelho confirma atualização por cima e projetos); Saulo Songs e Spectrum Circular novos abrindo já sólidos e lisos com 80 barras (funk e hardtekkk), prévia fluida; duas logos alternando (trocar segunda imagem logo/capa/nome, estilos Suave/Zoom/Giro/Virada, velocidade, desligar transição e duas imagens); tremida no grave/drop em 0%/padrão/máximo sem enjoar; título pulsando/com glow/tremida; projeto antigo abrindo igual ao salvo; exportar trecho com drop e conferir prévia = MP4 nos dois formatos.

## Bloco 72 — Spectrum personalizável nível AveePlayer: tamanho, barras que fecham, cor de verdade (30/12)
Fundador testou a 1.71 e aprovou a melhora do Spectrum; feedback com print do Spectrum Circular 9:16: muito grande na tela e pouco poder de personalização. Quer ajustar tamanho/cor nas opções e preencher/juntar as barras até fechar completamente os espaços, nível AveePlayer. Objetivo: boa base Spectrum com muito mais personalização.
- [x] Bloco 72, 1.72.0-spectrum-custom (versionCode 215): padrão 9:16 menor (raio 0,34 + alcance 0,21 dentro da largura; 16:9 idêntico ao aprovado; única mudança visual em projeto antigo, documentada). Grupos novos em holders dentro de `SpectrumRingControls` (`size/bars/colors/motion/stage`, JSON aninhado com padrões neutros): tamanho do círculo/anel/disco/posição vertical/comprimento; **Preenchimento das barras** 0–100% (largura em cunha proporcional ao raio até 1,04× a fatia + altura suavizada entre vizinhas = anel sólido sem buracos em 100%), barras 32–256, espessura até 100%, altura mínima, pontas arredondadas/retas, direção fora/dentro/ambos (dentro/ambos desenha sobre a borda do disco); cor: séries mantidas, Personalizada com HEX de barras/apoio/ponta/brilho (campo com texto local, só propaga #RRGGBB completo), gradiente ao redor com 2ª cor HEX, opacidade das barras e do glow; comportamento: sensibilidade, ataque/queda contra bandas de 45 ms (padrões = visual aprovado), soco do grave, espelhar, pontinhos de pico, giro lento ligado/desligado + velocidade com sinal pelo tempo de mídia; centro disco/capa/logo/**SS com coroa** (sdS/sdCrown do Paredão)/sem centro, opacidade do centro, partículas on/off + quantidade, fundo profundidade/preto puro/capa desfocada (blur 5×5 de taps largos, renderer carrega a capa também nesse modo), título on/off + tamanho (`drawStageFooterTitle` ganhou `titleScale`). Presets de um toque no painel (`SpectrumRingPreset`: Avee Clássico, Anel Sólido 192 barras fill 100% pontas retas, Neon Marca, Saulo Songs) preservando enquadramento/título; trocar entre Saulo/Spectrum 16:9/9:16 mantém ajustes manuais (`sameRingFormat` inclui SAULO_SONGS; identidade do Saulo volta pelo preset do painel). Painel em seções pequenas com holder, nomes PT-BR claros, busca "anel solido"/"preenchimento". Um sistema de barras só, prévia = MP4, fallback escuro+título, sem flash. Demais Spectrum (Feline/Reborn/clássicos) sem mudança. `SpectrumCustomBlock172Test` (7); contratos de versão para 215.
- [ ] Teste no Redmi do bloco 72: atualizar o Beta (só o aparelho confirma atualização por cima e projetos); Spectrum Circular 9:16 menor por padrão e 16:9 igual; fechar as barras (Preenchimento 100% e visual Anel Sólido) sem buracos com funk/hardtekkk; extremos de tamanho do círculo/disco/posição, quantidade 32/256, direção dentro/ambos, pontas retas, cores HEX e gradiente, giro ligado, fundo preto puro e capa desfocada, centro SS e sem centro; projeto antigo abrindo igual (exceto 9:16 menor); exportar trecho com drop e conferir prévia = MP4 nos dois formatos.

## Bloco 71 — Três Shorts neon a partir do Player Preto (30/12)
Pedido do fundador: três Shorts 9:16 novos, mais complexos sem exagero, originais na identidade Saulo Songs, compondo a maquinaria Cover Stage existente e sem shader novo se possível.
- [x] Bloco 71, 1.71.0-shorts-neon (versionCode 214): `SHORT_COROA_NEON` (anel FRAME_PULSE rosa/roxo, contorno líquido roxo, purpurina, logo do canal), `SHORT_CAPA_ORBITA` (template 118% via `CoverPlayerCustom.templateScale`, anel CIRCLE rosa discreto com giro, brasas roxas) e `SHORT_BARRAS_BAILE` (anel NEON_BARS roxo nas bordas, destaque rosa, faíscas, barras 115%) — fábricas `shortCoroaNeon/shortCapaOrbita/shortBarrasBaile` copiando `shortBlackPlayer()` (player Prévia, gancho+loop, controles barras/tamanho do template herdados e funcionais), `bgBeatFlash = 0` e cartão elevado (`playerY > 0`) para a zona de legenda do TikTok. Galeria Destaques/Shorts/Assinatura, miniaturas próprias, busca sem acento sem colidir com "player preto"/"paredao" (nenhum dos três carrega essas palavras). Nenhum campo novo: JSON/projetos antigos iguais, prévia = MP4. `ShortsNeonBlock171Test` (6); contratos de versão para 214.
- [ ] Teste no Redmi do bloco 71: atualizar o Beta (só o aparelho confirma atualização por cima e projetos); os três Shorts com funk e hardtekkk (moldura/espectro/barras reagindo ao grave, título fora da legenda, nada cortado nas bordas); controles nos extremos (barras abertas/fechadas, tamanho do template, força/distância/espessura do anel, giro do circular); exportar trecho com drop e conferir prévia = MP4 e loop sem emenda visível.

## Bloco 70 — Spectrum Circular estilo AveePlayer, fim das barras duplicadas (29/12)
Fundador testou a 1.69 no Redmi: resto excelente, mas aba Spectrum estranha/simplona com barras duplicadas ("barras e bars" ao mesmo tempo), inclusive Saulo Songs Spectrum e Feline Reborn. **Causa-raiz:** a máscara do Reborn empilhava 4 sistemas — barras radiais densas + eco interno do espectro (131 ms) + linha de pico + 4 camadas de orelhas do Feline sobre as barras; Saulo Songs era preset sobre o Reborn e herdava tudo. Não era composite/camada genérica (o renderer já pulava SPECTRUM/PARTICLES genéricos nessas cenas). **Estudo .viz (saulobarr/Vizu-Pro):** pacotes AveePlayer/AVRX em camadas (master, bloom, fundo/edge/liquify, barras brutas, barras espelhadas, raios glow, bokeh, logos centrais, HUD); barras = vários elementos Bars empilhados com AudioProviders de captura 100–200 ms (~52–500 Hz linear, suavizado), altura mínima e círculo ~0,3 — esse empilhamento virava duplicação aqui. Estrutura reconstruída original num sistema só, sem copiar assets/presets/código e sem executar APK (arquivos de estudo em `~/workspace/viz-study/`, fora do clone).
- [x] Bloco 70, 1.70.0-spectrum (versionCode 213): cena nova `SPECTRUM_RING` (`SpectrumRingShader.kt` um passe: barras finas espelhadas com pontas em cápsula SDF, graves no topo, disco central capa/logo/nome, glow controlado, poeira discreta, fundo escuro com profundidade, soco no grave sem flash; compilação preguiçosa com fallback escuro+título; prévia = MP4 pelo tempo de mídia). Holder `SpectrumRingControls` (série/centro/quantidade 32–128/espessura/comprimento/círculo/glow/partículas/soco/espelhar/pontinhos de pico/título/HEX), JSON `spectrumRing` com padrões, painel com holder de 1 parâmetro, controles genéricos inertes escondidos (matriz do bloco 68), letra sobre a cena. Presets: Saulo Songs redesenhado na cena (branco/vermelho, disco preto; projeto antigo salvo como Saulo migra mantendo identidade e escolhas de barras; demais reaplicam o template), Spectrum Circular YouTube 16:9 + Shorts 9:16 na aba Spectrum com busca "aveeplayer". Reborn sem eco interno nem orelhas sobre as barras (Feline mantém as orelhas), barras mais finas, pico discreto. Clássico espelhado e fino com respiro do anel. `SpectrumRingBlock170Test` (8); contratos de versão para 213.
- [ ] Teste no Redmi do bloco 70: atualizar o Beta (só o aparelho confirma atualização por cima e projetos); Saulo Songs e Spectrum Circular nos dois formatos com hardtekkk e funk (barras limpas, um sistema só, graves no topo, disco/capa no centro, título fora da legenda no 9:16); controles nos extremos (quantidade/espessura/círculo/glow/partículas, espelhar desligado, pontinhos ligados, trocar série/centro e escolher capa/logo); Feline Reborn sem barras duplicadas e Feline com orelhas como antes; projeto antigo do Saulo abrindo no desenho novo com nome/logo; exportar trecho com drop e conferir prévia = MP4.

## Bloco 69 — Evolução 1.69: novos templates de assinatura, Paredão turbinado, letra nos palcos, efeitos de drop e mixes até 120 min (29/12)
Pedido do fundador após o estudo completo do repositório: executar todas as melhorias técnicas, novos templates e efeitos propostos.
- **Paredão de Som turbinado:** série **Personalizada** (`ParedaoSeries.CUSTOM`) com duas cores HEX próprias; modo central **Logo PNG** (`ParedaoCenterMode.LOGO`) aceitando logo transparente do usuário (com fallback para o SS coroado); switch **Mostrar título embaixo** (`showTitle`); **Sucção pré-drop** (`preDropSuction` — curva determinística nos últimos 0,42 s antes de cada drop em `ParedaoChoreography`, puxando o quadro, dessaturando e apertando a vinheta antes da explosão); **Onda de choque óptica** (`shockwave`) distorcendo o quadro no kick/drop; e **Chuva na lente** (`lensRain`) com gotas refrativas procedurais em GLES 3.0.
- **Letra sincronizada por cima de Paredão e palcos de assinatura:** `supportsLyricsOverlay` libera o `LyricsStudioPanel` (com switch "Palco e efeitos | Letra") sobre `PAREDAO`, `TURBO_DASH` e `LASER_CAGE`, renderizando pelo `CoverLyrics` existente com prévia = MP4.
- **Novos templates de assinatura (7 presets novos, prévia = MP4, zero flash/estrobo, miniaturas vetoriais exclusivas, busca na galeria):**
  1. **Painel Turbo · YouTube (16:9) e Shorts · Painel Turbo (9:16)** (`StudioScene.TURBO_DASH`, `TurboDashShader.kt`): cluster esportivo noturno com túnel de alta velocidade, conta-giros RPM com agulha que treme no corte de giro, barra F1 de 9 LEDs shift-light, display OLED central com espectro circular de 64 bandas e capa/SS/logo PNG.
  2. **Gaiola de Lasers · YouTube (16:9) e Shorts · Gaiola de Lasers (9:16)** (`StudioScene.LASER_CAGE`, `LaserCageShader.kt`): palco de baile com treliça metálica e LEDs no beat, 6 feixes moving-head varrendo névoa volumétrica, piso reflexivo molhado, telão LED P3 central com grade de micro-pixels e jatos de faíscas frias (cold sparks) nos kicks.
  3. **Player Brutalista · YouTube e Shorts · Player Brutalista** (`COVER_BRUTAL_OLED` / `SHORT_BRUTAL_OLED` sobre `COVER_STAGE`, sem adicionar campos ao `CoverStageControls`): fundo OLED puro, estética hardware minimalista em âmbar técnico, osciloscópio e BPM/tom.
  4. **Saulo Songs · Spectrum** (`SAULO_SONGS` sobre `FELINE_REBORN`): 72 barras brancas com ponta vermelha, disco central preto, impacto Phonk ACES e zero flash branco.
- **Efeitos globais GPU no `COMPOSITE_FS`** (padrão `0f`, custo zero quando desligados): `postShockwave` (onda de choque óptica de refração no kick) e `postLensRain` (gotas refrativas na lente), disponíveis no Avançado para qualquer cena e salvos no JSON do projeto.
- **Mixes longos destravados + prévia de 5 s do drop:** limite de exportação aumentado de 10 min → **120 min** (`MAX_FRAMES = 432_000`), spool AAC temporário em disco de 64 MiB → **256 MiB** (`ExportAudioSpool.MAX_BYTES`), e botão **"Testar 5 s do drop"** no rodapé do `EternoExportDialog` ao lado da prévia do início.
- **Correções técnicas:** VAO vazio dedicado em `StudioPostEffects` e `AveeGlesCompositionRunner` (com `GlUniformCache` e arrays reutilizados sem alocação por quadro), `CoverCache` em `MusicScreen` limitado por memória (16 MiB) em vez de contagem fixa, slider `Tamanho do visual` habilitado em `CYBER_REACTOR`, e `README.md` atualizado para 1.69.0 documentando a permissão `INTERNET`.
- [x] Bloco 69, 1.69.0-evolucao (versionCode 212): `EvolutionBlock169Test` cobrindo upgrades do Paredão, 7 novos presets/galeria/busca, `SignatureStageControls`, letra nos palcos, shaders GLES 3.0 + pós global, exportação 120 min/256 MiB/drop preview e hardening de VAO/cache. Contratos atualizados para 212 (`PolishBlockTest`, `VariantPublishingContractTest`, `MigrationGuideTest`, `CoverPlayerTest`, `MainScreensLogicTest`).
- [ ] Teste no Redmi do bloco 69: abrir Painel Turbo (16:9 e 9:16), Gaiola de Lasers (16:9 e 9:16), Player Brutalista e Saulo Songs Spectrum; testar no Paredão as cores personalizadas HEX, logo PNG transparente, ocultar título, sucção pré-drop, onda de choque e chuva na lente; ligar Letra sincronizada por cima do Paredão ou Gaiola de Lasers; testar o botão "Testar 5 s do drop" na exportação e conferir prévia = MP4; testar exportação de um trecho longo (>10 min) se houver mix disponível.

## Bloco 68 — Polimento geral: galeria, aviso de versão, controles honestos (29/12)
Terceira frente autorizada pelo fundador (Bloco C), entregue num lote só. **Galeria Criar:** categorias Destaques (nova tela inicial do Criar; a lista `featured` existia mas não aparecia), YouTube (era "Vídeos longos"), Shorts, Assinatura (Paredão + Player Preto nos dois formatos), Spectrum e Lyrics (cartão do estúdio de letra dentro da categoria, em vez de fixo no topo); LONG/SHORTS/SPECTRUM continuam particionando a galeria sem perda/duplicação, Destaques/Assinatura são visões curadas. Busca no topo, sem acento e por todas as palavras (`searchTemplates`/`searchTerms`/`normalizeSearch` em `MainScreensLogic`, lógica pura): nome, subtítulo, formato e apelidos (paredão/assinatura/baile, preto/vermelho, gato/orelhas, tiktok...). UI com `CreateGalleryHolder` + header de 1 parâmetro. **Aviso de versão nova** (`EternoUpdateCheck.kt` novo): leitura somente da API pública da release `beta` (título/corpo trazem a versão, asset `Eterno-Studio-Beta.apk` traz o link direto, com link conhecido de reserva), comparação x.y.z pura e testável (sufixos `-polimento`/`-preview` ignorados), cartão em Início e Exportações só no Beta oficial, **Baixar atualização** abre o link no navegador e **Agora não** dispensa aquela versão (SharedPreferences; versão mais nova reaparece), uma verificação por processo, falha silenciosa sem internet/erro, nunca baixa/instala sozinho. **INTERNET adicionada ao manifesto** (não existia; indispensável para o aviso, permissão normal sem prompt, só leitura da release pública — registrado aqui e no CHANGELOG). **Controles inertes** (`TemplateControlVisibility.kt` novo, matriz pura auditada no `EternoGpuPreview`): Cover Stage/Paredão escondem Resposta aos graves, Zoom no kick, macro Intensidade dos impactos (ganhos da pilha só movem cenas Feline no composite), Partículas genéricas, grupo Textos (nome central/cartão da música ignorados nessas cenas — cartão explicitamente pulado no renderer) e Imagens genéricas (logo/capa próprios na aba Visual), com nota apontando para a aba Visual; grupo Câmera e atmosfera some no Simples nessas cenas (ficaria vazio) e volta no Avançado com o pós que funciona em todas (câmera/vinheta/lente/grão/posterizar/flash); Força do kick detectado mantida (confiança do kick alimenta todas as cenas). Grupos REBORN (Fundo/Efeitos/Logo) só em Feline Reborn/Cyber Reactor, sem a frase placeholder nos outros; Imagens genéricas só onde imagem renderiza. Nada apagado: valores salvos permanecem e reaparecem no template que os usa. Grupos por cena depois da revisão: Paredão = grupo Paredão (Visual) + kick/pós; Cover = painel da capa (Visual) + kick/pós; Feline/Phonk/Reborn/Cyber = Cores/Forma/Ritmo/Cinema/Efeitos REBORN (só Reborn/Cyber)/Câmera/Textos/Imagens; clássicos/Aura/Crimson/Reference = genéricos que renderizam neles. Sem campo novo: projetos antigos iguais, prévia = MP4.
- [x] Bloco 68, 1.68.0-polimento (versionCode 211): `PolishBlockTest` (9) — categorias/busca cobrindo todos os presets, comparação/leitura de versão, dispensa por versão, matriz de controles inertes, holders/permissão/sem auto-instalação, versão. `MainScreensLogicTest` (partição primária) e contratos Variant/Migration atualizados para 211.
- [ ] Teste no Redmi do bloco 68: atualizar o Beta e conferir projetos; Criar abre em Destaques, buscar "paredao"/"player preto"/"capa" sem acento, categorias YouTube/Shorts/Assinatura/Spectrum/Lyrics achando tudo; aviso de versão só aparece quando houver release maior (na 1.68 instalada, nada deve aparecer — conferir também em modo avião, sem erro); no Paredão e num template de capa, Ritmo/Efeitos/Conteúdo sem controles mortos e com a nota, Avançado com vinheta/grão funcionando; projeto antigo abrindo igual e exportação curta prévia = MP4. Atualização por cima só o aparelho confirma.

## Bloco 67 — Paredão de Som, etapa 2: coreografia, atmosfera, TikTok, qualidade máxima (29/12)
Fundador testou e aprovou o MVP (bloco 65) no Redmi e autorizou a etapa 2 com qualidade máxima nível After Effects acima de tempo de exportação, prévia leve. Entregue num bloco só (coreografia + atmosfera + calibragem 9:16 + SSAA), adaptando a especificação ao que já existe: decisão musical no Kotlin (`ParedaoChoreography.kt` novo: pesos intro/verso/build/drop/break de `SectionMap.heaviness` + distância ao próximo drop + intensity/drop/kick, câmera virtual dolly/parallax/roll, multiplicadores de feixe/fumaça/brasas/chase; lógica pura testável, determinística pelo tempo de mídia), desenho no shader (ecos dos 4 kicks recentes de `recentKickAgesMs/Strengths`, chase de LED travado no `beatPhase`, tremor subpixel das bordas no build, névoa em 3 camadas + fumaça rente ao chão com centro limpo no drop, piso com faixas de LED refletidas + reflexo do módulo central + shimmer, brasas em 2 camadas com parallax; ECO na prévia corta a camada fina via `uDetail`). POST existente dosado por trecho no composite (bloom cresce build→drop, RGB split só no impacto do drop, grão +build; preset com grão 0,08; sem flash/estrobo). Layout único testável (`ParedaoLayout`): 16:9 idêntico ao MVP aprovado; 9:16 recolhido (parede 0,44×0,53 centrada em 0,23, painel SS 0,27×0,26 em 0,26, título centro −0,42 escala 1,05) — SS fora das abas/botões e título acima da legenda do TikTok (`SafeZones.TIKTOK`), corrigindo o título do MVP que caía na zona de legenda. SSAA espacial 1,5× viável e entregue: alvo de cena maior só na exportação com qualidade Máximo e controle ligado, composite reduz para a superfície do encoder (MP4 mesmo tamanho/codec); tetos em `ParedaoQuality.ssaaFactor` (saída ≤2,8 Mpx — 1080p sim, classe 4K volta a 1× — e textura maior dentro do `GL_MAX_TEXTURE_SIZE`); se o FBO maior falhar, `GpuTarget.create` já falha suave para o caminho direto existente. Prévia nunca paga SSAA. Controles novos agrupados em `ParedaoControls` (coreografia/câmera/fumaça/brasas 0–1,5/2, padrão 1; `maxQualitySsaa` padrão ligado; coreografia 0 = comportamento do MVP), JSON com padrões (projeto do MVP abre com mesma série/centro/empurrão + padrões da etapa 2), painel com holder de 1 parâmetro.
- [x] Bloco 67, 1.67.0-paredao-etapa2 (versionCode 210): `ParedaoEtapa2Test` (6) — seções distintas, determinismo/0%=MVP/sem mapa, zonas seguras TikTok + 16:9 intacto, SSAA só Máximo exportado com tetos, padrões/faixas/JSON/projeto MVP, shader/renderer/painel/POST sem flash. Contratos de versão (Variant/Migration) atualizados para 210.
- [ ] Teste no Redmi do bloco 67: atualizar o Beta e conferir projetos; Paredão 16:9 e 9:16 com hardtekkk e funk (intro/build/drop/break legíveis, drop no lugar, título fora da legenda no TikTok), controles novos nos extremos (coreografia 0% = MVP), projeto antigo do Paredão abrindo com mesma série/centro, exportar trecho no Máximo cronometrado (SSAA ligado/desligado) e conferir prévia = MP4. Tempo de exportação e atualização por cima só o aparelho confirma.
- [ ] Etapas seguintes da especificação, depois desse teste: supersampling temporal/motion blur de cinema (só se o tempo no Máximo permitir), calibragem fina final de bloom/grão/miniatura com o veredito do fundador.

## Bloco 66 — Um aplicativo só: migração guiada, identidade clara, variantes aposentadas (29/12)
Pedido do fundador (Bloco A): acabar com a confusão dos três aplicativos sem risco aos projetos. **Decisão registrada: estável (`com.eterno.visualizer`) e Alpha (`com.eterno.visualizer.alpha`) estão aposentadas e só o Beta é publicado** (`com.eterno.visualizer.beta`, mesma chave registrada, release `beta`, `Eterno-Studio-Beta.apk`). As variantes aposentadas continuam definidas/assinadas no `build.gradle.kts` só para um eventual APK de resgate (atualizar instalação antiga por cima para alcançar projetos); nenhum APK delas é publicado e o CI atual nem as compila. **Nome exibido:** o Beta mantém "Eterno Studio Beta" enquanto os aposentados estiverem no celular — renomear para só "Eterno Studio" não afetaria pacote/chave/projetos/atualização por cima (atalhos fixados poderiam manter o nome antigo em alguns launchers), mas criaria dois ícones com o mesmo nome do estável aposentado, recriando a confusão; renomear só depois que os antigos saírem e os projetos estiverem conferidos no Beta.
- [x] Bloco 66, 1.66.0-migracao-guiada (versionCode 209): `EternoMigration.kt` novo, composables pequenos com holder de 1 parâmetro. Identidade visível (nome/variante/versão lidos do pacote instalado) no rodapé do Início e no topo de Exportações, com aviso de aposentadoria. Seção "Trazer projetos de outro Eterno Studio" em Exportações: passo a passo PT-BR (Backup completo no antigo → "Restaurar backup aqui" no Beta → conferir → só então, se quiser, remover o antigo; nunca antes; se o antigo não tiver o botão, não apagar nada e avisar). Conferência pós-restauração visível e persistente na sessão (não só toast): `BackupReport` ganhou `projectsWithAudio`/`projectsWithCover`/`projectNames` (contados nos projetos restaurados de verdade; capa = `backgroundImageUri`/`bgMediaUri` nas configurações), cartão "Conferência do que veio" com contagens, nomes e avisos; toast também mostra projetos/música/capa. Restaurar segue aditivo; JSON antigo segue restaurando (conferência mostra 0 música/capa + aviso). `MigrationGuideTest` (6); `VariantPublishingContractTest` atualizado (209 + aposentadoria documentada, condicional dos três APKs mantida).
- [x] Publicação estável/Alpha reavaliada: sem caminho sem permissão Workflows — o CI atual só compila/publica o Beta (nenhum artefato estável/Alpha existe) e o conector GitHub não sobe asset binário de release; escrever `.github/workflows/build.yml` segue recusado (403, aplicativo Muse sem permissão Workflows). Como as variantes estão aposentadas, isso virou opcional/resgate, não bloqueio. Passo exato se um dia quiser os três APKs: liberar a permissão **Workflows** do aplicativo Muse nas configurações do GitHub (Settings → Applications/GitHub Apps → Muse → permissões do repositório) e pedir o envio, **ou** colar o conteúdo de `eterno-build-workflow-1.63.yml` em `.github/workflows/build.yml` pela interface web do GitHub.
- [ ] Teste no Redmi do bloco 66: atualizar por cima do Beta atual (1.65.0) e conferir que os projetos continuam lá (só o aparelho confirma); rodapé do Início e topo de Exportações mostrando "Eterno Studio Beta · Beta, o aplicativo oficial · versão 1.66.0-migracao-guiada (209)"; seção de migração em Exportações legível; restaurar um Backup completo de teste e conferir o cartão "Conferência do que veio" (projetos/música/capa/nomes) antes de qualquer remoção do aplicativo antigo. Não desinstalar nada antes dessa conferência.

## Bloco 65 — Paredão de Som, etapa 1/MVP visual (29/12)
Template de assinatura da especificação `paredao-de-som-spec.md`, **só a etapa 1**: cena nova `PAREDAO` com shader próprio (`ParedaoShader.kt`, um passe procedural SDF), parede de caixas (gabinete/cone/tweeter/parafusos/LED por caixa), cones empurrando no grave com onda radial do centro, LEDs em xadrez no hat, SS com coroa procedural no centro (modos SS / Capa / SS+capa), título/artista embaixo, halo/feixes/fumaça/piso simples. Presets Paredão de Som · YouTube (16:9, grade 7×4, `LANDSCAPE_1080`) e Shorts · Paredão de Som (9:16, grade 4×6, `PORTRAIT_1080`) na galeria e nos destaques, miniatura própria. Séries Marca (rosa/roxo padrão), Hardtekk (vermelho/laranja), Slowed e Funk pela mesma paleta. Controles agrupados em `ParedaoControls` (série, centro, empurrão do grave, luz de baile, abrir no drop + força) fora de `CoverStageControls` (limite JVM), JSON `paredao` com padrões, grupo visível só na cena, painel com holder de 1 parâmetro. Compilação preguiçosa com fallback escuro+título (padrão Aura) + guarda de entrada; sem flash/estrobo; decisão musical no Kotlin (`ParedaoFrameLogic`: envelope do kick e abertura do drop pelo tempo de mídia), desenho no shader; prévia leve pelos alvos de qualidade existentes, exportação no Máximo existente, sem supersampling novo.
- [x] Bloco 65, 1.65.0-paredao-mvp (versionCode 208): `ParedaoDeSomTest` (8) — presets/formatos, padrões JSON/projeto antigo, controles/faixas, assinatura de composable, shader/fallback. Contratos antigos de Shorts/Longos ajustados para a nova cena.
- [ ] Teste no Redmi do bloco 65 (antes de qualquer etapa seguinte): abrir os dois formatos sem fechar, trocar série e centro (SS/capa/SS+capa), empurrão do grave no mínimo/máximo, abertura no drop ligada/desligada, exportar um trecho no Máximo e conferir prévia = MP4 e o tempo de exportação.
- [ ] Etapas seguintes da especificação, uma por vez com teste no aparelho entre elas: 2) coreografia por seção (intro/verso/build/break, ecos de kick, chase no beatPhase, câmera dolly/roll); 3) atmosfera e chão (ATMOS/FLOOR elaborados, brasas, foco simulado, motion blur analítico); 4) calibragem fina (zonas seguras do TikTok, miniatura/bloom/grão finais); 5) qualidade máxima (SSAA espacial e, se o tempo permitir, supersampling temporal como opções, aviso térmico).

## Bloco 64 — Player Preto personalizável: barras vermelhas + tamanho do template (28/12)
Fundador aprovou o Player Preto no Redmi e pediu: aumentar/diminuir as duas barras vermelhas (mais aberto/fechado) e o template todo, para não ficar cortado na tela. Interpretação pelo código: as duas faixas vermelhas do player Prévia — linha de progresso com agulhas do espectro e forma de onda da fita com janela que enche.
- [x] Bloco 64, 1.64.0-player-preto-custom (versionCode 207): controles agrupados em `CoverPlayerCustom(redBars, templateScale)`, aninhado no holder existente `player3d` (`CoverStageControls` está no limite do construtor da JVM e não aceita nem mais um campo — lição VerifyError), padrão 1.0 = visual aprovado. Barras vermelhas 0,5–1,6 (espessura/altura das duas faixas + afastamento leve = aberto/fechado); Tamanho do template 0,4–1,35 via `CoverPlayerMath.effectiveScale` (capa/título/barras/onda juntos, anel acompanha, pontas da onda entram ao encolher via `uTemplateScale` no shader). UI só no ramo PREVIEW do grupo Player, PT-BR ("Barras vermelhas" quando o destaque é o vermelho do Player Preto, "Tamanho do template"); no PREVIEW substitui o slider antigo "Tamanho" (outros estilos mantêm). JSON `playerRedBars`/`playerTemplateScale` (prefixo player = look não remove); projeto antigo migra `playerSize` → `templateScale` e abre igual. Prévia = MP4 (mesmo renderer/tempo de mídia), sem flash novo. `CoverPlayerCustomTest` (5).
- [ ] Teste no Redmi do bloco 64: Player Preto Shorts e YouTube — Barras vermelhas no mínimo/máximo (aberto/fechado sem invadir título/assinatura), Tamanho do template diminuindo até caber inteiro e aumentando, exportar um trecho e conferir prévia = MP4.

## Bloco 63 — Backup completo + três pacotes atualizáveis (28/12)
Fundador aprovou a 1.62.0 no Redmi (estúdios abrem, Player Preto muito bom), mas não consegue atualizar o "outro aplicativo do Eterno Studio" onde tem projetos. Diagnóstico pelo repo/docs: três pacotes coexistem — estável `com.eterno.visualizer` (5.3, só `active_visual` na origem), Alpha `com.eterno.visualizer.alpha` (5.4.1) e Beta `com.eterno.visualizer.beta` (5.4.2+, único com chave registrada nos secrets). O workflow só compilava/publicava o Beta (debug); a variante release não tinha signingConfig (APK sem assinatura, nem instalável). Pacote diferente nunca atualiza por cima; e estável/Alpha antigos provavelmente foram assinados com chave debug perdida (local do Claude ou runner sem secrets), então mesmo o APK do pacote certo pode ser recusado por assinatura — incerteza honesta, sem acesso ao aparelho.
- [x] Bloco 63, 1.63.0-backup-completo (versionCode 206): release e novo build type `alpha` (initWith debug, sufixo `.alpha`, label Alpha) assinados com a mesma chave registrada `betaPersistent`. O Beta 1.63 publica pelo workflow atual e atualiza por cima do Beta instalado (mesmo pacote `com.eterno.visualizer.beta`, mesma chave). Os APKs estável/Alpha assinados existem no código, mas ainda **não são publicados**: o workflow novo que compila debug+alpha+release, verifica pacote/versionCode/assinatura única dos três APKs (aapt2+apksigner) e publica `Eterno-Studio-Beta.apk`, `Eterno-Studio.apk` e `Eterno-Studio-Alpha.apk` na release beta está pronto (arquivo `eterno-build-workflow-1.63.yml` guardado com o fundador), porém o aplicativo GitHub da Muse não tem permissão **Workflows** e o GitHub recusa o envio de `.github/workflows/build.yml` (403). Publicação dos três só quando o workflow entrar: fundador libera a permissão Workflows do aplicativo no GitHub ou cola o arquivo pela interface web. `VariantPublishingContractTest` trava o que está no nosso controle (variantes/pacotes/assinatura no Gradle + publicação Beta atual) e, se o workflow dos três APKs começar a entrar, exige ele completo.
- [x] Backup completo v2 (`StudioCompleteBackup.kt`): ZIP via SAF com manifesto + mídias embutidas (música do projeto e toda referência content://file:///caminho interno nas configurações — capa, logo, fundo, vídeo de fundo, elementos, fonte da letra), tokens `eterno-media:` no JSON, restauração aditiva para `filesDir/backup_media/<id>/` com caps anti zip-bomb/traversal e avisos PT-BR do que ficou de fora (ex.: pasta de cena .viz). Backup JSON v1 continua exportando/importando. Loaders de capa/logo/fundo aceitam `file://` só dentro das pastas privadas; índice de projetos aceita áudio `file://.../backup_media/...`. UI em Exportações com holder `BackupActions`.
- [ ] Teste no Redmi do bloco 63: baixar o APK do nome certo para o outro aplicativo e tentar atualizar por cima (sem desinstalar); se recusar por assinatura, fazer Backup completo no aplicativo que tem os projetos já atualizado (ou JSON se for versão antiga com backup) e Restaurar no Beta, conferindo música/capa vinculadas. Não desinstalar nada antes de confirmar os projetos no destino.

## Bloco 62 — Correção do crash de entrada dos estúdios (28/12)
O fundador instalou a 1.61.0 e os estúdios continuaram fechando; os prints do relatório do MIUI mostraram a causa real: `VerifyError` do verificador do Android rejeitando a classe `VisualizerEditorKt` ao carregar (register v2 Long High Half vs Integer). Não era shader/GPU — a hipótese do bloco 61 estava errada e a guarda de renderer não cobre erro de carregamento de classe Compose.
- [x] Bloco 62, 1.62.0-editor-fix (versionCode 205): `VisualizerEditor` era ~1.400 linhas com 24 parâmetros (2 Long) + Composer + 4 máscaras $changed. Agora recebe um holder (`VisualizerEditorArgs`); as 8 abas, cabeçalho, prévia, tela cheia e rota de exportação foram para `VisualizerEditorTabs.kt` (classe própria, funções pequenas, estado compartilhado via `EditorTabContext` com MutableStates). Mesmo tratamento nos painéis do caminho de entrada: `EternoPersonalizationPanel` (holder `PersonalizationPanelArgs` + abas em `EternoPersonalizationTabs.kt`), `LyricsStudioPanel` (holder `LyricsStudioPanelArgs`) e `CoverStagePanel` (~1.570 linhas → 3 seções em `CoverStagePanelSections.kt`). Minify já era desligado no beta, então não era R8. Visual e comportamento iguais; sem campo/controle novo. EditorVerifyErrorContractTest (4) trava assinatura ≤2 parâmetros e tamanho do método.
- [ ] Teste no Redmi do bloco 62: entrar no estúdio do visualizer e no de lyrics, abrir o Player Preto (Shorts e YouTube) e exportar. Se ainda fechar, print do erro de novo.

## Bloco 61 — Player Preto (28/12)
Pedido do fundador: templates novos no estilo das referências que ele separou (player minimalista de fundo escuro), começando pelo preto com vermelho do hardtekkk; bem trabalhado com os efeitos que o app já tem, mas rápido de gerar vídeo e postar nos canais de funk + hardtekkk.
- [x] Bloco 61, 1.61.0-player-preto: templates Shorts · Player Preto e Player Preto · YouTube sobre o player Prévia (fundo preto, capa pequena com contorno líquido vermelho, título/artista, progresso vermelho com selo "30", forma de onda vermelha com janela que enche). Efeitos existentes: brasas, contorno de luz, bloom, brilho na capa, soco nos kicks fortes, player 3D, drop Phonk, seções; sem flash forte. A cor de destaque do Prévia passou a pintar o player inteiro (branco mantém o visual antigo). CoverBlackPlayerTest (4). Sem controles novos; projetos antigos abrem iguais.
- [x] Proteção de entrada dos estúdios (mesmo bloco/PR): o fundador relatou que a 1.60.0 abre, mas fecha sem mensagem ao entrar no estúdio do visualizer ou no de lyrics (blocos 54–60 sem teste no Redmi; o CI não compõe a tela do editor). `EternoGpuRenderer` agora guarda `onSurfaceCreated`/`onDrawFrame` (primeira falha registrada, quadros seguintes em preto, sem loop de erro; superfície nova tenta de novo), os 8 shaders base ligam via `linkBase` com runCatching e programa recusado (0) é pulado em todos os usos (fundo preto, composite vira blit da cena, blur/título/barras desligados). `EternoDiagnostics` grava etapa/cena/info log/pilha em `Android/data/com.eterno.visualizer.beta/files/diagnostico-eterno.txt` e um handler global registra fechamentos fora do renderer antes do handler anterior. Rede de segurança de composição não é viável sem refatoração (a recomposição do Compose roda fora da pilha de quem chama o editor; um try/catch em volta da chamada não captura), por isso o registro global é a rede dessa camada. StudioEntryGuardTest (5). Sem permissão nova, sem campo novo, visual igual sem erro.
- [ ] Teste no Redmi do bloco 61 (e do lote 54–60, ainda pendente): entrar nos dois estúdios; se algo falhar, enviar o `diagnostico-eterno.txt`. Merge só com CI verde e o fundador dizendo "pode mesclar".

## Lote dos blocos 47+ — Shorts e novidades para o YouTube (12/12)
Pedido do fundador: "Adicione visualizador em volta da capa para shorts tmb, alguns efeitos VHS não aparecem nos shorts. Adicione mais coisas para longos e shorts."
- [x] Bloco 47, 1.47.0-shorts-parity: o visualizador em volta da capa roda em volta do card do player nos Shorts (os 15 estilos, abrindo junto com o card). Os efeitos VHS e de tela agora aparecem nos Shorts: sobre o fundo preto (antes só 3 dos efeitos ligavam o palco) e, com "Fundo e capa", também por cima do card, num passe próprio depois dele.
- [x] Bloco 48, 1.48.0-travel-fx: fundos Hiperespaço, Túnel neon e Show de lasers; a viagem acelera a cada kick e salta no drop (distância integrada da lista de kicks, determinística). Looks "Salto no hiperespaço" e "Festa de lasers".
- [x] Bloco 49, 1.49.0-shorts-stickers: "Engajamento · Shorts" — adesivo "Ative o som" no começo e balão de pergunta pedindo comentário (repete a cada N s), pulsando no kick.
- [x] Lote 47–49 aprovado pelo fundador ("Pode mesclar"), PRs #185–#187 mesclados.

## Lote dos blocos 50+ — correções e novidades (12/12)
Pedido do fundador: "Pode mesclar e já começa corrigindo as limitações e implementar novas coisas".
- [x] Bloco 50, 1.50.0-card-ring-hook: o anel em volta do card dos Shorts fica colado no card durante o zoom e o tremor do gancho.
- [x] Bloco 51, 1.51.0-now-playing: aviso "Agora tocando / A seguir" para mixes, feito a partir da lista de faixas.
- [x] Bloco 52, 1.52.0-youtube-text: título, descrição com capítulos e hashtags prontos para copiar. O rodapé do canal fica salvo no aparelho.
- [x] Bloco 53, 1.53.0-templates-3: templates Mix ao vivo, Hiperespaço, Shorts Festa de lasers e Shorts Túnel neon.
- [x] Lote 50–53 aprovado pelo fundador ("Aprovado" / "Pode"), PRs #188–#191 mesclados.

## Lote dos blocos 54+ (12/12)
Pedido do fundador: "Então pode implementar outras coisas novas". Observação: a contagem "3, 2, 1" já existe desde a 1.43 (grupo Gancho).
- [x] Bloco 54, 1.54.0-moments-shorts: vários Shorts de uma música, um por melhor momento.
- [x] Bloco 55, 1.55.0-youtube-loudness: volume no padrão do YouTube (-14 LUFS, BS.1770), opcional.
- [x] Bloco 56, 1.56.0-thumb-ab: 3 thumbnails para o teste A/B do YouTube. Obs.: a legenda .srt da letra já existia (LyricsWriter).
- [x] Bloco 57, 1.57.0-maintenance: manutenção pedida pelo fundador ("faça uma manutenção e veja se não tem nenhum erro"). 848 testes passando. Lint: 6 erros reais corrigidos (tema API 27, BOM no Lyrics.kt, OptIn do Media3), 5 alarmes falsos de indentação conferidos. Otimização: cache das posições de uniform (GlUniformCache) no motor de vídeo e no Lyrics, cerca de 500 buscas por quadro a menos.
- [x] Bloco 58, 1.58.0-lyrics-fade-logo: pedido "foco total no Lyrics Studio". Fade in/out do vídeo (cor, atalhos) e do áudio exportado na mesma curva (LyricFadeMath). Logo: 8 animações novas, entrada/saída (8 tipos), atraso, brilho neon, sombra, reflexo (LyricLogoMotion + LOGO_FS novo). LyricsFadeLogoTest (7).
- [x] Bloco 59, 1.59.0-lyrics-worlds: 10 fundos procedurais novos (Aurora, Pôr do sol retrô, Plasma, Nebulosa, Oceano, Lava, Caleidoscópio, Seda, Dobra estelar, Nuvens) com paleta própria; 6 camadas novas (Pétalas, Confete multicor, Bolhas, Chuva digital, Brilhos, Corações). Conferido renderizando os shaders em WebGL2 (Chromium/SwiftShader). LyricsWorldsTest (5).
- [x] Bloco 60, 1.60.0-lyrics-text-fx: 7 efeitos de texto novos (Holograma, Neon falhando, Degradê em movimento/arco-íris, Cromado, Pixelado, Fogo, Glitch em blocos) no TEXT_FS, todos com intensidade e reação ao beat. Conferidos renderizando o TEXT_FS com um atlas gerado no navegador (WebGL2). LyricsTextFxTest (4).
- [ ] Teste no Redmi do lote 54+ (agora 54–60: sete blocos sem teste, acima do limite de 3–4; o fundador pediu o lote de manutenção + Lyrics em 12/12).

## Lote dos blocos 44–46 — áudio (12/12)
Pedido do fundador: "se der para deixar mais sincronizado e fiel, sem deixar nenhuma batida de fora nem os mais fracos seria top. Fiel eu digo o áudio todo, tem que saber analisar tudo."
- [x] Bloco 44, 1.44.0-kick-precision: Analisador 3.4 — kick no milissegundo (envelope fino de 1 ms, ataque real) e golpes fracos até -24 dB, sob pad e em semicolcheias rápidas. Medido em material sintético: erro ±3 ms (antes ±17 ms no 808), 100% dos golpes, nenhum falso. Cache da análise v14 (as músicas são analisadas de novo).
- [x] Bloco 45, 1.45.0-tap-calibration: "Calibrar com toques" — o usuário toca a cada kick que ouve e o app mede o atraso da saída escolhida (alto-falante, fone, Bluetooth), salvo por saída. Só a prévia; o MP4 não usa o ajuste.
- [x] Bloco 46, 1.46.0-grid-lock: "Travar na grade" (opcional, desligado) — kicks até 30 ms fora do tempo encaixam na grade do beat (semicolcheias), com a grade alinhada aos kicks firmes de cada trecho; viradas ficam onde estão. Prévia e vídeo iguais; apagar à mão não leva vizinho; kicks à mão perto da grade encaixam junto.
- [x] Teste no Redmi do lote 44–46: aprovado pelo fundador ("Aprovado, pode mesclar"), PRs mesclados.

## Lote dos blocos 40–43 (12/12)
Pedido do fundador: "um upgrade nos vídeos shorts, quero algo foda" e "Pode implementar nos shorts e longos também, faça tudo".
- [x] Bloco 40, 1.40.0-drop-director: subida antes de cada drop e explosão nele (Phonk, Trap, EDM, Funk).
- [x] Bloco 41, 1.41.0-beat-edit: edição automática no beat (zoom-soco, chicote, rampa, flash invertido, corte espelhado, tranco), estilos TikTok, Suave, Pesado e Limpo.
- [x] Bloco 42, 1.42.0-player-3d: player 3D (inclina e respira com o beat na capa e no cartão, vidro que entorta o fundo, piso espelhado, espectro na borda do cartão, rastro de movimento).
- [x] Bloco 43, 1.43.0-hook-loop: gancho no 1º segundo (Soco do escuro, Batida, Clarão), contagem 3, 2, 1 até o drop e loop perfeito.
- [x] Teste no Redmi do lote 40–43: aprovado pelo fundador em 12/12 ("Pode mesclar"). PRs #178–#181 mesclados.

## Lote dos blocos 36–39 (12/12)
Pedido do fundador: mais partículas, mais distorções no fundo, mais estilos e opções no cartão de abertura, brilho passando com opção de reagir ao beat (acelera sem voltar), mudar a cor do fundo, da capa, dos dois, geral ou original. Tudo dos vídeos longos também nos Shorts.
- [x] Bloco 36, 1.36.0-color-sheen: cor da imagem (Original, Fundo, Capa, Fundo e capa, Geral) e brilho passando que só anda para a frente (reage ao beat ou passa sem reagir). O cartão do player dos Shorts segue a cor, a grade e as faixas pretas.
- [x] Bloco 37, 1.37.0-particles-plus: 7 partículas novas (Confete, Bolhas, Pétalas, Estrelas, Neve, Fogos, Purpurina), também nos Shorts.
- [x] Bloco 38, 1.38.0-bg-distort: Ondulação, Caleidoscópio, Lente, Fatias no kick, Espelho e "Reage ao kick" no fundo.
  - Lição: `CoverStageControls` chegou ao limite de 255 argumentos do construtor na JVM (`ClassFormatError: Too many arguments`). Ajustes novos da Capa entram agrupados em data classes (ex.: `distortFx: CoverDistortFx`), nunca como campos soltos.
- [x] Bloco 39, 1.39.0-opening-plus: cartão de abertura com Glitch, Máquina de escrever, Impacto, Cortina e Luxo; opções de fundo, saída, posição, tamanho e linha.
- [x] Teste no Redmi do lote 36–39: aprovado pelo fundador em 12/12 ("Aprovado, pode mesclar"). PRs #174–#177 mesclados.

## Lote dos blocos 32–35 (12/12)
Pedido do fundador: efeitos estilo After Effects, vídeo em loop no fundo ajustável, mais profundidade nas tremidas, mais visualizers nas bordas do quadrado, movimentos suaves e diferentes, templates novos de Shorts e de vídeo longo, "me sentir numa edit de cinema". Ficam fora: karaokê, cubo 3D e keyframes.
- [x] Bloco 32, 1.32.0-bg-media: vídeo ou imagem no fundo, em loop pelo tempo de mídia, com tamanho, enquadramento, desfoque, brilho, contraste, saturação, velocidade e "quando" (sempre, drops, fora dos drops).
- [x] Bloco 33, 1.33.0-cinema-camera: câmera de cinema (Aproximação, Órbita 3D, Grua, Drone, Cortes no beat) com paralaxe; Profundidade 3D até 200% e tremidas Headbang 3D, Gelatina 3D e Impacto.
- [x] Bloco 34: novos visualizers nas bordas do quadrado (Barras neon, Fagulhas, Fita de luz, Moldura pulsante, Osciloscópio) e cor arco-íris. 
- [x] Bloco 35: efeitos de cinema (grade de filme, faixas pretas 2.39:1, risco anamórfico, rampa de velocidade) e 5 looks de cinema (Cinema épico, Trailer, Noite neon, Filme noir, Shorts de cinema).
- [x] Teste no Redmi do lote 32–35: aprovado pelo fundador em 12/12 ("Testando e aprovado, mescla"). PRs #169–#173 mesclados.

## Lote dos blocos 28–31 (11/12)
Pedido do fundador: "pode mesclar e continuar com o desenvolvimento".
- [x] Bloco 28, 1.28.0-cd-cassette: capa em CD e em fita cassete, girando pelo tempo de mídia, com scratch ou rebobinar no drop.
- [x] Bloco 29, 1.29.0-cover-shatter: a capa quebra em cacos 3D em cada drop e volta ao lugar, pelo tempo de mídia.
- [x] Bloco 30, 1.30.0-opening-card: cartão de abertura com 3 estilos (Cinema, Vidro, Neon), chamada, título, linha e artista.
- [x] Bloco 31, 1.31.0-track-list: lista de faixas para mixes, com a faixa atual destacada e cópia dos capítulos para o YouTube.
- [x] Teste no Redmi do lote 28–31: APK 1.31.0 aprovado pelo fundador; PRs #165, #166, #167 e #168 mesclados.
- [ ] Depois: keyframes na Capa, fundo alternativo, cubo 3D, karaokê nos Shorts, loop perfeito.

## Lote dos blocos 24–27 (11/12)
Pedido do fundador: "O resto pode implementar". Fica fora o Shorts do drop, que ele prefere exportar manualmente.
- [x] Bloco 24, 1.24.0-safe-zones: guia de área segura dos Shorts na Capa, com avisos, "Mover para a área segura" e "Diminuir até caber". PR #161.
- [x] Bloco 25, 1.25.0-vinyl: capa em vinil girando, com rpm, selo e scratch no drop. Revisões de determinismo e GLES aplicadas. PR #162.
- [x] Bloco 26, 1.26.0-subscribe: botão "Inscreva-se" animado e genérico, com seta, clique, sino e repetição.
- [x] Bloco 26: opção em inglês ("SUBSCRIBE" / "SUBSCRIBED") pedida pelo fundador; revisões de determinismo e GLES aplicadas (scissor, mip do texto, atlas mantido). PR #163.
- [x] Bloco 27, 1.27.0-progress-tags: 5 estilos de barra de progresso (Linha, Onda, Neon, Blocos, Espectro), tempo passado/total e etiqueta de BPM e tom. O tom é detectado na análise (cache v13).
- [x] Teste no Redmi do lote 24–27: aprovado pelo fundador (APK 1.27.0). PRs #161 a #164 mesclados na `main` com autorização ("pode mesclar").

## Merge (11/12)
- [x] PRs #139 a #159 (1.6.0 a 1.23.0) mesclados na `main` em ordem, com autorização do fundador ("pode mesclar todos que passaram da aprovação").

## Transições e efeitos de tela, 1.23.0-screen-fx (11/12)
- [x] Transições: Chicote, Rodopio, Virada 3D, Rebobinar VHS, Choque RGB e Estrobo.
- [x] Efeitos: Fita ondulando, Barra de interferência, Profundidade de campo, Brilho estourado, Duotone e Retícula.
- [x] Looks: Sonho 3D e Fita gasta.
- [x] Teste no Redmi: aprovado pelo fundador (blocos 20–23, APK 1.23.0).

## Shakes com profundidade, 1.22.0-depth-shakes (11/12)
- [x] Pancada 3D, Porta 3D, Paralaxe, Terremoto, Dolly zoom e Espiral, com o controle "Profundidade 3D".
- [x] Teste no Redmi: aprovado no lote dos blocos 20–23.

## Visualizadores em volta da capa, 1.21.0-cover-rings (11/12)
- [x] Espinhos, LED, Onda dupla, Círculo de barras, Órbita e Ondas sonoras. Espessura e giro ajustáveis.
- [x] Teste no Redmi: aprovado no lote dos blocos 20–23.

## Tamanho da capa, 1.20.0-cover-size (11/12)
- [x] Tamanho de 12% a 125%, largura máxima de 40% a 100%, atalhos e cartão dos Shorts até 40%.
- [x] Teste no Redmi: aprovado no lote dos blocos 20–23.

## Templates 2.0 — 6 templates novos, 1.19.0-templates-2 (11/12)
- [x] Longos: Neon Lateral, Horizonte (sem capa) e Contorno Líquido. Shorts: Pôster neon, Aurora de vidro e Horizonte (sem capa).
- [x] Mecânicas novas, todas editáveis: capa visível ou não, posição X/Y da capa, fundo preto ou em cor profunda, lugar do nome e linha de onda.
- [x] Teste no Redmi: aprovado pelo fundador (blocos 16–19, APK 1.19.0).

## Efeitos 2.0 — fundo, capa e frente, 1.18.0-effects-2 (11/12)
- [x] Grade neon, poeira flutuante, aurora, contorno líquido (também nos Shorts), raios de luz e bokeh. Todos ajustáveis.
- [x] Shorts com fundo preto: os efeitos de fundo, o logo e as partículas aparecem sobre o preto.
- [x] Teste no Redmi: aprovado no lote dos blocos 16–19.

## Criar por categoria, 1.17.0-create-categories (11/12)
- [x] Aba Criar com Vídeos longos, Shorts e Spectrum; nada foi removido.
- [x] Teste no Redmi: aprovado no lote dos blocos 16–19.

## Shorts — capa e nomes nítidos na prévia, 1.16.2-sharp-shorts (11/12)
- [x] O cartão do player é desenhado depois do passe da câmera, no tamanho da tela. Só a prévia estava desfocada; o MP4 já saía nítido.
- [x] Teste no Redmi: aprovado no lote dos blocos 16–19.

## Shorts — Prévia 30s sem barras, 1.16.1-preview-bars (11/12)
- [x] Botão "Barras da música" (só no Prévia 30s): desligado, fica só o quadro enchendo.
- [x] Teste no Redmi (aprovado pelo fundador).

## Analisador 3.3 — kick separado do 808, 1.16.0-audio-808 (11/12)
- [x] Nota de 808 sem clique reage com metade da força, só em música onde o kick clica. Medido nas 4 músicas de estudo (arquivos fora do repositório).
- [x] A prévia usa a análise sempre que ela está pronta, como o MP4. O botão "Kick independente" saiu do editor.
- [x] Testes JVM (`Kick808Test`).
- [x] Teste no Redmi: aprovado pelo fundador (11/12), junto com 1.13.0, 1.14.0 e 1.15.0.

## Letra — linha de tradução, 1.15.0-lyrics-translation (11/12)
- [x] Liga e desliga, em cima ou embaixo, tamanho, distância, opacidade e cor. Tradução por frase, colar tudo, ou .lrc com duas linhas no mesmo tempo (ida e volta).
- [x] Testes JVM (`LyricsTranslationTest`).
- [x] Teste no Redmi: aprovado pelo fundador (11/12).

## Capa — tela final do YouTube, 1.14.0-end-screen (11/12)
- [x] Liga e desliga, duração de 5 a 20 s, 3 arranjos, textos, molduras-guia, escurecimento e cor. Parada (depois da câmera), para encaixar no YouTube Studio.
- [x] Testes JVM (`CoverEndScreenTest`) e render no PC em WebGL2, em 16:9 e 9:16.
- [x] Teste no Redmi: aprovado pelo fundador (11/12).

## Shorts — 3 templates de player, 1.13.0-shorts-player (11/12)
- [x] Estudados os 5 vídeos de referência do fundador: 3 estilos (Prévia 30s, Player de vidro, Cápsula de ondas), redesenhados no estilo do Eterno, sem marcas de terceiros.
- [x] Player é uma camada da Capa (looks, kit, tremida, letra e exportação continuam valendo). Controles com liga e desliga para tudo.
- [x] Renderizado no PC em WebGL2, em 16:9 e 9:16.
- [x] Teste no Redmi: aprovado pelo fundador (11/12).
- Pedido do fundador (11/12): depois disso vêm a tela final (com liga, desliga e ajustes), a linha de tradução (com liga e desliga) e a melhoria do áudio (kick separado do 808).

## Prévia segue a música sem PCM, 1.12.1-preview-clock (11/12)
- [x] Sem o "Kick independente (PCM)" ou durante a análise, a prévia agora segue a posição do player (pausa, pulo, velocidade), não um relógio próprio. Editor sem música mantém a animação livre.
- [x] Exportação sem PCM: o tempo dos shaders segue o quadro exportado, não a velocidade do render.
- [x] Teste no Redmi: aprovado pelo fundador (junto com 1.11.0 e 1.12.0, 11/12).

## Capa · YouTube — letra em cima da capa, 1.12.0-cover-lyrics (11/12)
- [x] Personalizar da Capa ganha "Capa e efeitos | Letra". A letra usa o próprio Lyrics Studio (texto, sincronia, linha do tempo, estilo, animação, efeitos, ritmo), sem a aba Fundo: o fundo é a capa.
- [x] Desenhada no mesmo alvo da cena, antes da composição final: aparece na prévia e no MP4 igual. A thumbnail não leva letra (o título grande é o texto dela).
- [x] Teste no Redmi: aprovado (11/12).
- Decisões do fundador (11/12): capítulos automáticos ficam para depois; Shorts vai seguir um modelo que ele vai enviar; nada de looks de lyrics para phonk.

## Capa · YouTube — thumbnail automática, 1.11.0-cover-thumbnail (08/12)
- [x] Na tela de exportação: "Thumbnail do YouTube · 1280×720". A própria cena, desenhada pelo mesmo motor do MP4, no golpe mais forte logo após o drop (ou onde o player parou), com o título grande por cima.
- [x] Fundador aprovou no Redmi os blocos 6 e 7 ("o resto está perfeito"); o áudio ainda será refinado.
- [x] Teste no Redmi: aprovado (11/12).

## Capa · YouTube — posição livre dos textos e do logo, 1.10.0-text-position (08/12)
- [x] Música, assinatura e logo ganham "Posição horizontal" e "Posição vertical" (de 0% no canto até 100% no outro lado). Nunca saem da tela e guardam a borda de segurança.
- [x] Projetos antigos ficam no canto (0%). Os looks prontos não mexem na posição; o kit do canal guarda a posição.
- [x] Teste no Redmi: aprovado.

## Analisador 3.2 — som direto, 1.9.0-audio-direct (08/12)
- [x] Sinal direto por banda (Kick, Grave, Médio, Tudo), filtrado no tempo a 44,1 kHz e guardado por quadro (cache v5, `beatsync-v11`).
- [x] A Capa reage ao som de verdade em cada golpe, não só aos kicks detectados. Modos: som direto, kicks detectados, misto.
- [x] Avanço de exibição na prévia (2 quadros, 8–50 ms) para o visual não chegar atrasado na tela. O MP4 não usa.
- [x] Conferido nas 4 músicas de estudo (gráfico JVM): pulsos em golpes que o detector antigo perdia.
- [x] Teste no Redmi: aprovado (o áudio ainda será refinado).

## Capa · YouTube — looks prontos, kit do canal e logo animado, 1.8.0-cover-logo (08/12)
- [x] 6 looks de um toque; kit do canal aplicado a todo projeto novo da Capa; logo no canto com 6 animações.
- [x] Teste no Redmi aprovado pelo fundador (blocos 3, 4 e 5).
- [ ] Depois do teste: thumbnail automática, Shorts do drop, fundo alternativo, exportação profissional, keyframes, kick contra o 808.

## Capa · YouTube — partículas e visualizador em volta da capa, 1.7.0-cover-particles (08/12)
- [x] Partículas no kick (faíscas, brasas, fumaça, chuva neon, raios) e visualizador em volta da capa (barras, onda, contorno, pontos), tudo pelo tempo de mídia.
- [x] Conferido em render WebGL2 sem tela (os 9 estilos).
- [x] Bloco 5 feito em seguida (1.8.0).
- [x] Teste no Redmi: aprovado junto com os blocos 3 e 5 (ver 1.8.0).

## Capa · YouTube — trechos da música e transições, 1.6.0-cover-sections (08/12)
- [x] Trechos calmo/pesado detectados uma vez por análise; efeitos reduzidos no calmo e inteiros no drop; transições clarão, preto, zoom e glitch.
- [x] Conferido nas 4 faixas do fundador contra o perfil de energia.
- [ ] Plano aprovado ("pode implementar tudo"): bloco 4 partículas + visualizador em volta da capa; bloco 5 presets por canal + logo animado; depois do teste no Redmi: thumbnail automática, Shorts do drop, fundo alternativo, exportação profissional, keyframes, kick contra o 808.
- [x] Teste no Redmi: aprovado junto com os blocos 4 e 5 (ver 1.8.0).

## Capa · YouTube — VHS, tela, vinheta e cor no beat, 1.5.0-cover-fx (08/12)
- [x] Vinheta do fundo que sobe só com batida forte e sai suave; cor no beat (capa, escolhida, arco-íris, saturar); sensibilidade.
- [x] VHS (tracking, linhas, cor vazando, varredura, chuvisco/falhas, cor de fita, reação ao kick), aberração de lente, CRT, mosaico no kick. Camada: fundo e capa, ou só fundo.
- [x] Testado no Redmi pelo fundador (08/12): aprovado ("ficaram perfeitos"). Mesclado no PR #138.

## Capa · YouTube — tremida no beat e movimentos, 1.4.0-cover-motion (08/12)
- [x] Tremida só nas batidas escolhidas (kick, kick forte, caixa, tempo, 1º tempo, 2 e 4; a cada 1/2/4/8), com força, frequência, duração e rotação.
- [x] 6 estilos: Soco, Tremor, Chicote, Giro, Quique, Glitch. Alvo: câmera inteira (com overscan), só a capa ou só o fundo.
- [x] Movimento aleatório: Deriva (igual), Flutuar, Órbita, Oito, Pêndulo, Câmera na mão, Respirar.
- [x] Testado no Redmi pelo fundador (08/12): aprovado. Mesclado no PR #137.

## Analisador 3.1 — phonk slowed + reverb, 1.3.0-slowed-sync (07/12)
- [x] Kicks em faixas slowed: subida contra o pico recente (ignora o tremor do 808), 808 que volta depois do silêncio conta como golpe, prioridade para a batida. Cache `beatsync-v10`.
- [x] Estudado com 4 faixas do fundador e sintéticos com kicks conhecidos. MONTAGEM e CHOD ainda têm poucos kicks visíveis.
- [x] Testado no Redmi pelo fundador (08/12): aprovado ("está bom"). Mesclado no PR #136.
## Capa · YouTube — textos, 1.2.0-cover-texts (07/12)
- [x] Nome da música/artista e assinatura nos cantos, entrada e saída automáticas, barra de progresso (desligada). Nos dois templates.
- [x] Nome da música com "Quando aparece" (início e final por padrão, 8 s) e efeito "Revelar" estilo legenda de TV.
- [ ] Decisão do fundador: em clipes (TikTok, intervalo, prévia rápida), entrada/saída e barra contam a música inteira, não o trecho.
- [x] Testado no Redmi pelo fundador: aprovado.

## Capa · YouTube — 1.1.0-cover (07/12)
- [x] Removidos da galeria: Estúdio Noturno · Cinema, Void Singularity, Liquid Chrome, Cyber Overdrive, VHS Analog Hell (projetos antigos continuam abrindo).
- [x] Cena `COVER_STAGE` com dois templates: Capa em Destaque (do fundador) e Vitrine Eterna (criação do agente). Testes JVM e revisão em WebGL2.
- [x] Testado no Redmi pelo fundador em 07/12 com o APK 1.1.0: aprovado ("ficou excelente"). Detalhes do teste (prévia, exportação 1080p/4K, vertical) não foram registrados. Mesclado no PR #133.

## Repositório público (05/12)
- [x] Auditoria de segurança e licenças: nenhum segredo em 93 commits / 865 blobs.
- [x] Removidos `AVRX.zip` e `*.viz` da árvore; avisos de fontes corrigidos; documentação open source em inglês.
- [ ] O `AVRX.zip` e os `.viz` **ainda estão no histórico**. Limpar exige reescrever o histórico (force-push), o que só será feito com autorização do fundador.
- [x] Licença do app: **GPL-3.0-only**, escolhida pelo fundador em 05/12. Bibliotecas extraídas no futuro: proposta Apache-2.0.
- [ ] Ativar "Private vulnerability reporting", Dependabot alerts e secret scanning (Settings → Security; o token do agente não tem permissão).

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

### Vigésima rodada (25/11, `fix/aac-encoder-delay`, 0.9.28.1 / 124)

- [x] `ExportAudioTrack.kt` (`AacPriming.compensate` / `declaredDelayUs`): atualiza `primingUs` em `INFO_OUTPUT_FORMAT_CHANGED`, evita subtração dupla quando o codec/extrator já emite PTS negativo e aplica compensação de `encoder-delay` declarado também no caminho `copyAac` (`.m4a`/`.aac` com `startUs == 0`). Testes novos em `AacPrimingTest.kt` (aprovado no Redmi pelo fundador em 25/11).

### Vigésima primeira rodada (25/11, `fix/viz-intro-curtain`, 0.9.28.2 / 125)

- [ ] `AveeVizDebugRules.isIntroDarkCurtain` + `VisualizerSettings.vizSkipIntroCurtain` (padrão ligado, reversível em Composições): suprime overlays pretos gigantes animados por `TrackPosition` que cobriam 7–9% iniciais da faixa no `.viz` de referência; `AveeVizAnimation.scale` também avalia `MeasureScale` (`TrackPosition`) pelo tempo de mídia (`Prévia = MP4`). Testes em `AveeVizIntroCurtainTest.kt`.

### Vigésima segunda rodada (25/11, `refactor/eterno-viewmodel`, 0.9.28.3 / 126)

- [ ] `EternoAppViewModel.kt` (`EternoAppState` + `EternoAppViewModel : AndroidViewModel`): extrai os estados de navegação, projeto ativo, reprodução, exportação e `BeatSyncSession` de `EternoApp()` (`MainActivity.kt`) para um `ViewModel` com ciclo de vida preservado em mudanças de configuração e limpeza em `onCleared()`. Testes em `EternoAppViewModelTest.kt`.

### Vigésima terceira rodada (26/11, `fix/viz-auto-preview`, 0.9.28.4 / 127)

- [ ] `VisualizerEditor.kt` (`applyImportedVizSettings`): ativa automaticamente `nativeVizPreviewEnabled = true` ao importar um arquivo `.viz` (mantendo `nativeVizPreviewComposition = 0`), para que a cena `.viz` apareça de imediato sem precisar habilitar manualmente em Composições. Testes em `AveeVizImportAutoPreviewTest.kt`.

### Vigésima quarta rodada (26/11, `feat/viz-effects-fidelity`, 0.9.28.5 / 128)

- [ ] `AveeGlesEffectPass.kt` + `AveeGlesCompositionRunner.kt`: adiciona suporte a `PixelEffect` (`uMode == 9`), `MirrorEffect` 4 quadrantes (`HorizontalAndVertical`), `EdgeEffect` com alfa de borda visível e `RgbSplitEffect` sem deslocamento vertical espúrio quando `splitAmount == 0`. Testes em `AveeVizEffectsFidelityTest.kt`.

### Vigésima quinta rodada (26/11, `feat/cyber-reactor-spectrum`, 0.9.29.0 / 129)

- [ ] `CyberReactorShader.kt` + `StudioScene.CYBER_REACTOR` + `StudioPreset.CYBER_REACTOR`: novo spectrum nativo 60 FPS determinístico pelo tempo de mídia (`Prévia = MP4`), com anel duplo em contra-rotação, arcos orbitais, núcleo 3D wireframe/Fresnel, raios volumétricos no kick, colapso no drop, fundo `GRID` e reflexo molhado no chão. Testes em `CyberReactorTest.kt`.

### Vigésima sexta rodada (26/11, `feat/ultimate-reborn-cinema`, 0.9.30.0 / 130)

- [ ] **Reborn Cinema Engine (`CinemaEngine.kt` + `FelineAveeShader.POST` + `StudioPreset.REBORN_CINEMA`):** motor óptico/cinematográfico determinístico sem passe FBO extra (`Prévia = MP4`, zero alocações por quadro): modos `Âmbar Noturno` (`#F8910E`), `Phonk Overdrive` e `EDM Anamórfico`; flare anamórfico horizontal no kick/drop; micro-shake amortecido de sub-grave e respiração de câmera no drop; aberração cromática radial nas bordas (preservando nitidez do logo central); tone-mapping fílmico ACES (evitando estouro branco de bloom no pico); barras Cinemascope 2.35:1 reativas ao drop; preset flagship `Estúdio Noturno · Cinema` e desbloqueio dos painéis Reborn para `CYBER_REACTOR`. Testes em `CinemaEngineTest.kt`.

### Vigésima sétima rodada (26/11, `feat/eterno-studio-revolution`, 1.0.0-revolution / 140)

- [ ] **Eterno Studio 1.0 Revolution (ruptura criativa autoral):**
  - **Motor Visual Generativo (`AudioBandSplitter.kt` + `GenerativeWorldShader.kt` + `StudioScene.GENERATIVE_WORLD`):** 4 universos SDF / raymarching / domain warping separados em 4 bandas físicas (Sub-bass 20–90 Hz, Kick/Punch 90–250 Hz, Vocais/Médios, Agudos/Hi-hats) com escala de qualidade `ECO`/`BALANCED`/`HIGH` e pós-processamento via `PostCamera` + `CinemaEngine`: `Void Singularity`, `Liquid Chrome`, `Cyber Overdrive` e `VHS Analog Hell`.
  - **Lyrics Studio Cinético (`LyricsStyle.kt` + `LyricsMotion.kt` + `LyricsRenderer.kt`):** 4 movimentos físicos novos (`KINETIC_SLAM`, `GLITCH_SLICE`, `LIQUID_REVEAL`, `KINETIC_BOUNCE`), 4 presets tipográficos (`STUDIO_AMBER`, `CYBER_GLITCH`, `PHONK_HELL`, `CHROME_LUX`) e os 4 mundos generativos ao vivo integrados no `BG_FS` do Lyrics Studio com contraste automático.
  - **UX & Faxina:** removido arquivo legado morto `StudioWorkspace.kt` (10 literais de cor removidos de `DesignSystemContractTest`); adicionado `StudioXyPad` (Pad XY interativo Energia × Caos) em `EternoAlive.kt` / `EternoPersonalizationPanel.kt`. Testes em `AudioBandSplitterTest.kt`, `GenerativeWorldTest.kt` e `LyricsKineticTest.kt`.
