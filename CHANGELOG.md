# Changelog — Eterno Studio

Mudanças técnicas registradas em ordem cronológica, separando código, CI e teste real no dispositivo.

## [1.87.0-sync-nativo · Nativo ao vivo de volta ao laboratório] — 2027-01-01

- Fundador enviou 10 áudios reais (phonk/funk/slowed/hardtekk) e pediu: estudar e calibrar de forma geral, trazer a sincronização ao vivo nativa do app (tempo real, de antes do AveePlayer) de volta ao Teste Sync como opção comparável, escolha na aba Áudio separada da Personalizar, analisadores mais complexos principalmente o nativo. Reforço: testar beat a beat e kick a kick, sem deixar nenhum caso para trás.
- Estudo dos 10 áudios: sub/kick carregam 50–90% da energia; grave acima de meia escala 18–59% do tempo (saturação/808 segurado); transiente do beat muitas vezes no médio (cowbell), alguns sem kick de verdade; ataques slowed sobem em vários quadros; energia salta nas transições/drops. Detector atual (voz igual entre bandas) gerava 149–242 hits/min com 14–25% de intervalos curtos em várias faixas (subdivisões/chapéu/ondulação).
- Novo modo **4 · Nativo ao vivo** no laboratório, escolha em Áudio → Resposta sonora (saiu da Personalizar), com banda/golpe/soltura/ganho do tempo real. Analisador nativo aperfeiçoado (`attackHitsNative`, só no teste): evidência ponderada multibanda (kick/grave lideram, médio corrobora ou carrega, Tudo só sussurra), subida multi-escala 1+3 quadros, limiar local adaptativo ±0,75 s, supressão de ondulação de 808 saturado e de chapéu sozinho, dominante em 140 ms no tempo real, primeiro quadro da subida, sem grade/predição. Réplica nos 10 áudios: hits/min caem para perto da batida principal sem apagar os kicks (ex.: Toc Toc 242→~165, Imitadora 235→~170, Foretoken e Ghostface mantêm a contagem).
- Timeline do teste volta a guardar kicks/rítmo para o nativo usar de fallback; modos Avee não leem kicks (drive/fx sobrescrevem e o shake não cai mais para a lista detectada). Um template só, prévia = MP4, Beta oficial sem mudança de comportamento.
- Testes: `SyncNativeBlock188Test` (cowbell sem kick com grave saturado, slowed suave, intro calma→drop, chapéu/808 segurado sem disparo, dobra rápida, modo nativo força Tempo real e mantém banda, escolha na aba Áudio, versão 1.87.0/230).

## [1.86.0-sync-lab · Laboratório de sincronização no Teste Sync] — 2027-01-01

- Vídeo do fundador no Eterno Teste Sync: "parece que não tem shake, tipo no BEAT, kick ou etc fica só tremendo" e duas linhas estranhas perto da capa que não tinha antes. Causa do shake fraco: o teste usava só shake contínuo proporcional ao envelope (senoide × nível), sem soco no ataque. Causa das linhas rosas retas: o contorno líquido da capa em modo Infinito desenhava duas retas coladas na capa, duplicando as linhas infinitas onduladas roxas do anel.
- Laboratório com três modos comparáveis no mesmo trecho (Personalizar → Tremida no beat → Sincronização): **1 · Avee puro** (contínuo, como estava), **2 · Avee + soco** (padrão novo: envelope Avee nas linhas/barras + soco dos ataques reais do envelope por fluxo, primeiro quadro da subida, sem lista de kicks, grade ou predição), **3 · Soco Eterno** (soco + tremida contínua por cima). Partículas e relógio de kick seguem o modo. Prévia = MP4.
- No Teste Sync o contorno da capa fica Circular (em volta da capa, como o desenho original); o anel mantém as linhas infinitas onduladas. Beta oficial sem mudança de comportamento (campo novo `syncLabMode` com padrão, ignorado fora do teste).
- Testes: `SyncLabBlock187Test`.

## [Teste Sync · AveePlayer separado] — 2026-12-31

- Pedido do fundador após testar a 1.85: app de teste separado, sem atualizar por cima do Beta oficial, só com o sistema AveePlayer de áudio para isolar a sincronização — suspeita de que o analisador em tempo real e o modo Avee estavam se misturando no app principal.
- Novo build type `syncTest`: pacote `com.eterno.visualizer.synctest`, nome **Eterno Teste Sync**, mesma chave registrada, release própria `teste-sync` com `Eterno-Teste-Sync.apk`. Instala ao lado do Beta; projetos do oficial intactos.
- No teste, kicks/grade/rítmo são removidos da timeline antes do renderer; aba Áudio/Resposta sonora só AveePlayer; Reação ao beat só Avee; shake contínuo proporcional ao mesmo envelope das linhas/barras, sem lista de hits. Espectro/envelope PCM no tempo de mídia continua (é o que iguala prévia e MP4), sem detecção de kicks.
- Testes: `AveeSyncTestBlock186Test`.

## [1.85.0-shake-direto · Shake do ataque real, sem adivinhar beat] — 2026-12-31

- **Vídeo 16:56 (Foretoken Slowed):** primeira metade reage muito bem; após a transição/drop, com dois beats ao mesmo tempo (kick + 808/cowbell), o shake sai fora da hora — "ele está tentando adivinhar aonde está o Beat e sai muito tarde ou muito cedo". O AveePlayer não tem etapa de análise tentando adivinhar beats: é reação direta e contínua ao som.
- **Medição no vídeo:** antes da transição (~9 s) quase não há banda de kick e os beats vêm do cowbell (médio); no drop o envelope de kick/grave satura (nível ~0,7–1,0, nunca cai abaixo do gate) com beats reais a cada ~250 ms. O detector da 1.84 disparava pelo NÍVEL moldado: com o nível sempre alto, cada ondulação do 808 segurado virava "subida" e o shake redisparava no limite do refratário (~130 ms) — ~63 hits no drop contra ~35 beats, metade entre os beats. As linhas estavam certas porque leem o envelope contínuo, sem decisão discreta.
- **Correção:** hit do shake agora nasce do FLUXO de ataque (velocidade de subida do envelope), com pico e proeminência, tempo no primeiro quadro da subida — reação ao som que já chegou, sem grade, predição ou deslocamento. Grave segurado tem nível mas não tem fluxo, então não redispara. Na banda Tudo, cada banda tem voz igual (fluxo escalado pelo ataque típico dela), porque o transiente do beat muitas vezes mora no cowbell enquanto o grave está saturado. Dois ataques a menos de 150 ms: fica o dominante, no tempo real dele. No Misto, o tempo do som direto manda na fusão (kick detectado perto não puxa o shake para antes/depois do ataque audível). Direto continua o padrão; análise de kicks segue como ferramenta opcional (editor/modos), não como base da sincronização. Na réplica do detector sobre o áudio do vídeo: 36 hits no drop, 34/35 beats acertados, 2 extras (antes ~63 hits).
- **Duas opções lado a lado para testar:** novo modo **Avee · tempo real** (padrão em projeto novo; projeto salvo mantém o modo dele) — coloca o áudio e tá pronto, tudo segue o espectro direto sem depender da análise de kicks; **Som direto** (banda escolhida), **Misto** e **Kicks detectados** mantêm a personalização de beat/kick, que continua existindo como ferramenta. Alternar em Personalizar → Reação ao beat e comparar no mesmo trecho.
- Testes: `ShakeSyncBlock185Test` — drop saturado sem disparo dobrado, transição intro→drop, beats simultâneos com eco, ataques irregulares sem encaixe em grade, grave segurado sem redisparo, Misto mantém tempo direto, versão 1.85.0 (228). Prévia = MP4, catálogo/template cheio/linhas infinitas/selo 30 intactos.
- Pendente: teste no Redmi no mesmo trecho do vídeo e confirmar o asset na release beta antes de entregar o link.

## [1.84.0-shake-no-tempo · Shake no tempo do som] — 2026-12-31

- **Vídeo 15:41:** com alguns áudios bom, com outros péssimo; a linha infinita/visualizers praticamente perfeitos e o shake fora da hora, mesmo com Reação ao beat na música toda (Tudo).
- **Causa:** o shake ignorava a fonte escolhida em Reação ao beat e sempre usava a lista de kicks detectados, enquanto linhas/visualizers seguiam o som direto — quando a lista discordava do som, o shake atrasava/adiantava. Além disso, hits antigos ainda tocando (decay longo, beats rápidos) somavam com peso cheio sob o hit novo, lendo como tremida na hora errada.
- **Correção:** shake nasce dos ataques do mesmo sinal direto das linhas (banda escolhida Kick/Grave/Médio/Tudo, tempo = primeiro quadro da subida, refratário 120 ms, gate pela sensibilidade); Misto une som direto + kicks deduplicado (70 ms, fica o mais cedo); Kicks detectados mantém o modo antigo; gatilhos de grade (tempo/compasso) seguem na grade; sem sinal direto, fallback para kicks. Hit novo manda: antigos amortecidos (30%/12%). Princípio do fundador: um sinal só, tudo igual e sincronizado como no AveePlayer — a mesma lista de hits alimenta shake, partículas e o relógio de kick do palco (shader, pós-câmera, cinema), Player 3D e vinheta leem o mesmo drive contínuo das linhas. Vale no Cover Stage e no shake do catálogo das outras cenas; prévia = MP4, catálogo/linhas/selo/template cheio intactos.
- Testes: `ShakeSyncBlock184Test` — ataque no tempo, grave segurado não redispara, Direto ignora lista errada, Misto deduplica, hit novo domina, descanso entre beats, versão 1.84.0 (227).
- Pendente: teste no Redmi com o mesmo áudio do vídeo e confirmar o asset na release beta antes de entregar o link.

## [1.83.0-kicks-no-tempo · Kicks automáticos no tempo] — 2026-12-31

- **Prints 14:08/14:12:** kicks automáticos "na maioria das vezes sai errado e atrasado", mesmo ajustando o atraso. Estudo do AveePlayer/.viz (Vizu-Pro): o beat deles é valor contínuo das barras graves com janelas curtas de captura e ataque rápido/queda suave; os templates não trazem detector de kicks discretos, então os princípios foram aplicados de forma original, sem copiar código/assets.
- **Causas do atraso:** o decoder da análise prendia o primeiro PTS em zero e ignorava os seguintes — priming de encoder (~23–46 ms no AAC), lacunas e sobreposições deslocavam todos os kicks; a consolidação de candidatos movia um golpe para um quadro mais forte até 85 ms depois; o refinamento do ataque olhava só 50 ms para trás com penalidade simétrica; caixa/cowbell sobre 808 segurado contava como kick; o relógio da prévia corrigia o erro do player devagar demais (error/6 a cada 25 ms).
- **Correção:** PCM alinhado pelo PTS real (priming negativo ou declarado, silêncio em lacunas, salto em sobreposições); candidato mais cedo mantido com a força do golpe inteiro; refinamento multi-escala (janela curta de punch + 10 ms) procurando 90 ms para trás, prior assimétrico e fronteira mais cedo quase tão boa quanto a melhor; regra de caixa sobre grave segurado; relógio da prévia a cada 16 ms com correção error/3 e salto acima de 70 ms. Cache de análise v15 (a antiga v14 é descartada e a música reanalisa sozinha uma vez).
- **UI:** cartão de Kicks ganha "Sincronia: grade forte/média/fraca · BPM · % dos kicks firmes na grade" e botão **Reanalisar kicks** (refaz a detecção ignorando o cache; ajustes manuais ficam). Calibração por toque e ajuste de sincronia continuam como estavam; MP4 não lê a calibração da saída.
- Testes: `KickSyncBlock183Test` — priming não desloca, segundo bump mais forte não move o ataque, caixa sobre 808 não é kick, alinhador PTS, relógio da prévia, qualidade da grade, contratos de UI/cache/versão 1.83.0 (226).
- Pendente: teste no Redmi (reanalisar uma música conhecida e conferir o shake no grave) e confirmar o asset na release beta antes de entregar o link.

## [1.82.0-linha-continua · Linhas infinitas sem cortes] — 2026-12-31

- **Print 13:17:** Infinito funcionou, mas as duas linhas estavam cortadas em partes deslocadas. O fundador: "Tá vendo que a linha infinita os dois estão cortandos em partes?"
- **Causa:** o parâmetro ao longo da linha reaproveitava o parâmetro do perímetro da caixa (`per = fract(...)`), que salta no centro da linha de cima (valor do espectro 0,75 → 1) e em cada emenda da repetição (a fase da onda dupla reiniciava) — a linha virava segmentos desencontrados.
- **Correção na raiz:** parâmetro contínuo em x (`infU`, sem wrap): valor do espectro é um triângulo contínuo (1 no centro, 0,75 nas emendas, igual dos dois lados) e a fase/cor usam o próprio `infU`, sem salto no centro, nas emendas, em tamanho/posição extremos ou em qualquer tempo de mídia. Vale para todos os estilos de borda em Infinito (onda dupla, onda, barras, fita, osciloscópio, faíscas, moldura pulsante); Circular continua a opção fechada, Infinito padrão, selo 30 visível personalizável, template cheio contínuo sem margem/mirror, prévia = MP4.
- Testes: `LinhaContinuaBlock182Test` — continuidade numérica do parâmetro/fase varrendo ±6 caixas em vários tempos, shader sem o tiling antigo, versão 1.82.0 (225); contratos de versão atualizados.
- Pendente: teste no Redmi e confirmar o asset na release beta antes de entregar o link.

## [1.81.0-borda-infinita · Borda Infinito ou Circular, selo 30 de volta] — 2026-12-31

- **Print 12:38, template a 59%:** a borda fechou num quadrado ondulado em volta da estrutura. O fundador: "Deveria ser duas linhas retas como antes só que fica reta e igual independente do tamanho ou posição, entendeu tipo uma linha reta infinito, sem ficar circular" e depois "Adicione opção de infinito ou circular".
- **Opção Formato da borda (personalização, catálogo copiado):** **Infinito** (padrão) = duas linhas retas horizontais de ponta a ponta do quadro cheio, iguais em qualquer tamanho/posição, nunca fecham nos lados — vale para o visualizador em volta do card/capa (barras neon, contorno, onda, fita, osciloscópio, moldura pulsante vira linhas que saem), o contorno líquido e o equivalente no composite dos templates fora do Cover. **Circular** = contorno fechado ondulado em volta da estrutura, como no print, para quem gostar. Estilos explicitamente circulares (Círculo de barras, Órbita, Ondas sonoras) e a Moldura do acabamento continuam só quando escolhidos. JSON `borderLineMode` com padrão Infinito; projeto antigo abre Infinito.
- **Selo 30 de volta:** "Coloca o número 30 de novo personalizável, sumiu do template" (círculo vazio a 59%). Causa: a compensação de pixel da era do recorte (`uFrameScale`) continuava ativa na câmera contínua e apagava os dígitos no mip ao diminuir. Agora a compensação só vale no Refletor, o LOD dos dígitos tem teto e o selo nasce visível em todos os tamanhos/posições, número 0–999 padrão 30, tamanho, cor e mostrar/esconder. Projeto salvo antes do marcador novo (incl. era 1.77 que desligou) reabre com o número ligado; desligar agora é respeitado.
- **Compatibilidade:** template sempre cheio contínuo, sem margem colorida, sem mirror por padrão, catálogo copiado funcional, prévia = MP4.
- Testes: `BordaInfinitaBlock181Test` — Infinito padrão em todos os presets, JSON dos dois modos, shaders com linhas retas infinitas, selo visível/personalizado em tamanho extremo, versão 1.81.0 (224).
- Pendente: teste no Redmi e confirmar o asset na release beta antes de entregar o link.

## [1.80.0-template-continuo · Template sempre cheio, câmera afastando] — 2026-12-31

- **Diagnóstico do fundador (prints 11:29):** a 1.79 tirou o refletor, mas ficou uma borda com cor em volta da parte preta cortada. Nas palavras dele: "em vez de deixar o template continuo você pegou a câmera e cortou e colocou um fundo por cima". O objetivo é o template inteiro aparecendo na tela: a parte preta/cena sempre cheia até as bordas, e as bordas laterais do template que normalmente ficam fora do limite do celular aparecendo ao diminuir.
- **Correção conceitual:** "Tamanho geral" não recorta mais a imagem pronta nem pinta margem/fundo por cima no padrão. Diminuir afasta a câmera da cena (campo de visão maior no vertex shader dos passes finais de cada cena: Cover Stage/player/front/partículas/shatter, Paredão, Turbo/Laser, Spectrum Circular, Caleidoscópio, Feline compose, Aura, Crimson/Reference, clássicos, título e geometria de barras): o conjunto encolhe dentro da cena e o fundo procedural contínuo preenche a tela inteira. Aumentar aproxima. Posição move câmera/conjunto sem abrir buraco. Passes intermediários (máscara, blur, post que amostra textura) e overlays pós-composite ficam identidade, para nada encolher duas vezes. Composite contínuo não encolhe, alpha sempre 1, sem margem; fallback sem composite blita 1:1.
- **Opções de borda:** Tradicional (contínuo) é o padrão; Cheio também contínuo; Moldura desenha a moldura neon em volta do conjunto sobre a cena contínua; Refletor continua só como opção explícita antiga (recorte + reflexo), e o "Fundo ao redor" só aparece dentro dele — nenhum padrão cria borda colorida. Template novo nasce Tradicional + Preto; projeto salvo da 1.79 com Suave + gradiente/brilho abre contínuo e cheio, sem a borda colorida, mantendo tamanho/posição (documentado).
- **Compatibilidade:** selo estável e personalizável, catálogo copiado funcional, prévia = MP4 determinístico (mesma câmera nos dois). Importado .viz nativo mantém o renderizador próprio.
- Testes: `TemplateContinuoBlock180Test` — câmera afasta e cena cobre o quadro em 40–135%, posição sem margem, template novo/salvo cheio sem borda colorida, renderer move câmera (não recorte+margem), versão 1.80.0 (223). Contratos 176/178/179 atualizados para a semântica contínua.
- Pendente: teste no Redmi e confirmar o asset na release beta antes de entregar o link.

## [1.79.0-sem-refletor · Margem limpa, sem espelho nas bordas] — 2026-12-31

- **O fundador tinha razão (prints 05:04, template a 61%):** o "bug" não era só o selo 30 — era um **refletor nas duas bordas** do template inteiro: as linhas neon roxas esticavam para fora nas laterais ao diminuir o tamanho geral. Causa: o acabamento de borda/fundo ao redor das 1.75–1.76 — o "Brilho desfocado" amostragava o bloom da cena com o UV preso na borda (clamp), então o pixel da borda virava uma faixa esticada pela margem inteira, lendo como espelho; e o "Cheio" mantinha alpha 1 fora da imagem, esticando os pixels da borda do mesmo jeito.
- **Correção:** margem limpa e profissional em todos os templates e tamanhos/posições. O brilho desfocado virou um halo suave da cor de destaque/apoio que apaga com a distância do conjunto, **sem amostrar a cena nem o bloom na margem** — nada espelha. "Suave" desvanece até a margem limpa; "Moldura" mantém a moldura neon; "Cheio" virou borda reta e limpa no limite do conjunto (fora da imagem só aparece o fundo ao redor escolhido). O padrão é o tradicional limpo; o refletor continua existindo só como opção explícita "Refletor (espelhado)" no acabamento da borda, para quem gosta — nenhuma outra opção espelha a cena.
- **Espelho só se ligar:** a distorção de fundo "espelho/caleidoscópio" do catálogo continua existindo como efeito explícito, com padrão desligado (0); o passe final/acabamento nunca espelha por padrão.
- **Compatibilidade:** selo continua estável e personalizável; catálogo copiado continua base obrigatória funcional; prévia = MP4 determinístico. Projeto salvo abre como salvo nos ajustes — como o reflexo era bug do acabamento, ele some também em projeto antigo com Suave/Brilho desfocado ou Cheio (documentado); template novo continua nascendo Suave + Brilho desfocado, agora sem refletor.
- Testes: `SemRefletorBlock179Test` — alpha 0 fora da imagem em todos os acabamentos e tamanhos extremos, shader sem amostragem de cena/bloom na margem e sem esticar borda, espelho do catálogo desligado por padrão, versão 1.79.0 (222). Contratos atualizados para 222.
- Pendente: teste no Redmi e confirmar o asset na release beta antes de entregar o link.

## [1.78.0-catalogo-copiado · Catálogo copiado e colado, selo estável, beat vivo] — 2026-12-31

- **Bug do selo, corrigido de verdade (print 00:22):** tirar o número não era a correção. Causa: o passe do player desenhava os traços finos (anel e dígitos) anti-aliased para o tamanho cheio, mas o composite depois encolhe o quadro inteiro pelo tamanho geral (75% no print) — sem compensação, os traços cintilavam/apareciam de vez em quando. A raiz também foi corrigida no próprio passe de tamanho/posição: o composite amostragava a cena encolhida com um único toque bilinear (aliasing/cintilação); agora amostra uma caixa 3×3 sobre a área que um pixel de saída cobre. E o shader do player recebe `uFrameScale` e compensa o pixel efetivo, o anel tem piso de espessura em pixels e os dígitos são dilatados/boostados: **o 30 voltou, visível e estável em qualquer tamanho**, com o toggle "Selo 30 no círculo" para desligar. Projeto antigo sem o campo abre com o selo ligado (documentado).
- **Regra definitiva de arquitetura do painel (fundador):** o catálogo completo do Shorts Barras do Baile / Player Preto é a **base obrigatória idêntica em todos os templates** (Shorts e longos), tudo funcional; personalizações especiais de cada template entram em **seção separada depois da base**, nunca substituindo a base. 
- **Copiar e colar o catálogo:** o painel do Shorts Barras do Baile / Player Preto (`CoverStagePanel`, mesmos grupos, mesma separação, mesmos nomes, mesma ordem — Looks, Capa, Fundo, Reação ao beat, Tremida, Vinheta, Trechos, Partículas e anel, Cor da imagem, Efeitos 2.0, Câmera de cinema, Diretor do drop, Edição automática, Player 3D, Gancho, Efeitos de cinema, Movimento aleatório, Distorção, VHS, Nome, Assinatura, Logo, Entrada e saída, BPM, Tela final, Lista de faixas, Texto YouTube, Cartão de abertura, Inscreva-se, Engajamento, Efeitos extras, Vídeo no fundo, Player · Shorts) agora aparece **igual em todos os templates**, Shorts e longos, incluindo o Player Caleidoscópio, logo depois do painel próprio da família. Saíram os grupos compartilhados inventados das 1.76/1.77 (mal organizados na avaliação do fundador).
- **Tudo funciona, nada de enfeite:** cada controle do catálogo dirige a cena de destino pelo composite (`CoverCatalogFx`, desvio em relação aos padrões do catálogo = projeto que nunca mexeu abre como salvo) ou pelos passes de overlay, que deixaram de ser exclusivos do Cover (tela final, inscreva-se, lista de faixas, cartão de abertura, etiqueta BPM, engajamento, agora tocando, gancho). Tremida no beat do catálogo entra na câmera do composite, só em kick com timestamp.
- **Loop feio do fundo caleidoscópio corrigido:** a fase de rotação somava o envelope do kick ao ângulo, então as cunhas pulavam para frente no beat e voltavam conforme ele caía — parecia reiniciar do zero. Agora a rotação é só tempo de mídia, contínua e suave; o beat só respira brilho/amplitude sobre o movimento, nunca reseta fase. Mesmo cuidado no redemoinho do composite.
- **Selo personalizável:** número do selo editável no catálogo (padrão 30, de 0 a 999, 1–3 dígitos), tamanho do selo e cor do selo (branco, vermelho, rosa, roxo, dourado, ciano), mostrar/esconder. JSON com padrão 30; projeto antigo abre como salvo. Antes/depois investigado: antes da 1.75 o composite amostrava a cena 1:1 (sem redução, sem cintilação); a 1.75 introduziu encolher a cena pronta com um toque bilinear só, e traço fino (anel/dígitos do selo) passou a cair entre pixels e piscar com a tremida. Wrap das texturas sempre foi clamp e UV sempre limitado — não era mirror.
- **Reação ao beat viva:** o pulso do catálogo nasce ligado nos padrões (Reação ao beat ajusta, "Nenhum" desliga) e o Player Caleidoscópio soma o **grave contínuo** ao kick detectado, com amplitude de tremida/pulso dobrada — não fica mais duro quando a detecção de kick falha. Sem flash/estrobo por padrão; determinístico pelo tempo de mídia, prévia = MP4.
- Testes: `CatalogoCopiadoBlock178Test` (5) — selo ligado/estável/AA, catálogo idêntico e na ordem, cada controle amostrado muda o composite (não só aparece), tremida ligada, Caleidoscópio reage ao grave, versão 1.78.0 (221). Contratos atualizados para 221.
- Pendente: teste no Redmi e confirmar o asset na release beta antes de entregar o link.

## [1.77.0-personalizacao-total · Selo 30 desligado e personalização total sem exceção] — 2026-12-30

- **Bug visual do selo "30" (print 23:49):** os dígitos "30" dentro do círculo de progresso são herança da Prévia 30s e apareciam em todos os players da família (Barras do Baile, Player Preto, Coroa Neon, Capa em Órbita, Brutalista), multiplicados pelo fade de abertura/fechamento do player — por isso pareciam aparecer de vez em quando. Agora o número nasce **desligado em todos**, com controle próprio **"Selo 30 no círculo"** no grupo Player: desligado, o círculo mostra só o progresso; ligado, o 30 fica fixo, sem piscar. Projeto antigo sem o campo abre sem os dígitos, com anel e progresso como salvos.
- **Personalização total, sem exceção:** auditoria controle a controle do painel do Barras do Baile/Player Preto contra cada família. O que ainda faltava fora do Cover entrou como grupos compartilhados novos em Personalizar → Visual, em **todos** os templates Shorts e longos, funcionando no passe final compartilhado (prévia = MP4, pelo tempo de mídia, padrões neutros = visual aprovado): **Centro, capa e anel** (tamanho/posição horizontal e vertical do centro, cantos arredondados, anel neon em volta do centro com tamanho e giro), **Fundo e distorção** (desfoque, espelho, caleidoscópio, redemoinho/líquido, ondulação), **Vinheta, cor no beat e drop** (vinheta no beat, cor no beat, cor da imagem/tinta geral, diretor do drop, glitch em fatias, brilho passando), **Efeitos 2.0** (grade neon, aurora, túnel neon, raios de luz, bokeh, linha de onda, velocidade, estilo e cor das partículas) e **Câmera de cinema, VHS e entrada** (aproximação, deriva, faixas pretas de cinema, linhas de varredura, faixa de tracking, linhas tremendo, chuvisco, CRT, duotone, fade in/out, gancho com zoom). Somados aos grupos da 1.76 (cores/brilho, fundo/atmosfera, partículas, reação ao grave) e ao painel próprio de cada família, toda categoria do Barras do Baile tem equivalente funcional em toda família — tabela de cobertura no relatório e categorias novas em `PersonalizationCategory` (19).
- **Equivalentes honestos:** onde o controle do Cover depende da máscara da capa (contorno líquido, tint só no fundo/capa, parallax fundo×capa, mídia de fundo em loop, extras de YouTube como tela final/inscreva-se/lista de faixas), o equivalente compartilhado age na tela inteira (tinta geral, câmera de tela, distorção de tela); os extras de conta continuam no painel do Cover, onde renderizam. Nenhum controle visível é inerte.
- **Compatibilidade:** holders novos agrupados em `TemplateFxCustom` (`center/beat/stage/screen` + campos novos em `background/particles`, JSON `templateFx` com padrões neutros; projeto antigo abre como salvo); nenhum campo solto em `CoverStageControls` (selo vai em `CoverPlayerCustom`); sem flash/estrobo em nenhum padrão.
- Testes novos: `PersonalizacaoTotalBlock177Test` (8) — selo desligado em todas as fábricas e em projeto antigo, ida e volta do opt-in, shader com gate e anel/progresso preservados, cobertura de 19 categorias em todos os presets, grupos completos na aba Visual, uniforms ligados ao composite, padrões neutros + JSON ida e volta + objeto antigo, fade determinístico e versão 1.77.0 (220). Contratos de versão atualizados para 220.
- Pendente: teste no Redmi (só o aparelho confirma atualização por cima e projetos intactos) e confirmar o asset `Eterno-Studio-Beta.apk` na release beta antes de entregar o link.

## [1.76.0-personalizacao-completa · Personalização completa em todos os templates, seção recolhível e acabamento da borda] — 2026-12-30

- **Crítica do fundador na 1.75:** "Não mudou nada, tu só colocou tamanho e posição." Ele tinha pedido **tudo** que era personalizável no Barras do Baile / Player Preto em **todos** os outros templates. Auditoria das categorias do painel da capa (capa/centro, fundo, barras/onda, cores, brilho, partículas, reação ao grave, efeitos, textos, tamanho/posição) por família: Cover já era rico; Spectrum Circular e Caleidoscópio já eram ricos; Paredão e Turbo/Laser eram finos (sem tamanho do centro/título, Turbo/Laser sem barras abertas/fechadas); clássicos escondiam barras no Avançado; e cor da imagem/brilho/partículas/tremida só existiam em pedaços.
- **Grupos compartilhados novos em Personalizar → Visual, em todos os templates (Shorts e longos, Simples e Avançado), logo depois do painel da família, todos funcionando no passe final compartilhado (prévia = MP4, pelo tempo de mídia):** **Cores e brilho** (Brilho/glow, Brilho da imagem, Contraste, Saturação), **Fundo e atmosfera** (Escurecer o fundo, Vinheta, Grão de filme), **Partículas** (quantidade/tamanho/velocidade, poeira de luz na cor de destaque do template, desligadas em 0%), **Reação ao grave e efeitos** (Força do grave, Soco do espectro, Tremida da tela no grave — escondida no Feline/Phonk/Reborn/Cyber, que têm câmera própria —, Pulso/zoom no grave, Separação RGB, Onda de choque, Gotas na lente, Lente olho de peixe, Posterizar). Holders agrupados novos `TemplateFxCustom` (`color/background/particles/reaction`, JSON `templateFx`); padrões neutros = visual aprovado intacto. O que já tinha campo (glow, vinheta, grão, RGB, onda de choque, gotas, lente, posterizar, força do kick) continua no mesmo campo — um valor só, sem duplicar.
- **Famílias finas completadas:** Paredão ganhou **Tamanho do centro (SS, capa ou logo)**, **Posição vertical do centro** e **Tamanho do título**; Painel Turbo e Gaiola de Lasers ganharam **Tamanho do display/telão**, **Posição vertical do centro**, **Barras abertas/fechadas (comprimento)** e **Tamanho do título** (uniforms novos nos dois shaders); clássicos (Nightdrive, Chrome, Flame etc.) ganharam **Barras abertas/fechadas (espessura)** e **Quantidade de barras** no Simples, com a Forma nascendo aberta; capas YouTube sem player ganharam atalhos de **Cor de destaque dos efeitos** e **Cor do anel** no grupo do topo. Caleidoscópio e Spectrum Circular mantêm os painéis ricos próprios e ganham os grupos compartilhados por cima.
- **"Tamanho e posição" recolhível** igual às outras seções: nasce aberta na primeira vez, recolhe no toque e lembra o estado **por template** (família/cena/estilo do player) — recolher no Barras do Baile não esconde no Paredão.
- **Acabamento da borda (print 23:09, linhas douradas cortadas retas nas laterais ao diminuir):** opção nova no grupo do topo — **Suave (desvanecer)** (a borda apaga devagar e o brilho vaza para a margem), **Moldura** (moldura neon arredondada na cor de destaque) e **Cheio até a borda** (estica até encher a tela) — mais **Fundo ao redor do conjunto** (Preto puro, Brilho desfocado da cena, Gradiente da cor de destaque, Cor escolhida #HEX). **Template novo nasce Suave + Brilho desfocado**; projeto salvo abre como salvo (sem os campos novos = Cheio + Preto, o visual de antes — para tirar o corte de um projeto antigo, escolher "Suave" uma vez). Vale para todas as cenas pelo passe final; se o driver recusar o shader do composite, o fallback mantém enquadramento e margem preta.
- **Compatibilidade:** JSON com padrões neutros em tudo (`templateFx` ausente = neutro; `edgeFinish/backdrop` ausentes = Cheio/Preto; centro/título/barras ausentes = 100%); trocar de formato na mesma família mantém acabamento e efeitos compartilhados; nenhum campo solto em `CoverStageControls`; composables pequenos com holder; sem flash/estrobo em nenhum padrão novo.
- Testes novos: `PersonalizacaoCompletaBlock176Test` (9) — cobertura de categorias por preset/família (Shorts, longos e Caleidoscópio), grupos compartilhados na aba Visual e ligados ao composite, centro/barras/título das famílias finas, seção recolhível com memória por template, acabamento da borda (Suave dissolve, Cheio é o antigo, padrão novo só em template novo), pulso determinístico, projeto antigo como salvo + JSON ida e volta, cor de destaque por família e versão 1.76.0 (219). Contratos de versão antigos atualizados para 219; teste do bloco 75 atualizado para a seção recolhível e o acabamento Suave.
- Pendente: teste no Redmi (só o aparelho confirma atualização por cima e projetos intactos) e confirmar o asset `Eterno-Studio-Beta.apk` na release beta antes de entregar o link (na 1.75 deu 404 por asset ausente).

## [1.75.0-personalizacao-geral · Tamanho geral em todos os templates, Barras do Baile com margem e shake do Caleidoscópio forte] — 2026-12-30

- **Auditoria (prints do fundador):** o controle de tamanho existia só em pedaços — Player Preto/Prévia tinha "Tamanho do template" enterrado no grupo Player (e só mexia no player, não no anel/partículas), Spectrum Circular tinha "Tamanho do círculo", Caleidoscópio tinha "Tamanho do cartão" atrás da seção recolhida "Player Caleidoscópio +" no modo Simples (seção recolhida num template ficava recolhida no próximo, mesmo slot de composição), e Paredão/Turbo/Laser/capas sem player/spectrum clássico não tinham tamanho do conjunto. Barras do Baile nascia em 100% com barras 115%: selo 30 e botão encostando nas bordas/zona direita do TikTok, linhas neon nas zonas de abas/legenda.
- **"Tamanho e posição" sempre aberto no topo de Personalizar → Visual** (Simples e Avançado, todos os templates Shorts e longos): **Tamanho geral do template 40–135%** + **posição horizontal/vertical**, aplicados uma vez no composite compartilhado (`uTemplateScale`/`uTemplateOffset`), então capa, título, barras, onda e anel encolhem/crescem juntos com margem preta real (nunca borda esticada), igual na prévia e no MP4, determinístico; fallback de blit sem composite honra o mesmo enquadramento. 100% centrado é identidade: visual aprovado intacto. Holder novo `TemplateFrameCustom` (JSON `templateFrame`); projeto antigo sem o objeto abre como salvo. Tamanhos de elemento existentes continuam como ajuste fino com rótulo claro ("Tamanho do player (capa, título e onda)", "Tamanho do cartão", "Tamanho do círculo").
- **Essenciais estilo Player Preto ao lado do tamanho, por família** (todo controle visível funciona): player sobre capa = barras do progresso/onda abertas-fechadas + cor de destaque HEX; Caleidoscópio = tremida (shake) + barras da onda abertas/fechadas + HEX; Spectrum Circular = comprimento das barras + HEX (preservando ponta/brilho ao virar personalizada); Paredão = luz de baile + HEX; Turbo/Laser = luz da cena + HEX; spectrum clássico/Feline = espessura das barras + HEX. Painel completo de cada template continua logo abaixo. Aba do Caleidoscópio agora lê "Capa e efeitos" como a do Player Preto; grupos do Personalizar lembram aberto/fechado por título.
- **Barras do Baile padrão novo menor:** template novo nasce com tamanho geral **82%** e barras em 100% (era 100% + 115%), margens seguras reais nas bordas e zonas do TikTok; projeto antigo abre como salvo. Trocar de formato dentro da mesma família (Caleidoscópio, Spectrum, Paredão, Turbo/Laser) mantém tamanho/posição escolhidos.
- **Player Caleidoscópio:** shake padrão de template novo cerca de 2× mais forte (tremida 55%→110%, amplitude dobrada; distorção/RGB/pulso 50–60%→90%), faixa de todas as forças ampliada para **0–300%** (0% desliga, sem flash/estrobo em nenhum ajuste), forças continuam separadas; visuais prontos recalibrados (Hardtekk pesado 180%). Projeto salvo com shake fraco abre como salvo. **Botões corrigidos:** voltar/avançar estavam espelhados no shader (print lia coração, avançar, pausa, voltar, fone) — agora coração, voltar, pausa, avançar, fone. Capa do cartão é quadrada de cantos arredondados no shader (o círculo do print é a arte da capa). Prévia 16:9 era o formato de prévia escolhido; guias do TikTok não pintam mais sobre prévia larga e voltam sozinhas no 9:16; cartão Shorts 9:16 conferido dentro do quadro e acima da zona de legenda.
- Testes novos: `PersonalizacaoGeralBlock175Test` (8) — cobertura de todos os presets (preset→família→tamanho geral funcional), controle visível primeiro e nunca recolhido, composite/fallback/identidade, Barras 82%, shake forte 0–300% determinístico, ordem dos botões, projeto antigo como salvo + JSON ida e volta, versão 1.75.0 (218). Contratos de versão antigos atualizados para 218.
- Pendente: teste no Redmi (só o aparelho confirma atualização por cima e projetos intactos).

## [1.74.0-player-caleidoscopio · Player Caleidoscópio: cartão de vidro sobre a capa espelhada] — 2026-12-30

- **Template novo a partir do vídeo de referência do fundador, recriado original com identidade Saulo Songs (sem copiar assets de terceiros):** **Player Caleidoscópio · YouTube** (16:9) e **Shorts · Player Caleidoscópio** (9:16, cartão acima da zona de legenda do TikTok), cena própria `KALEIDO_PLAYER` (não confundir com o Shorts · Player de vidro sobre Cover Stage). Cartão de vidro escuro flutuando sobre **caleidoscópio procedural feito da própria capa** (cunhas espelhadas girando devagar, deformação líquida respirando com o grave; sem capa, gradiente da marca rosa/roxo), capa grande à esquerda, **NOW PLAYING com mini equalizador** do espectro, título/artista, **forma de onda real da música** (fita de intensidade analisada) com progresso, tempos decorrido/restante e linhazinha de progresso, botões desenhados (coração, voltar, pausar, avançar, fone), barra de volume, SS com coroa no canto do cartão, **tremida + distorção + RGB split no grave/drop** com forças separadas e padrão moderado, pulso no beat e **fade in/out** pela janela exportada. Sem flash/estrobo em nenhum ajuste; prévia = MP4 pelo tempo de mídia; fallback escuro + título se o driver recusar o shader.
- **Personalização total (pedido expresso: "tudo personalizável")**, em Personalizar → Player Caleidoscópio, seções com holder: **visuais prontos de um toque** (Roxo do vídeo, Marca Saulo Songs, Hardtekk pesado, Limpo e calmo, preservando enquadramento/textos/botões); **cor de destaque** por séries + **HEX livre** (destaque e apoio); **cartão** (tamanho, posição horizontal/vertical, tamanho da capa, vidro escuro/transparente, brilho da borda); **fundo** (caleidoscópio da capa / capa desfocada / preto puro / gradiente da marca, intensidade, velocidade e nº de espelhos do caleidoscópio, escurecer); **imagem do cartão** (capa / logo próprio PNG / SS com coroa); **forma de onda** (mostrar/esconder, altura, progresso, tempos, cor segue o destaque ou HEX livre); **cada botão** mostrar/esconder (coração, voltar, pausar, avançar, fone) + barra de volume e posição do volume; **textos** (NOW PLAYING mostrar/esconder + **texto editável**, equalizadorzinho, título/artista mostrar/esconder + tamanho + campos de nome/artista); **reação ao grave** (tremida, distorção, RGB split e pulso, forças separadas 0–200%); **fade in/out** ligar/desligar + duração de cada um. Todo controle visível funciona no renderer.
- **Galeria/busca:** Destaques, YouTube/Shorts e Assinatura, miniaturas próprias (cunhas espelhadas + cartão), busca sem acento ("caleidoscopio", "vidro", "now playing") sem colidir com "player preto" (conjunto exato mantido). Trocar entre 16:9/9:16 mantém todos os ajustes manuais e título/artista. Controles genéricos inertes escondidos (matriz do bloco 68); letra sincronizada pode ir por cima.
- **Compatibilidade:** controles agrupados em holders (`card/backdrop/motion/wave/buttons/text/fade`) num objeto JSON `kaleidoPlayer` com padrões = visual da referência — projeto antigo sem o objeto abre igual, com a cena que tinha. Nenhum campo solto em `CoverStageControls`.
- Testes novos: `KaleidoPlayerBlock174Test` (7) — padrão da referência nos dois formatos e troca de formato mantendo ajustes, galeria/categorias/busca, fade/tremida determinísticos pelo tempo de mídia, visuais prontos preservando enquadramento/textos/botões, JSON ida e volta + projeto antigo sem o objeto, fiação shader/renderer/painel/miniatura e versão 1.74.0 (217). Contratos de versão antigos atualizados para 217.
- Pendente: teste no Redmi (só o aparelho confirma atualização por cima e projetos intactos).

## [1.73.0-spectrum-duas-logos · Anel sólido padrão, duas logos no centro, tremida e título vivo] — 2026-12-30

- **Feedback do fundador na 1.72 (aprovada como excelente, print com anel sólido branco de ponta vermelha e círculo em 83%):** barras sólidas como na foto viram o **padrão** dos templates Spectrum Circular (YouTube e Shorts) e Saulo Songs, como nos .viz. **Projeto antigo abre com o que estava salvo** — o padrão novo só vale para template novo e visual pronto de um toque; os padrões neutros dos grupos não mudaram. Trocar entre Saulo/Spectrum continua mantendo os ajustes manuais.
- **Sólido liso e leve, sem 200+ barras:** o padrão fecha com **80 barras**. A altura entre os centros das barras agora é interpolada com curva suave no shader (interpolação angular), então a borda do anel é contínua em 64–96 barras. Custo menor também por dentro: suavização de bandas em 3 amostras (a textura já interpola), barras só calculadas no anel onde elas existem (cantos e interior do disco pulam a conta) e identidade do centro só dentro do disco. A opção de muitas barras continua (32–256). Prévia fluida e exportação desenhando o mesmo quadro, pelo tempo de mídia.
- **Estudo .viz a fundo (`saulobarr/Vizu-Pro`, só leitura dos `scene.json`, sem executar código nem copiar assets/presets):** Genesis tem 12 composições nomeadas (master, pós/bloom, cena, fundo, luz de borda, aura líquida, barras, espelho, raios glow, bokeh, **duas logos centrais** e HUD com tempo + artista/título); DarkCyan e amostra_2 empilham 44/51 composições com o mesmo vocabulário. As logos centrais em si são imagens paradas (uma em mistura aditiva = glow, outra normal); quem mexe é o conjunto: tremida de câmera no beat, pulso de escala no beat, rotação tremida, tremida constante leve nas imagens do centro, brilho/cor pulsando no beat, cópias borradas/aditivas como halo, distorções leves (liquify/RGB split/motion blur) e textos do HUD presos embaixo. As barras lá leem sólidas porque são vários elementos Bars empilhados com 300 amostras e atrasos escalonados — aqui o mesmo visual sai de **um sistema só**.
- **Duas imagens no centro (novo, padrão nos templates):** logo principal alternando sem parar com **segunda logo, capa da música ou nome do canal**, com botões para escolher cada imagem. **Transição constante** configurável: liga/desliga, **velocidade** e estilo **Suave** (crossfade), **Zoom**, **Giro** ou **Virada** (flip). **Pulso das logos no beat** e **Brilho das logos (glow)** ajustáveis. Sem logo principal, entra o nome; sem segunda imagem, a capa/nome segura o centro — nunca fica vazio.
- **Tremida e título vivo:** **Tremida no grave e no drop** (0–200%, padrão moderado ~50% nos templates; em 0% parado) movendo o anel inteiro pelo envelope do kick, sem flash/estrobo. Título com **Pulso no beat**, **Brilho (glow)** e **Tremida leve**, todos ajustáveis em Personalizar. Visuais prontos de um toque atualizados (Avee Clássico 96 barras, Anel Sólido 80, Neon Marca sólido com giro das logos, Saulo Songs sólido), preservando enquadramento, segunda imagem escolhida e ritmo da transição.
- **Compatibilidade:** controles novos agrupados em holders (`centerFx`/`titleFx`, `motion.shake`) com padrões neutros no JSON — projeto da 1.72 abre igual; um sistema de barras só; fallback escuro + título se o shader for recusado; controles visíveis funcionam (a seção de duas logos avisa quando o centro escolhido não é disco/logo).
- Testes novos: `SpectrumTwoLogosBlock173Test` (7) — padrão sólido leve nos três templates, presets, transição constante determinística, tremida moderada, JSON ida e volta + projeto 1.72 sem os grupos, shader leve/fiação/painel/busca e versão 1.73.0 (216). Contratos de versão e contagens antigas (72/192/128 barras) atualizados para o novo padrão.

## [1.72.0-spectrum-custom · Spectrum personalizável nível AveePlayer] — 2026-12-30

- **Feedback do fundador na 1.71:** o Spectrum Circular 9:16 ficou muito grande na tela e com pouco poder de personalização; ele quer ajustar tamanho, cor etc. e uma opção de preencher/juntar as barras até virarem uma barra de verdade, fechando completamente os espaços, nível AveePlayer. **Padrão 9:16 menor** (raio do anel 0,46 → 0,34 e alcance das barras dentro da largura da tela): é a única mudança visual para projeto antigo, e só no formato vertical; o 16:9 mantém exatamente a geometria aprovada. Quem quiser o tamanho antigo sobe o **Tamanho do círculo**.
- **Preenchimento das barras (o pedido central):** controle novo de 0% a 100%. Conforme sobe, cada barra alarga em cunha (a largura acompanha o raio, um pouco além da sua fatia do círculo) e a altura é suavizada entre barras vizinhas; em **100% as barras se juntam num anel sólido contínuo, sem buracos**, que respira com a música. Combinado com **Quantidade de barras** ampliada para **32–256** e **Espessura das barras** até 100%, o fechamento fica liso nível AveePlayer. Para fechar de vez: Preenchimento em 100% (o visual pronto **Anel Sólido** já faz isso num toque, com 192 barras e pontas retas).
- **Tamanho de verdade:** **Tamanho do círculo** (40–150%, disco e barras juntos), **Tamanho do anel das barras**, **Tamanho do disco central** separado, **Posição vertical** do conjunto e **Comprimento das barras**.
- **Cor de verdade:** séries prontas mantidas; na **Personalizada**, HEX livre para **Cor das barras**, **Cor de apoio**, **Cor da ponta** e **Cor do brilho** (o campo só aceita a cor quando o código está completo, sem apagar o que está sendo digitado). **Gradiente ao redor do círculo** com segunda cor HEX, **Opacidade das barras**, **Brilho (glow)** e **Opacidade do brilho**.
- **Comportamento:** **Sensibilidade à música**, **Ataque (subida das barras)** e **Queda suave (descida das barras)** contra as bandas de ~45 ms atrás (padrões reproduzem o visual aprovado), **Soco do grave**, **Espelhar esquerda e direita**, **Direção das barras** (Para fora / Para dentro / Para os dois lados), **Pontas arredondadas** ligadas/desligadas, **Altura mínima das barras**, **Pontinhos de pico** e **Girar o anel devagar** com **Velocidade do giro** (negativa gira ao contrário; giro pelo tempo de mídia, prévia = MP4).
- **Centro e fundo:** centro em **Disco com nome/logo**, **Capa redonda**, **Logo próprio**, **SS com coroa** (monograma procedural do canal, mesmo desenho do Paredão) ou **Sem centro**; **Opacidade do centro**; **Partículas** ligadas/desligadas com **Quantidade de partículas**; **Fundo** em **Profundidade**, **Preto puro** ou **Capa desfocada** (a capa borrada e escurecida atrás do anel, com botão para escolher a capa); **Mostrar título embaixo** com **Tamanho do título**.
- **Visuais prontos de um toque** dentro da personalização: **Avee Clássico** (branco/ciano juntinho, espelhado), **Anel Sólido**, **Neon Marca** (rosa/roxo com gradiente) e **Saulo Songs**. Aplicar um visual não mexe no tamanho/posição ajustados nem no título; trocar entre Saulo Songs e Spectrum Circular (16:9/9:16) também mantém todos os ajustes manuais do Spectrum. Busca na galeria acha "anel solido" e "preenchimento".
- **Segurança/compatibilidade:** um sistema de barras só continua; controles novos agrupados em holders (`SpectrumRingSize/Bars/Colors/Motion/Stage`) dentro do `SpectrumRingControls`, fora do `CoverStageControls`; painel em seções pequenas com um holder; JSON `spectrumRing` ganha os grupos com padrões neutros (projeto da 1.70/1.71 abre igual, exceto o enquadramento 9:16 menor documentado acima); todo controle visível funciona na cena; prévia = MP4 pelo tempo de mídia; fallback escuro + título se o shader for recusado; sem flash/estrobo por padrão. Os demais Spectrum (Feline, Reborn, clássicos) mantêm os controles próprios, sem mudança.
- Testes novos: `SpectrumCustomBlock172Test` (7) — padrões = visual aprovado (16:9 idêntico, 9:16 menor), preenchimento fechando o anel, presets preservando enquadramento, cores HEX/gradiente e saneamento, JSON ida e volta + projeto 1.71 sem os grupos, fiação painel→renderer→shader de todos os controles e versão 1.72.0 (215). Contratos de versão atualizados; faixa de barras do bloco 70 atualizada para 256.

## [1.71.0-shorts-neon · Três Shorts novos na identidade do canal] — 2026-12-30

- **Três templates Shorts 9:16 originais**, nascidos do Player Preto e vestidos com a identidade rosa/roxo do canal (SS coroado), compondo a maquinaria que o aplicativo já tinha — player Prévia + anel do Cover Stage — **sem shader novo**: prévia = MP4 pelo tempo de mídia, sem flash por padrão, cartão um pouco acima do centro para título e onda ficarem fora da zona de legenda do TikTok, gancho com loop perfeito.
  - **Shorts · Coroa Neon:** molduras quadradas neon rosa/roxo saindo da capa no grave (anel Moldura pulsante), contorno líquido roxo, purpurina rosa e o logo do canal no canto.
  - **Shorts · Capa em Órbita:** template inteiro maior (118%) com espectro circular discreto rosa girando em volta da capa, brasas roxas.
  - **Shorts · Barras do Baile:** barras neon roxas dançando nas bordas do cartão, destaque rosa, faíscas e as barras da onda mais abertas (115%).
- **Controles que funcionam** (os mesmos do Player Preto, no grupo Player): **Barras do progresso e da onda** mais abertas/fechadas e **Tamanho do template**, além do anel (estilo, força, distância, espessura e giro no circular) no grupo do visualizador em volta da capa. Miniaturas próprias na galeria, em Destaques, Shorts e Assinatura, com busca sem acento ("coroa neon", "capa em orbita", "barras do baile") sem roubar o resultado de "player preto" nem de "paredao".
- Projetos antigos abrem iguais: nenhum campo novo, só valores novos nos controles que já existiam (JSON com padrões).
- Testes novos: `ShortsNeonBlock171Test` (6) — formato 9:16/sem flash/controles nos três, anel e cor de cada um, galeria/assinatura/busca sem colisão, JSON ida e volta + projeto antigo, miniaturas/fábricas sem shader novo e versão 1.71.0 (214). Contratos de versão atualizados.

## [1.70.0-spectrum · Spectrum Circular estilo AveePlayer e fim das barras duplicadas] — 2026-12-29

- **Causa das barras duplicadas (relato do fundador na aba Spectrum, inclusive Saulo Songs e Feline Reborn):** o Feline Reborn desenhava quatro sistemas ao mesmo tempo na mesma máscara — as barras radiais densas, um "eco" do mesmo espectro por dentro do disco (131 ms atrás), a linha de pico e as quatro camadas de orelhas do Feline por cima das barras. O Saulo Songs era construído sobre o Reborn, então herdava a pilha inteira. Não era o pós nem uma camada genérica por cima: era a própria cena empilhando sistemas.
- **Cena nova Spectrum Circular** (`SPECTRUM_RING`, `SpectrumRingShader.kt`, implementação original): **um sistema de barras só** — barras finas espelhadas esquerda/direita com os graves se encontrando no topo, espaçamento com ar entre elas, pontas arredondadas (SDF de cápsula), altura por banda com suavização, anel/disco central bem desenhado com capa redonda, logo ou nome, glow controlado colado nas barras, partículas discretas subindo, fundo escuro com profundidade (halo, fumaça leve, luz de piso, vinheta) e soco no grave sem flash/estrobo. Tudo pelo tempo de mídia: prévia = MP4. Shader compilado só ao entrar no template, com reserva escura + título se o driver recusar.
- **Templates:** **Saulo Songs · Spectrum** redesenhado na cena nova mantendo a identidade (72 barras brancas com ponta vermelha, disco preto com nome/logo) e **Spectrum Circular · YouTube** + **Shorts · Spectrum Circular** novos na aba Spectrum (busca por "aveeplayer"/"spectrum circular" acha). Projeto antigo salvo como Saulo Songs abre já no desenho novo mantendo nome, logos, fundo, música e quantidade/espessura/tamanho escolhidos; nos demais projetos do Reborn, reaplicar o template Saulo Songs traz o desenho novo (e o Reborn em si já abre limpo, sem a pilha).
- **Controles que funcionam** (grupo Spectrum Circular em Personalizar, holder próprio): série de cor (Saulo Songs, Marca, Hardtekk, Funk, Slowed, Personalizada com 2 HEX), centro (disco com nome/logo, capa redonda, logo próprio), quantidade de barras (32–128), espessura, comprimento, tamanho do círculo, glow, partículas, soco do grave, espelhar ou volta inteira, pontinhos de pico (desligados por padrão) e título embaixo. JSON `spectrumRing` com padrões: projeto antigo abre igual. Controles genéricos inertes escondidos nesta cena, como no Paredão. Letra sincronizada também funciona sobre o Spectrum Circular.
- **Feline Reborn limpo:** saíram o eco interno e as camadas de orelha por cima das barras (as orelhas continuam no Feline, onde são a identidade), barras mais finas com ar entre elas e linha de pico mais discreta. **Clássico ("Spectrum em branco"):** barras agora espelhadas (graves no topo) em vez de grave→agudo dando a volta, mais finas, com respiro do anel e pontinha luminosa.
- **Estudo dos .viz (repositório `saulobarr/Vizu-Pro`):** os pacotes de template AveePlayer/AVRX (ex.: `VizuPro_AfterEffects_Genesis.viz`, `DarkCyan_BassImpact_Pro.viz`) são composições em camadas — saída master, bloom de pós, fundo foto/luz de borda/aura líquida, barras brutas, barras espelhadas, raios de glow, partículas bokeh, logos centrais e HUD. As barras lá são vários elementos Bars empilhados, cada um com um AudioProvider de janela diferente (captura 100–200 ms, ~52–500 Hz linear, suavizado), altura mínima para o anel nunca sumir e círculo de escala ~0,3. Esse empilhamento é o que virava "barras duplicadas" aqui; a estrutura foi reconstruída de forma original num sistema só (espelhado, altura mínima, raios de glow atrás das barras, poeira bokeh, identidade no centro, título embaixo), sem copiar assets, presets ou código de terceiros e sem executar APK.
- Testes novos: `SpectrumRingBlock170Test` (8) — identidade do Saulo, formatos/galeria/busca, controles/JSON, projeto antigo + migração do Saulo, layout nos dois formatos, shader de um sistema só com fallback e sem flash, Reborn sem eco/orelhas, versão 1.70.0 (213). Contratos de versão atualizados.

## [1.69.0-evolucao · Novos templates de assinatura, Paredão turbinado, letra nos palcos, efeitos de drop e mixes até 120 min] — 2026-12-29

- **4 novas famílias de templates (7 presets novos, prévia = MP4, sem flash branco/estrobo, miniaturas vetoriais exclusivas e busca na galeria):**
  - **Painel Turbo · YouTube (16:9) e Shorts · Painel Turbo (9:16):** cena GPU dedicada (`TURBO_DASH`, `TurboDashShader.kt`) com túnel noturno acelerando no grave, conta-giros esportivo com corte de giro RPM, barra F1 de 9 LEDs shift-light e display OLED central com espectro circular de 64 bandas e capa/SS/logo PNG.
  - **Gaiola de Lasers · YouTube (16:9) e Shorts · Gaiola de Lasers (9:16):** cena GPU dedicada (`LASER_CAGE`, `LaserCageShader.kt`) com palco de treliça metálica e LEDs no beat, 6 moving heads varrendo névoa volumétrica, piso reflexivo molhado, telão LED P3 com grade de micro-pixels e jatos de faíscas frias (cold sparks) nos kicks.
  - **Player Brutalista · YouTube e Shorts · Player Brutalista:** preset minimalista hardware em fundo OLED puro com destaque âmbar técnico, osciloscópio e BPM/tom sobre o Cover Stage.
  - **Saulo Songs · Spectrum:** 72 barras brancas com ponta vermelha, disco central preto, impacto Phonk ACES e zero flash branco sobre o Feline Reborn.
- **Paredão de Som turbinado:** nova série **Personalizada** com duas cores HEX próprias; modo central **Logo PNG** para usar a marca transparente do canal; opção **Mostrar título embaixo** para deixar o palco 100% limpo; **Sucção pré-drop** (0,42 s de antecipação elástica antes do drop); **Onda de choque óptica**; e **Chuva na lente** (gotas refrativas procedurais).
- **Letra sincronizada sobre Paredão e novos palcos:** o painel **Letra** (Lyrics Studio) agora funciona sobre **Paredão de Som**, **Painel Turbo** e **Gaiola de Lasers** pelo mesmo caminho do Cover Stage (com switch "Palco e efeitos | Letra").
- **Novos efeitos globais de pós-processamento GPU (no Avançado, desligados por padrão):** **Onda de choque óptica** (anel de refração que distorce a cena no kick) e **Chuva na lente** (gotas refrativas sobre o vídeo), compatíveis com qualquer cena sem custo quando em 0%.
- **Exportação de mixes longos até 120 minutos + "Testar 5 s do drop":** limite de duração aumentado de 10 min para **120 min** (até 432.000 quadros em 60 FPS), cache temporário de áudio AAC ampliado para **256 MiB**, e novo botão **"Testar 5 s do drop"** na tela de exportação para conferir o ponto mais pesado da música em baixa resolução antes do render completo.
- **Correções técnicas sob o capô:** VAO dedicado em `StudioPostEffects` e `AveeGlesCompositionRunner` (com cache de uniforms e buffers reutilizados sem alocação por quadro), `CoverCache` limitado por 16 MiB de RAM em vez de contagem fixa, controle **Tamanho do visual** liberado no **Cyber Reactor**, e `README.md` atualizado para 1.69.0.
- Projetos antigos abrem iguais: todos os campos novos têm valores padrão seguros.
- Testes novos: `EvolutionBlock169Test` cobrindo upgrades do Paredão, novos templates/galeria/busca, `SignatureStageControls`, letra nos palcos, contratos dos shaders GLES 3.0 + pós global, exportação 120 min/256 MiB/drop preview e hardening de GPU/cache. Contratos atualizados para 1.69.0-evolucao (versionCode 212).

## [1.68.0-polimento · Polimento geral: galeria organizada, aviso de versão nova e controles honestos] — 2026-12-29

- **Galeria Criar organizada:** categorias **Destaques** (abre nela: Paredão, Player Preto, capas e Feline Reborn primeiro), **YouTube**, **Shorts**, **Assinatura** (Paredão de Som + Player Preto, nos dois formatos), **Spectrum** e **Lyrics**. Nenhum template sumiu: YouTube/Shorts/Spectrum continuam cobrindo a galeria inteira, Destaques/Assinatura são atalhos sobre os mesmos templates e o Lyrics continua abrindo o estúdio de letra.
- **Busca de template** no topo do Criar, sem precisar de acento: "paredao", "player preto", "capa youtube", "feline", "assinatura" e "tiktok" acham os templates certos em qualquer categoria. Busca vazia ou sem resultado mostra o recado em português, sem tela quebrada.
- **Aviso de versão nova dentro do aplicativo** (Início e Exportações): o aplicativo lê a release pública `beta` no GitHub e, se houver versão maior que a instalada, mostra um cartão simples com **Baixar atualização** (abre o link direto do `Eterno-Studio-Beta.apk` no navegador) e **Agora não** (esconde aquela versão; a próxima volta a avisar). Sem internet ou com erro, falha em silêncio — sem cartão, sem mensagem de erro. Nunca baixa nem instala sozinho. Só o Beta oficial é avisado, porque o arquivo atualiza o pacote `.beta`.
- **Permissão nova registrada:** `INTERNET` entrou no manifesto porque sem ela o aviso de versão não tem como funcionar. É permissão normal do Android (não pede toque na tela), usada só para ler a release pública; nada do usuário é enviado.
- **Controles inertes escondidos** (revisão por cena contra o renderer; nada apagado, os valores continuam salvos e voltam ao trocar de template): no **Cover Stage** e no **Paredão**, saíram das abas Ritmo/Efeitos/Conteúdo os controles genéricos que não faziam nada ali — Resposta aos graves, Zoom no kick, Intensidade dos impactos (macro), Partículas genéricas, Textos (nome central/cartão da música, que esses templates ignoram) e Imagens genéricas — com um aviso de que reação, textos, capa e imagens ficam na aba Visual, no grupo do template. Os grupos **REBORN** (Fundo/Efeitos/Logo) só aparecem no Feline Reborn e no Cyber Reactor, sem a frase morta "ative outro template" nos demais. O que funciona continua: Força do kick detectado e, no Avançado, movimento da câmera, vinheta, lente, grão, posterizar e flash (pós compartilhado de todas as cenas).
- Projetos antigos abrem iguais: nenhum campo novo nas configurações, prévia = MP4 como antes.
- Testes novos: `PolishBlockTest` (9) — categorias/busca cobrindo todos os presets da galeria, comparação e leitura de versão da release, aviso uma vez por versão, matriz de controles inertes por cena, contratos de holder/permissão/sem instalação automática e versão 1.68.0 (211). `MainScreensLogicTest` atualizado para as categorias primárias; contratos de versão (Variant/Migration) para 211.

## [1.67.0-paredao-etapa2 · Paredão de Som — etapa 2 (coreografia, atmosfera, TikTok, qualidade máxima)] — 2026-12-29

- **O paredão agora dança por trecho da música** (análise que o aplicativo já faz, tudo pelo tempo de mídia — prévia = MP4): **intro** calma com a parede nascendo do escuro, feixes acendendo e câmera aproximando devagar; **verso** com o empurrão de sempre; **build** apertando nos últimos segundos antes do drop (caixas das bordas tremendo, chase de LED acelerando travado no beat, feixes fechando para o centro, vinheta apertando, brasas subindo mais rápido); **drop** abrindo com onda de choque, ecos dos graves recentes em anéis de luz, RGB split e bloom no impacto; **break** respirando com a névoa voltando. Câmera virtual com parallax (fundo mexe menos, brasas mexem mais), dolly e roll sutil no grave. **Sem flash forte nem estrobo.**
- **Atmosfera e chão melhores:** névoa/fumaça em camadas (longe, rolando e rente ao chão; o drop empurra o centro e limpa), piso reflexivo com faixas de LED refletidas, reflexo do SS/capa central ondulando no grave e brilho de piso molhado, brasas subindo na frente da parede. Bloom, grão e vinheta do pós existente dosados por trecho.
- **9:16 calibrado para o TikTok:** parede recolhida da coluna de botões da direita, SS/capa fora das abas do topo e título/artista acima da zona de legenda (antes o título caía dentro dela). O 16:9 mantém a composição aprovada do MVP, sem mudar nada.
- **Qualidade máxima na exportação (SSAA 1,5×):** com a qualidade **Máximo** na exportação, a cena é desenhada 1,5× maior e reduzida para o tamanho do MP4 — bordas das caixas e do SS limpas, mesmo tamanho/codec de arquivo. A prévia continua leve (sem SSAA). Em saídas muito grandes (classe 4K) ou se o aparelho não suportar a textura maior, volta sozinho para 1× em vez de arriscar a exportação. Pode demorar minutos e esquentar o celular numa música inteira, como o fundador aceitou — o tempo real só o teste no Redmi confirma.
- **Controles novos que funcionam** (grupo Paredão de Som): **Coreografia por trecho** (0% volta ao visual da primeira versão), **Câmera (zoom e balanço)**, **Fumaça**, **Brasas subindo** e **Qualidade máxima na exportação** (ligada por padrão). Projetos do MVP abrem com a mesma série/centro/empurrão e os padrões novos.
- Testes novos: `ParedaoEtapa2Test` (6) — coreografia por trecho como lógica pura, determinismo e 0% = MVP, zonas seguras do TikTok, SSAA só no Máximo exportado dentro dos limites, padrões/JSON/projeto do MVP, shader/renderer/painel. Contratos de versão atualizados para 1.67.0 (210).

## [1.66.0-migracao-guiada · Um aplicativo só: migração guiada e identidade clara] — 2026-12-29

- **Acabou a confusão dos três aplicativos:** o **Eterno Studio Beta** (`com.eterno.visualizer.beta`, mesma chave registrada) é o único aplicativo oficial e o único publicado. O estável (`com.eterno.visualizer`) e o Alpha (`com.eterno.visualizer.alpha`) estão **aposentados**: continuam definidos e assinados no código só para o caso de um dia precisar atualizar uma instalação antiga por cima para alcançar os projetos dela, mas nenhum APK deles é publicado.
- **Nome exibido mantido de propósito:** o Beta continua se chamando **"Eterno Studio Beta"** no celular enquanto os aplicativos aposentados ainda estiverem instalados — se ele virasse só "Eterno Studio", ficaria com o mesmo nome do estável aposentado e a confusão voltaria. Trocar o nome exibido não mudaria pacote, chave, projetos nem a atualização por cima; a troca pode ser feita depois que os antigos saírem do celular e os projetos estiverem conferidos no Beta.
- **Identidade visível dentro do aplicativo:** no rodapé da tela **Início** e no topo de **Exportações** aparece qual aplicativo está aberto, a variante e a versão (ex.: "Eterno Studio Beta · Beta, o aplicativo oficial · versão 1.66.0-migracao-guiada (209)"), com o aviso de que os outros estão aposentados.
- **Migração guiada nova em Exportações → "Trazer projetos de outro Eterno Studio":** passo a passo em português simples — 1) abrir o aplicativo antigo, 2) **Backup completo** nele e salvar o `.zip`, 3) voltar ao Beta e tocar em **"Restaurar backup aqui"**, 4) conferir o resumo, 5) só depois de conferir, se quiser, remover o antigo (nunca antes). Se no aplicativo antigo não aparecer "Backup completo", o guia manda não apagar nada e avisar.
- **Conferência visível depois de restaurar:** o resumo não é mais só um aviso que some — fica em Exportações, no cartão do guia, mostrando quantos projetos vieram, quantos com a música já vinculada, quantos com capa/imagem própria, quantos arquivos de mídia, os nomes dos projetos que vieram e qualquer aviso do que ficou de fora. O aviso rápido ao restaurar também mostra projetos/música/capa. Restaurar continua acrescentando sem apagar os projetos que já existem; backup só de configurações (JSON) continua restaurando e a conferência mostra 0 com música/capa, com o aviso para selecionar as músicas de novo.
- **Publicação dos APKs aposentados continua bloqueada (e agora é opcional):** não há artefato estável/Alpha no CI (o workflow atual compila e publica só o Beta) nem caminho pelo conector GitHub para subir esses APKs sem a permissão **Workflows** do aplicativo Muse (o GitHub recusa escrever `.github/workflows/build.yml` com 403). O workflow pronto continua guardado como `eterno-build-workflow-1.63.yml`; ele só entra se o fundador liberar a permissão Workflows do aplicativo Muse nas configurações do GitHub ou colar o arquivo pela interface web. Como estável/Alpha estão aposentados, isso não bloqueia nada do uso diário: o caminho dos projetos é o Backup completo → Restaurar no Beta.
- Projetos antigos abrem iguais: nenhum formato novo, nenhum campo novo nas configurações.
- Testes novos: `MigrationGuideTest` (6) — identidade das três variantes, ordem dos passos (backup → restaurar → conferir → só então remover), conferência com contagens de música/capa, detecção de capa, fiação da UI com holders de 1 parâmetro e decisão do nome exibido/variantes aposentadas. `VariantPublishingContractTest` atualizado para a 1.66.0 (209).

## [1.65.0-paredao-mvp · Paredão de Som — etapa 1 (MVP visual)] — 2026-12-29

- **Template de assinatura novo, em dois formatos:** **Paredão de Som · YouTube** (16:9) e **Shorts · Paredão de Som** (9:16), na galeria Criar (Vídeos longos e Shorts) e nos destaques. É a mesma cena reenquadrada: grade de 7×4 caixas no YouTube e 4×6 nos Shorts.
- **O paredão:** parede de caixas de som de baile desenhada por código (gabinete, cone, tweeter, parafusos e faixa de LED em cada caixa, sem imagem externa), ocupando a tela sobre um halo da cor da série, com feixes laterais, fumaça baixa e piso reflexivo simples. No centro, o **SS com coroa** em neon desenhado proceduralmente; título e artista legíveis embaixo do paredão.
- **Reação à música (tempo de mídia, prévia = MP4):** cada grave empurra os cones com uma onda que sai do centro, a parede inteira avança um pouco e a câmera dá o soco; os agudos/hat piscam os LEDs em xadrez como luz de baile; no drop as duas metades do paredão deslizam abrindo e soltam uma onda de luz da cor da série. **Sem flash forte nem estrobo** por padrão.
- **Controles que funcionam de verdade** (grupo Paredão de Som em Personalizar, só neste template): **Série de cor** (Marca Saulo Songs rosa/roxo, Hardtekk vermelho/laranja, Slowed roxo/magenta, Funk ciano/verde-água), **Centro** (SS com coroa, Capa, SS + capa), **Empurrão do grave**, **Luz de baile**, **Abrir no drop** com força da abertura, nome da música/artista e escolha da capa (sem capa escolhida, entra a capa embutida na música).
- **Qualidade:** prévia leve pelos alvos de qualidade que já existem (Econômico/Equilibrado/Máximo); na exportação, escolha **Máximo** para o acabamento cheio — pode demorar minutos numa música inteira, como o fundador aceitou. Sem sistema novo de supersampling nesta etapa.
- **Segurança:** shader novo compilado só ao entrar no template, com reserva escura + título se o driver recusar (nunca fecha o app); controles agrupados fora do `CoverStageControls`; projetos antigos abrem iguais (sem o campo novo, valem os padrões).
- **É a etapa 1 de 5 da especificação.** Faltam, nas próximas etapas (só depois do teste no Redmi): coreografia completa por seção (intro/build/break, ecos de kick, chase travado no beat), atmosfera e chão elaborados (névoa volumétrica, reflexo espelhado, brasas, foco simulado), calibragem fina de bloom/grão e, por último, supersampling espacial/temporal opcional na exportação máxima.
- Testes novos: `ParedaoDeSomTest` (8) — presets/formatos/galeria, séries, faixas dos controles, envelope do kick e abertura do drop, salvar/abrir e projeto antigo, contrato do shader, compilação preguiçosa com reserva e assinatura pequena do painel.

## [1.64.0-player-preto-custom · Player Preto: barras vermelhas e tamanho do template] — 2026-12-28

- **Pedido do fundador:** conseguir aumentar/diminuir as duas barras vermelhas do Player Preto (mais aberto ou mais fechado) e aumentar/diminuir o template todo, para ele não ficar cortado na tela. As duas barras são as duas faixas vermelhas do player: a linha de progresso (com as agulhas do espectro) e a forma de onda da fita com a janela que enche.
- **Novo, no grupo Player (só no Player Preto/Prévia, Shorts 9:16 e YouTube 16:9):**
  - **Barras vermelhas** (50% a 160%, padrão 100% = visual aprovado): engrossa as duas faixas, deixa as barras da onda mais altas e afasta um pouco uma faixa da outra (mais aberto); diminuindo, ficam mais finas e fechadas.
  - **Tamanho do template** (40% a 135%, padrão 100%): capa, título, artista, barras e onda crescem/encolhem juntos. Diminuindo, as pontas da onda também entram para dentro da tela em vez de continuarem cortadas nas bordas; o anel de luz em volta do cartão acompanha. No Player Preto ele substitui o antigo slider "Tamanho" (que continua nos outros players).
- Projetos antigos abrem com a mesma imagem: sem os campos novos, as barras ficam em 100% e o tamanho antigo do player vira o Tamanho do template. Prévia e MP4 usam o mesmo renderer e o tempo da mídia; sem flash novo.
- Testes novos: `CoverPlayerCustomTest` (5) — padrões nos dois presets, faixas, escala nos dois formatos, salvar/abrir e projeto antigo, contrato shader/renderer/painel.

## [1.63.0-backup-completo · Backup completo e os três aplicativos atualizáveis] — 2026-12-28

- **Por que o outro Eterno Studio não atualizava:** existem três aplicativos com o mesmo nome no celular — **Eterno Studio** (estável 5.3), **Eterno Studio Alpha** (5.4.1) e **Eterno Studio Beta** (atual). Para o Android são aplicativos diferentes: um nunca atualiza por cima do outro, e os projetos de cada um ficam guardados separados. Além disso, só o Beta era assinado com a chave registrada; os antigos foram assinados com chaves de compilação que não existem mais, então mesmo o arquivo certo pode ser recusado ao atualizar por cima.
- **Beta 1.63 publicado e atualizável por cima do Beta:** `Eterno-Studio-Beta.apk` (pacote `com.eterno.visualizer.beta`, mesma chave registrada) continua saindo na release `beta` pelo workflow atual — é só baixar e atualizar por cima do Beta instalado, sem perder projetos.
- **Estável/Alpha assinados existem no código, publicação aguardando permissão:** as variantes estável (`com.eterno.visualizer`) e Alpha (`com.eterno.visualizer.alpha`) já estão definidas e assinadas com a mesma chave registrada no `build.gradle.kts`, e o workflow novo que compila, confere pacote/versão/assinatura e publica os três APKs (`Eterno-Studio-Beta.apk`, `Eterno-Studio.apk`, `Eterno-Studio-Alpha.apk`) está pronto. Ele ainda não entrou porque o aplicativo GitHub da Muse não tem permissão **Workflows** (o GitHub recusa enviar `.github/workflows/build.yml` com erro 403). O arquivo pronto fica guardado como `eterno-build-workflow-1.63.yml`; os APKs estável/Alpha só serão publicados quando esse workflow entrar — seja o fundador liberando a permissão Workflows do aplicativo no GitHub, seja colando o arquivo pela interface web do GitHub. Até lá, para levar projetos do outro aplicativo para o Beta, use o backup completo abaixo.
- **Backup completo (novo, em Exportações):** um arquivo só (`.zip`) com os projetos **e** as músicas e imagens deles (capa, logo, fundo, vídeo de fundo, imagens de elementos, fonte da letra). Restaurar acrescenta os projetos sem apagar os que já existem, e a música já vem vinculada — não precisa selecionar de novo. Se alguma mídia não puder ser lida ou for uma cena importada (.viz, que é uma pasta), o aplicativo avisa exatamente o que ficou de fora em vez de fingir que foi tudo.
- **Backup só de configurações continua existindo** (JSON leve, sem músicas), e backups JSON feitos em versões antigas continuam restaurando.
- Sem permissão nova: salvar/restaurar usa o seletor de arquivos do Android. As mídias restauradas ficam na pasta privada do aplicativo.
- Testes novos: `StudioCompleteBackupTest` (9) e `VariantPublishingContractTest` (2).

## [1.62.0-editor-fix · Correção do fechamento ao entrar nos estúdios] — 2026-12-28

- **Causa-raiz encontrada (prints do Redmi do fundador, já na 1.61.0):** não era shader nem GPU — a hipótese do bloco 61 estava errada. O Android recusava a tela do editor inteira ao carregá-la (`java.lang.VerifyError: Verifier rejected class VisualizerEditorKt ... register v2 has type Long (High Half) but expected Integer`). A função do editor tinha virado um gigante de ~1.400 linhas com 24 parâmetros (dois deles de tempo, tipo Long), mais os parâmetros escondidos que o Compose adiciona; o verificador do aparelho rejeitava a classe e os dois estúdios (visualizer e lyrics, a mesma tela) fechavam na hora. A proteção de renderer do bloco 61 continua valendo para falhas de desenho, mas não cobre esse tipo de erro, que acontece antes de desenhar qualquer coisa.
- **Correção estrutural, sem mudar o visual:** os 24 parâmetros do editor viraram um único objeto (`VisualizerEditorArgs`); as 8 abas, o cabeçalho, a prévia, a tela cheia e a rota de exportação saíram para `VisualizerEditorTabs.kt`, cada um uma função pequena em classe própria. Os painéis do caminho de entrada com o mesmo formato também foram divididos: Personalizar (22 parâmetros, ~740 linhas → holder + 4 abas em `EternoPersonalizationTabs.kt`), Lyrics Studio (holder) e os controles da Capa (~1.570 linhas → 3 seções em `CoverStagePanelSections.kt`).
- **Trava de regressão:** `EditorVerifyErrorContractTest` (4) confere no CI que as assinaturas continuam com no máximo 2 parâmetros e que o método do editor não volta a crescer.
- Sem controles novos, sem campo novo: projetos antigos abrem iguais. Falta o teste no Redmi do fundador (entrar nos dois estúdios e no Player Preto).

## [1.61.0-player-preto · Player Preto: preto e vermelho, Shorts e YouTube] — 2026-12-28

- **Dois templates novos, da referência do fundador** (funk brasileiro + hardtekkk):
  - **Shorts · Player Preto** (9:16, TikTok/Reels) e **Player Preto · YouTube** (16:9), na galeria Criar e o de Shorts também nos destaques.
  - Fundo preto puro, capa pequena no topo com contorno líquido vermelho, título e artista centralizados, progresso vermelho com o selo "30" e a forma de onda vermelha de ponta a ponta, com a janela que enche conforme a música toca.
  - Bem trabalhado com os efeitos que já existem: brasas, contorno de luz em volta do cartão, bloom, brilho passando na capa, soco nos kicks fortes, player 3D respirando no grave, diretor de drop Phonk e seções (partes calmas seguram os efeitos). Sem flash forte por padrão.
  - Rápido de postar: fundo preto é barato de renderizar; é escolher a música e a capa, exportar e postar. O de Shorts tem gancho "soco do escuro" e loop perfeito.
- **A cor de destaque do player Prévia agora pinta o player inteiro:** borda da capa, linha de progresso, agulhas do espectro e a forma de onda com a janela. Com o branco da Prévia 30s o visual continua o de antes; trocando a cor nos ajustes, o player inteiro acompanha.
- Tudo pelo tempo da mídia (prévia = MP4) e sem controles novos: projetos antigos abrem iguais.
- **Proteção contra o fechamento ao entrar nos estúdios:** o aplicativo abria, mas fechava sem mensagem ao entrar no estúdio do visualizador ou no de lyrics. Agora o renderer guarda a criação da superfície e cada quadro: a primeira falha é registrada e os quadros seguintes são um fundo preto de reserva, em vez de o processo morrer. Os shaders base (fundo, chrome, elementais, barras, título, timer, blur e composite) são ligados com proteção: se o driver de vídeo recusar um deles, ele fica desligado e a cena correspondente é pulada com segurança (o composite recusado vira uma cópia direta da cena, sem bloom/tremor/grão). Sem erro, o visual não muda.
- **Arquivo de diagnóstico no aparelho:** cada falha guardada (e qualquer fechamento fora do renderer) grava etapa, cena, registro do driver e pilha de erro em `Android/data/com.eterno.visualizer.beta/files/diagnostico-eterno.txt`, acessível pelo gerenciador de arquivos para enviar por mensagem. Nada sai do aparelho sozinho e nenhuma permissão nova é pedida.

## [1.60.0-lyrics-text-fx · Lyrics Studio: 7 efeitos de texto novos] — 2026-12-12

- **Novos em Efeitos → Adicionar efeito:**
  - **Holograma:** texto ciano translúcido com linhas que sobem. Ajustes: densidade e velocidade.
  - **Neon falhando:** a letra apaga e volta como um letreiro com defeito. Ajuste: frequência.
  - **Degradê em movimento:** as cores correm pelas letras, entre a cor 1 e a cor 2 do estilo ou em arco-íris. Ajustes: velocidade e "Arco-íris".
  - **Cromado:** metal espelhado com horizonte brilhante. Ajuste: brilho.
  - **Pixelado:** letras em pixels grandes. Ajuste: tamanho do pixel.
  - **Fogo:** amarelo embaixo, vermelho em cima, tremulando. Ajuste: velocidade.
  - **Glitch em blocos:** faixas da letra deslizam de lado por instantes. Ajuste: frequência.
- Todos têm intensidade e "Reage ao beat", como os efeitos que já existiam.
- São calculados pelo tempo da mídia (prévia = MP4) e foram conferidos renderizados em WebGL2.

## [1.59.0-lyrics-worlds · Lyrics Studio: 10 fundos e 6 efeitos de fundo novos] — 2026-12-12

- **10 fundos novos (Fundo → Fundo):** Aurora boreal, Pôr do sol retrô, Plasma, Nebulosa, Oceano ao pôr do sol, Lâmpada de lava, Caleidoscópio, Seda, Dobra estelar e Céu com nuvens.
  - Cada um abre com uma paleta que combina com ele. Depois dá para trocar a base, a cor 2 e o brilho, o escurecer (com keyframe) e a velocidade.
  - São artificiais por padrão. Para pulsar no beat, use Ritmo → Fundo. Os 4 mundos antigos continuam pulsando como antes.
- **6 efeitos de fundo novos (Fundo → Efeitos de fundo):**
  - Pétalas e Confete, que acompanham o vento.
  - Bolhas e Chuva digital.
  - Brilhos (estrelas de quatro pontas) e Corações.
- Todos são desenhados pelo tempo da mídia (prévia = MP4) e conferidos renderizados em WebGL2 (GLSL ES 3.00).

## [1.58.0-lyrics-fade-logo · Lyrics Studio: fade in/out e efeitos de logo] — 2026-12-12

- **Novo, Fundo → "Fade in e fade out":** o vídeo do Lyrics entra e sai de preto, branco ou uma cor à escolha.
  - Atalhos: Sem fade, Suave (1,5 s / 3 s), Cinema (3 s / 5 s) e Rápido (0,5 s / 1 s). Os tempos também se ajustam à mão: até 8 s de entrada e 12 s de saída.
  - "O áudio também faz fade" (ligado de fábrica): a exportação abaixa e sobe o som na mesma curva da imagem.
  - O fade acompanha o vídeo exportado. Num corte (Shorts, gancho, vários Shorts), ele fica nas bordas do corte; na prévia, no começo e no fim da música.
- **Novo, efeitos do logo (Fundo → Logo):**
  - 8 animações novas: Pulsar no kick, Respirar, Girar, Balançar, Tremer no kick, Batimento, RGB no kick e Neon falhando. Todas têm controle de força.
  - Entrada e saída: Aparecer, Pop, Descer, Subir, Zoom de longe, Girar, Desfoque e Glitch, com duração ajustável. A saída acontece no fim do vídeo.
  - "Aparecer depois de" de 0 a 30 s.
  - Acabamento: brilho neon com cor, sombra e reflexo de luz que atravessa o logo.
- Tudo é calculado pelo tempo da mídia, então prévia e MP4 ficam iguais. As animações "no kick" usam os kicks analisados.
- Projetos antigos abrem iguais: sem fade, e Flutuar e Glitch com o mesmo movimento de antes.

## [1.57.0-maintenance · Manutenção e otimização] — 2026-12-12

- **Otimização:** o motor de vídeo (prévia e exportação) e o motor do Lyrics guardam as posições das variáveis dos shaders. Antes, cada quadro pedia cerca de 500 buscas por nome ao driver de vídeo; agora cada nome é buscado uma vez por sessão de GL (`GlUniformCache`). O visual não muda, só sobra CPU no quadro.
- **Correções do lint:**
  - `android:windowLightNavigationBar` só existe a partir do Android 8.1. Saiu do tema base e foi para `values-v27`.
  - Havia um BOM invisível no meio de `Lyrics.kt` (limpeza do texto colado). Virou o escape `\uFEFF`, com o mesmo comportamento.
  - `@OptIn` do Media3 em `EternoApp` trocado pela anotação do AndroidX, que o lint reconhece.
- Os 5 avisos de "indentação suspeita" em `EternoGpuPreview.kt` foram conferidos um a um. São falsos: o código está aninhado do jeito certo.
- Bateria completa antes da mudança: 848 testes, nenhuma falha.

## [1.56.0-thumb-ab · 3 thumbnails para o teste A/B] — 2026-12-12

- **Novo:** em Exportar → Thumbnail do YouTube, o botão "3 versões para o teste A/B". Ele gera três thumbnails para o "Testar e comparar" do YouTube:
  - A: drop, título à esquerda, fonte Anton.
  - B: outro momento forte da música, título no centro, fonte Bebas.
  - C: drop, título embaixo, fonte Montserrat.
- As três ficam na pasta que você escolher, com os nomes _A, _B e _C.
- Novo momento "Outro momento" também na thumbnail única: o golpe mais forte de outro bom trecho, longe do drop.

## [1.55.0-youtube-loudness · Volume no padrão do YouTube] — 2026-12-12

- **Novo (opcional, desligado de fábrica):** em Exportar → Presets, o botão "Volume no padrão do YouTube".
  - Mede a loudness do trecho exportado pelo padrão ITU-R BS.1770 e acerta o volume para -14 LUFS, o nível em que o YouTube toca música.
  - Música alta é abaixada. Música baixa sobe até onde os picos deixam (-1 dB), sem compressor e sem distorção.
- Vale para todas as exportações: a normal, a fila de músicas e os vários Shorts.
- Com o botão ligado, o áudio é sempre recodificado em AAC, mesmo quando poderia ser copiado.
- Se a medição falhar, o vídeo sai com o áudio original.

## [1.54.0-moments-shorts · Vários Shorts desta música] — 2026-12-12

- **Novo:** em Exportar → Presets, o cartão "Vários Shorts desta música". Ele acha os melhores momentos da música aberta e exporta um Short para cada, numa pasta.
  - Os drops vêm primeiro e nenhum trecho se repete.
  - Escolha de 2 a 5 Shorts, com 15, 30 ou 60 s cada.
- Cada Short começa um compasso antes do drop, como o corte do TikTok, e ganha o próprio gancho e loop.
- A música é analisada uma vez só para todos os Shorts. A exportação roda em segundo plano, como a fila de várias músicas.

## [1.53.0-templates-3 · Templates 3.0] — 2026-12-12

Quatro templates novos que juntam os recursos dos blocos 47 a 52:
- **Mix ao vivo · YouTube:** lasers lentos atrás da capa, barras neon em volta, lista de faixas no canto, aviso "Agora tocando / A seguir" e botão Inscreva-se. Basta preencher a lista de faixas.
- **Hiperespaço · YouTube:** a capa voando entre estrelas que aceleram no kick, túnel ao fundo, aproximação lenta e salto no drop.
- **Shorts · Festa de lasers:** cápsula neon sobre lasers, visualizador em volta do card, soco do escuro com loop perfeito e "Ative o som" no começo.
- **Shorts · Túnel neon:** player de vidro num túnel neon, linhas de fita sobre o card, batida com loop perfeito e uma pergunta pedindo comentário.

Cada um tem miniatura própria na aba Criar. Como nos outros templates, o nome, a assinatura e o logo do canal são mantidos.

## [1.52.0-youtube-text · Título, descrição e hashtags prontos] — 2026-12-12

- **Novo:** o grupo "Texto para o YouTube" monta o título ("Artista - Música", com #Shorts no vídeo vertical) e a descrição completa: nome, capítulos da lista de faixas, rodapé do canal e hashtags.
- O rodapé (links, créditos) e as hashtags do canal ficam salvos no aparelho para os próximos vídeos.
- Hashtags limpas e sem repetir, no máximo 15. O painel avisa o que o YouTube recusa: título acima de 100 caracteres, descrição acima de 5000, < ou > na descrição, capítulos fora da regra.
- Botões para copiar o título e a descrição. Textos em português ou inglês.

## [1.51.0-now-playing · Aviso "Agora tocando / A seguir" para mixes] — 2026-12-12

- **Novo:** em Lista de faixas · mix, o aviso "Agora tocando". Um cartão entra pela esquerda quando cada faixa começa, com barrinhas de equalizador que pulam no kick e uma linha que mostra o tempo restante. Alguns segundos antes da próxima faixa, ele avisa "A seguir".
- Funciona mesmo com a lista do canto desligada. Uma linha escrita "Artista - Música" mostra o artista embaixo do título.
- Textos em português ou inglês, com duração e altura ajustáveis. Usa a cor de destaque da lista.
- Nos Shorts cortados no meio do mix, a faixa que já está tocando é anunciada no começo do corte.
- Prévia e vídeo iguais (prévia = MP4). Num corte de Shorts, o anúncio do começo do corte só aparece no vídeo exportado (a prévia não conhece o corte), como os adesivos.

## [1.50.0-card-ring-hook · Anel colado no card durante o gancho] — 2026-12-12

- **Correção:** nos Shorts com gancho ligado (Soco do escuro, Batida, Clarão), o visualizador em volta do card tremia e crescia junto com o fundo enquanto o card ficava parado. Agora o anel acompanha o card durante todo o gancho.
- Prévia e vídeo iguais (prévia = MP4).

## [1.49.0-shorts-stickers · Engajamento nos Shorts] — 2026-12-12

- **Novo grupo "Engajamento · Shorts"** com dois adesivos desenhados do zero (sem marca de plataforma), que também servem nos vídeos longos:
  - **"Ative o som":** uma pílula com um alto-falante cujas ondas acendem uma a uma, no topo, nos primeiros segundos (1,5 a 8 s). Segura quem chega com o som desligado.
  - **Pergunta para comentar:** um balão de fala branco ("NOTA DE 0 A 10? COMENTA") que entra no segundo escolhido e pode voltar a cada N segundos. Comentário ajuda o vídeo a ser mostrado.
- Os dois entram com um pulinho, pulsam no kick analisado e saem suaves. Nunca aparecem por cima do cartão de abertura.
- Contam a partir do começo do vídeo: num Shorts cortado no meio da música (exportação em lote em volta do drop), o "Ative o som" e a pergunta aparecem no começo desse Shorts.
- Textos prontos em português e inglês (dá para editar), altura do balão e cor de destaque ajustáveis.
- Prévia e vídeo iguais (prévia = MP4): tudo vem do tempo da mídia e do kick da análise.

## [1.48.0-travel-fx · Hiperespaço, túnel e lasers] — 2026-12-12

- **Três fundos novos** em "Efeitos 2.0 · Fundo", para vídeos longos e Shorts:
  - **Hiperespaço:** estrelas saem da capa (ou do card nos Shorts) como num salto para a velocidade da luz; os riscos esticam no kick e no drop.
  - **Túnel neon:** molduras arredondadas voam para fora da capa, cada uma de uma cor, acendendo no kick.
  - **Show de lasers:** 8 feixes saem de baixo e varrem a tela devagar, piscam no kick e engrossam no drop.
- **A viagem acelera com a música:** a distância percorrida cresce com o tempo e dá uma arrancada suave a cada kick analisado (os fortes empurram mais) e um salto em cada drop. Nunca volta para trás nem dá tranco. Ajustes: "Velocidade da viagem" e "Arrancada no kick".
- **Dois looks novos:** "Salto no hiperespaço" e "Festa de lasers".
- Funcionam sobre o fundo preto dos Shorts. Prévia e vídeo iguais (prévia = MP4): a viagem vem do tempo da mídia e da lista de kicks, nunca dos quadros anteriores.

## [1.47.0-shorts-parity · Shorts com visualizador e VHS] — 2026-12-12

- **Visualizador em volta do card nos Shorts:** com o player dos Shorts ligado (Prévia 30s, Vidro ou Cápsula), o "Visualizador em volta da capa" deixa de sumir e passa a rodar em volta do card, seguindo o tamanho, a posição, o canto arredondado e a respiração 3D dele. Vale para os 15 estilos (barras, neon, faíscas, fita de luz, moldura pulsando, círculos e ondas). Abre e fecha junto com o card.
- **VHS nos Shorts:** com o fundo preto dos Shorts, todos os efeitos de tela agora ligam o palco (rastreio, tremido, sangria de cor, ondulação, barra de interferência, lente, CRT, mosaico, meio-tom, bloom, duotone, cor e vinheta na batida). Antes só linhas, chiado e cor de fita ligavam; os outros ficavam num preto liso.
- **VHS por cima do card:** com "Fundo e capa", os efeitos de tela agora passam também por cima do card do player, num passe depois dele com as mesmas contas do palco. O palco deixa esses efeitos de fora nessa hora, então nada é aplicado duas vezes. "Só no fundo" continua deixando o card limpo.
- Prévia e vídeo iguais (prévia = MP4): tudo vem do tempo da mídia e da análise.

## [1.46.0-grid-lock · Travar na grade] — 2026-12-12

- **Nova chave "Travar na grade"** no ajuste de sincronia (desligada por padrão): kicks quase no tempo (até 30 ms) encaixam na grade da batida, em semicolcheias, e o vídeo pulsa como uma máquina.
- Antes de travar, a grade é alinhada aos kicks firmes de cada trecho (8 batidas em volta), então travar não adianta nem atrasa um trecho. A distância de encaixe segue a batida de cada trecho.
- Viradas e golpes fora do tempo ficam onde foram tocados; dois kicks que caem no mesmo ponto viram um só (fica o mais forte).
- Kicks apagados à mão continuam apagados sem levar o vizinho junto; kicks postos à mão perto da grade encaixam no mesmo ponto dos travados (nunca um do lado do outro), e os postos longe da grade ficam onde estão. Nenhum kick vai para antes do início nem depois do fim.
- O editor de kicks e a barra de tempo mostram na hora os kicks travados. A calibração com toques mede contra os kicks como tocados (sem a trava).
- Correção geral: flash, impacto, eventos e letra nunca ficam presos aos kicks antigos depois de uma troca (prévia = MP4).
- Vale igual na prévia, no vídeo exportado e na exportação de várias músicas (prévia = MP4). Salvo no projeto.

## [1.45.0-tap-calibration · Calibrar com toques] — 2026-12-12

- **Novo cartão "Calibrar com toques"** no ajuste de sincronia: com a música tocando, você toca no quadrado a cada kick que ouve (18 toques) e o app mede o atraso do som na saída escolhida (alto-falante, fone com fio ou Bluetooth).
- Mostra o atraso medido e a variação; "Usar" salva para aquela saída, igual ao ajuste manual.
- Aguenta alguns toques errados ou duplos, ignora os 2 primeiros (aquecimento) e pede para refazer quando os toques não seguem o kick.
- Funciona mesmo quando o atraso do Bluetooth é maior que meia batida.
- Quando os kicks são certinhos demais e dois atrasos servem igual, avisa em vez de chutar; se o atraso passa do ajuste (−250 a +350 ms), mostra o valor em vez de cortar. Só conta toques com a música em 1x.
- Usa a hora exata do toque na tela, sem o atraso da interface.
- Só a prévia: o vídeo exportado não usa o ajuste (o MP4 já sai sincronizado).

## [1.44.0-kick-precision · Analisador 3.4: kick no milissegundo] — 2026-12-12

- **Kick no tempo exato:** a análise guarda um envelope fino (blocos de 1 ms) dos graves (30–250 Hz) e do soco (110–500 Hz) e leva cada kick ao ataque real. Antes o kick caía na janela de 11,6 ms da análise e um 808 sem soco podia variar ±17 ms; agora fica a ±3 ms.
- **Nenhuma batida de fora:**
  - golpes fracos até 24 dB abaixo dos kicks fortes agora contam (antes sumiam a partir de ~17 dB), reagindo menos que os fortes;
  - um kick fraco debaixo de um pad ou baixo longo não é mais confundido com nota de baixo, quando o soco dele aparece;
  - uma semicolcheia fraca logo depois de um acento conta quando o envelope fino mostra um ataque novo.
- Continua recusando nota de baixo, chimbal sobre sub e caixa (testes antigos passam).
- Cache da análise v14: as músicas são analisadas de novo na primeira vez.
- Tudo offline e determinístico (prévia = MP4).

## [1.43.0-hook-loop · Gancho e loop perfeito] — 2026-12-12

- **Novo grupo "🪝 Gancho e loop"** na Capa, para vídeo longo e Shorts:
  - **Gancho no 1º segundo:** Soco do escuro (sai do preto com zoom e clarão), Batida (começa perto e bate no lugar com tremida) ou Clarão (sai do branco). Duração de 0,4 a 2 s.
  - **Contagem 3, 2, 1:** números grandes com brilho e anel nos 3 beats antes do drop (só no 1º drop ou em todos). Usa a grade de beats da análise.
  - **Loop perfeito (Shorts):** o fim repete o gancho ao contrário, então o último quadro fica igual ao primeiro.
- O look "Shorts de cinema" já vem com o gancho e a contagem.
- Tudo pelo tempo de mídia (prévia = MP4).
- Revisão: no vídeo exportado o gancho começa no 1º quadro e o loop fecha no último, mesmo num recorte (o último quadro fica igual ao primeiro); o preto e a contagem ficam por cima de tudo (letra, etiquetas, abertura, tela final, inscreva-se); o clarão do drop não fura o preto; o cartão dos Shorts não leva o zoom do gancho; a contagem não estica com falha na grade; o anel não sai pelas laterais.

## [1.42.0-player-3d · Player 3D] — 2026-12-12

- **Novo grupo "🧊 Player 3D"** na Capa:
  - **Inclinação 3D:** a capa (vídeo longo) e o cartão dos Shorts balançam em profundidade e "acenam" em cada kick.
  - **Respira no kick:** cresce um pouco a cada kick e volta.
  - **Piso espelhado:** o cartão se reflete num piso que some aos poucos (no vídeo longo, liga o piso de vidro da capa).
  - **Vidro que entorta o fundo (cartão):** o fundo de verdade aparece pelo cartão, curvado na borda como uma lente, com um leve arco-íris.
  - **Espectro na borda (cartão):** barras da música saindo da borda do cartão, espelhadas.
  - **Rastro de movimento (cartão):** o cartão borra junto com os movimentos rápidos da câmera (chicote, tremidas).
- O look "Shorts de cinema" já vem com o Player 3D ligado.
- Tudo pelo tempo de mídia e pelos kicks da análise (prévia = MP4).
- Revisão: a capa acena para o mesmo lado do cartão; a respiração e o espectro não saem pelas laterais do Shorts; o reflexo encosta na base inclinada; a lente e a borda só aparecem quando o cartão abre; o rastro ficou mais leve (vidro e lente lidos uma vez); sem cópia do fundo com a tela apagada.

## [1.41.0-beat-edit · Edição automática no beat] — 2026-12-12

- **Novo grupo "✂️ Edição automática"** na Capa, para vídeo longo e Shorts: cortes de editor nos kicks da análise.
  - **Cortes:** zoom-soco, chicote (desliza de lado com borrão), rampa de velocidade, flash invertido, corte espelhado e tranco.
  - **Estilos:** Edit TikTok (todos), Suave (zoom e rampa), Pesado (chicote, flash, espelho, tranco), Limpo (só zoom).
  - **Ajustes:** força, quantidade de cortes (de um por compasso até todo kick) e "cortar só no trecho pesado".
  - Nunca repete o mesmo corte duas vezes seguidas; no trecho calmo corta a metade.
  - O zoom sempre cobre o movimento, sem mostrar borda; o cartão dos Shorts acompanha a câmera.
- Os looks "Phonk drift" e "Shorts de cinema" já vêm com a edição ligada.
- Segue o tempo de mídia e a análise pronta (prévia = MP4).
- Revisão: o corte espelhado fica de fora quando há nome da música, assinatura ou logo no vídeo (não lê ao contrário); o cartão dos Shorts segue o fundo durante o espelho; o chicote não mostra borda; um corte novo não faz o zoom voltar de repente; o flash invertido dura uns 3 quadros; o ajuste de quantidade mostra o passo real.

## [1.40.0-drop-director · Diretor do drop] — 2026-12-12

- **Novo grupo "💥 Diretor do drop"** na Capa, para vídeo longo e Shorts:
  - **Subida:** nos segundos antes de cada drop, o fundo desfoca, a cor some, a imagem escurece e treme, as faixas pretas fecham, a capa encolhe e a luz pulsa cada vez mais rápido.
  - **Explosão no drop:** clarão (cobre também o cartão dos Shorts), onda de choque, cores separadas, soco de câmera com borrão e uma rajada de partículas. Com as partículas desligadas, a rajada usa as partículas do estilo.
  - **Estilos:** Phonk (vermelho e roxo, brasas), Trap (azul frio, faixas pretas, faíscas), EDM (neon, luz rápida, fogos) e Funk (dourado, soco forte, confete).
  - **Ajustes:** força, duração da subida (1,5 a 8 s) e "cor do estilo no trecho pesado".
- Os looks "Phonk drift" e "Shorts de cinema" já vêm com o diretor ligado.
- Segue os drops da análise e o tempo de mídia (prévia = MP4).
- Revisão: a rajada de partículas voa até o fim (não some em 1,4 s), a tremida não mostra borda no vertical, o desfoque não apaga a capa, o clarão volta certo depois de sair e voltar ao app, e a rajada não repete o desenho dos kicks.

## [1.39.0-opening-plus · Cartão de abertura com mais estilos e opções] — 2026-12-12

- **5 estilos novos** no Cartão de abertura (vídeo longo e Shorts):
  - **Glitch:** o título entra quebrado em fatias, com as cores separadas e linhas de TV, e dá uns soluços depois.
  - **Máquina de escrever:** o título é digitado letra por letra, com um cursor piscando.
  - **Impacto:** o título cai grande na tela e assenta com um clarão e um tranco.
  - **Cortina:** duas portas na cor de destaque se abrem para cima e para baixo.
  - **Luxo:** título dourado com uma luz passando pelas letras e uma moldura fina.
- **Opções novas:**
  - Fundo do cartão: do estilo, preto, vídeo escurecido, cor de destaque ou sem fundo.
  - Saída: do estilo, some, zoom, sobe ou cortina lateral.
  - Posição dos textos: centro, em cima ou embaixo.
  - Tamanho dos textos: de 70% a 140%.
  - Linha de destaque: liga ou desliga.
- Tudo segue o tempo de mídia (prévia = MP4). Projetos antigos abrem com o mesmo cartão de antes.
- Correções da revisão: a saída "Some" agora some mais cedo e rápido, sem mexer nada; as piscadas do Glitch ficam regulares no MP4 a 30 quadros por segundo; a máquina de escrever digita num ritmo constante e não mostra cursor sem título; as linhas de TV do Glitch ficam iguais na prévia e no MP4; a saída "Sobe" leva o fundo junto, com borda suave.
- Interno: os ajustes do cartão foram agrupados em `CoverOpenFx`, porque os ajustes da Capa chegaram ao limite da JVM.

## [1.38.0-bg-distort · Distorções novas no fundo] — 2026-12-12

- **Grupo "09 Distorção do fundo"** com 5 opções novas, para vídeo longo e Shorts (vale para a foto e para o vídeo ou imagem de fundo):
  - **Ondulação (água):** anéis de água correm do meio para fora.
  - **Caleidoscópio:** o fundo vira de 3 a 12 fatias espelhadas, girando devagar.
  - **Lente (olho de peixe):** o meio do fundo incha e respira devagar.
  - **Fatias no kick:** a cada kick a tela é cortada em tiras que pulam de lado e voltam.
  - **Espelho:** Lados, Cima e baixo, ou 4 cantos.
- **Reage ao kick:** todas as distorções (as antigas também) crescem a cada kick. Desligado por padrão, então os projetos antigos não mudam.
- Fatias e "Reage ao kick" seguem os kicks da análise (prévia = MP4) e começam quando a análise termina.
- Correções da revisão: as fatias usam sempre o kick mais novo e não trocam de desenho no meio do kick; "Reage ao kick" segue só o kick (sem o grave) e funciona mesmo com o beat do fundo desligado; o espelho fica no centro da tela; o meio da ondulação e do caleidoscópio não tem mais pontinho.

## [1.37.0-particles-plus · Partículas novas] — 2026-12-12

- **7 estilos novos de partículas** na Capa (vídeo longo e Shorts), todos no ritmo do kick e pelo tempo de mídia:
  - **Confete:** papéis coloridos voam do alto da capa, giram e caem passando pela capa.
  - **Bolhas:** bolhas de sabão com brilho sobem devagar, balançando.
  - **Pétalas:** pétalas leves saem da capa e flutuam com o vento.
  - **Estrelas:** estrelas de quatro pontas estouram da capa e piscam.
  - **Neve:** flocos caem devagar pela tela inteira.
  - **Fogos:** um fogo de artifício estoura acima da capa e cai em chuva cintilante.
  - **Purpurina:** pó fino de brilho explode das bordas e cintila.
- Com "Cor da capa", confete, estrelas e fogos usam várias cores; com cor própria, usam a cor escolhida.
- Fumaça, confete e pétalas agora são pintados por cima (sem somar luz), então ficam com a cor certa em fundo claro.
- Correções da revisão: o fogo de artifício estoura sempre em círculo inteiro, mesmo com pouca quantidade; as pontas das estrelas não são mais cortadas; o brilho que pisca é igual em qualquer celular.

## [1.36.0-color-sheen · Cor da imagem e brilho passando] — 2026-12-12

- **Novo grupo "🎨 Cor da imagem":** Original (sem mudança), Fundo, Capa, Fundo e capa, ou Geral (a imagem inteira, com efeitos e textos). Oito cores prontas, cor própria em #RRGGBB e força ajustável. A cor muda o tom e mantém a luz e a sombra da imagem.
- **Brilho passando na capa (Efeitos extras):** nova opção "Reage ao beat" / "Passa sem reagir".
  - Sem reagir: a luz passa sempre na mesma velocidade.
  - Reagindo: no kick a luz acelera e anda mais rápido, sempre para a frente, sem voltar.
- Correções da revisão: a cor do fundo pega só a foto ou o vídeo (os efeitos por cima ficam originais); os cacos, o reflexo no piso e a capa do player dos Shorts também mudam de cor; a borda mantém a cor escolhida; no modo Geral a luz da camada da frente também muda; o brilho passando aparece na capa do player dos Shorts. A faixa de luz ficou um pouco mais forte que antes (0,22 → 0,30), porque agora é uma faixa só.
- **Shorts:** o cartão do player agora segue a cor da imagem, a grade de filme e as faixas pretas; a camada da frente também fica atrás das faixas.

## [1.35.0-cinema-fx · Efeitos de cinema e looks de cinema] — 2026-12-12

- **Novo grupo "🎬 Efeitos de cinema"** na Capa, logo depois da Câmera de cinema:
  - **Grade de cor de filme:** Azul e laranja, Bleach bypass, Noir, Hora dourada e Noite fria, com força ajustável.
  - **Faixas pretas 2.39:1:** de leve até o cinema inteiro; opção "Abrem no drop" (fecham nos trechos calmos e abrem no drop).
  - **Risco anamórfico no kick:** uma linha longa de luz azulada atravessa a capa a cada batida.
  - **Rampa de velocidade:** a imagem avança rápido no começo de cada trecho e assenta devagar, como numa edição.
- **5 looks novos de cinema** em "Looks prontos": Cinema épico e Trailer (vídeo longo), Noite neon, Filme noir e Shorts de cinema. Usam a câmera, as bordas novas e os efeitos de cinema.
- **Correção:** aplicar um look não desliga mais o vídeo ou a imagem de fundo.
- Correções da revisão:
  - A grade de cor e as faixas pretas foram para o passe final: ficam fixas na tela (não tremem com a câmera) e cobrem cacos e partículas.
  - O risco anamórfico tem kick próprio (reage mesmo com o pulso da capa desligado), passa por baixo dos textos e some quando a capa está escondida.
  - A rampa não dá pulo quando dois trechos estão muito próximos.
- Os textos da Câmera de cinema agora dizem que Aproximação e Cortes começam quando a análise termina.

## [1.34.0-edge-viz · Novos visualizers nas bordas do quadrado] — 2026-12-12

- **Cinco estilos novos** no "Visualizador em volta da capa" (aparecem junto com os antigos):
  - **Barras neon:** barras arredondadas com halo e uma ponta de luz em cada uma.
  - **Fagulhas:** faíscas saem das bordas, mais rápidas e mais longe onde a música está mais alta.
  - **Fita de luz:** uma onda preenchida, mais clara na borda, como uma aurora.
  - **Moldura pulsante:** contornos quadrados saindo da capa sem parar, mais fortes no grave e no kick.
  - **Osciloscópio:** uma linha fina que sobe e desce banda a banda, com um eco.
- **Cor arco-íris:** novo chip "🌈 Arco-íris" nas cores do visualizador; a cor gira em volta do quadrado (também nos estilos circulares).
- Correções da revisão: Fagulhas e Moldura pulsante andam em velocidade fixa (o som muda só alcance, tamanho e brilho), para não saltarem; as fagulhas somem antes do limite da faixa; o campo de cor personalizada some com o arco-íris ligado.
- Técnico: o shader do palco passou de 64 KB e foi dividido em duas partes juntadas em tempo de execução.

## [1.33.0-cinema-camera · Câmera de cinema e tremidas mais fundas] — 2026-12-12

- **Correções da revisão:**
  - O fundo ganha uma margem fixa quando a câmera ou a profundidade da tremida estão ligadas, para a borda espelhada do vídeo de fundo não aparecer.
  - A inclinação 3D chega ao limite de forma suave, sem "grudar" no pico da batida.
  - Aproximação e cortes esperam a análise da música (como a tremida), então a prévia corta nos mesmos pontos do MP4.
  - As partículas saem das bordas da capa inclinada, com a mesma perspectiva.
  - A capa empilhada (aproximação + tremida + respiração) fica dentro do quadro.

- **Câmera de cinema:** novo grupo na Capa, antes do "Movimento aleatório". A câmera mantém a capa como assunto e o fundo, mais longe, anda mais (paralaxe).
  - Aproximação: avança devagar em cada trecho da música e corta de volta na mudança, como numa edição; trechos longos viram mais de um plano, e o lado troca a cada corte.
  - Órbita 3D: gira devagar em volta da capa, com o fundo correndo para o outro lado.
  - Grua: sobe e desce devagar, inclinando para continuar olhando a capa.
  - Drone: voo lento para frente, com curvas e a câmera inclinando na curva.
  - Cortes no beat: um enquadramento novo (mais perto, com ângulo) a cada 1, 2, 4 ou 8 compassos, no 1º tempo analisado; sem análise, a cada 4 s.
  - Ajustes: intensidade, velocidade e profundidade. Soma com o Movimento aleatório e com a Tremida no beat.
- **Tremida no beat:** "Profundidade 3D" vai até 200%. Três estilos novos em 3D:
  - Headbang 3D: a capa acena para frente na batida;
  - Gelatina 3D: balança mole para os lados e para frente até parar;
  - Impacto: pancada que vem com tudo para a câmera e volta, separando fundo e capa.
- Tudo pelo tempo de mídia, pelos trechos e pelos compassos analisados: a prévia e o MP4 fazem o mesmo movimento.
- **Testes:** `CoverCameraTest` (desligada, aproximação com corte na mudança de trecho, cortes que seguram o plano, limites e repetição, salvar). `CoverDepthShakeTest` cobre os estilos novos e o limite de 200%.

## [1.32.0-bg-media · Vídeo ou imagem no fundo] — 2026-12-12

- **Vídeo ou imagem no fundo:** novo grupo na Capa, logo depois de "Fundo".
  - Escolha um vídeo curto ou uma imagem do celular. O vídeo repete em loop desde o começo da música, no ritmo do tempo da música: a prévia e o MP4 mostram o mesmo quadro no mesmo instante.
  - Quando: sempre, só nos drops (entra de uma vez no drop e sai devagar) ou só fora dos drops.
  - Ajustes: cobertura (mistura com o fundo normal), tamanho, enquadrar na horizontal e na vertical, desfoque, brilho, contraste, saturação, velocidade do loop (0,25× a 2×) e espelhar.
  - Os efeitos do fundo também agem sobre ele: movimento, zoom e flash na batida, onda de choque, RGB na batida, distorções, profundidade de campo, vinheta e tremidas de câmera.
  - Vídeo gravado em pé ou deitado aparece na posição certa (rotação do arquivo). Cores em BT.709 ou BT.601, faixa limitada ou cheia, pelo que o arquivo informa.
  - Também aparece atrás do cartão dos Shorts com fundo preto.
- **Exportação:** cada quadro do MP4 espera o quadro exato do vídeo, pelo tempo em microssegundos (sem atraso de um quadro). Se o vídeo não puder ser lido, a exportação para com uma mensagem em vez de sair sem o fundo. O decodificador é liberado no fim da exportação, da miniatura, quando o editor fecha e antes de exportar.
- **Prévia:** nunca espera o vídeo (no máximo 4 ms por quadro); se o celular atrasar, mostra o quadro anterior por um instante. Abrir no meio da música já pula para o ponto certo. Se o sistema tomar o decodificador (app em segundo plano), ele é reaberto sozinho.
- **Desempenho:** o vídeo é convertido na GPU (planos YUV → RGB, com o formato NV12 dos decodificadores enviado direto) só quando chega um quadro novo e só enquanto aparece, com no máximo 1920 px no lado maior. Os níveis de desfoque só são gerados com desfoque ligado; com desfoque alto, o fundo é desfocado numa textura pequena, nunca maior que o quadro. Quando o vídeo cobre tudo, a capa desfocada nem é desfocada. Vídeos em 1080p são os mais leves; 4K funciona, mas pesa mais na prévia.
- **Revisões de determinismo e GLES aplicadas.**
- **Testes:** `CoverBgMediaTest` (posição no loop pelo tempo de mídia e velocidade, quando aparece, tamanhos com rotação, cores YUV, salvar e limites).

## [1.31.0-track-list · Lista de faixas para mixes] — 2026-12-11

- **Lista de faixas · mix:** novo grupo na Capa.
  - Uma faixa por linha com o tempo de início ("0:00 Abertura", "3:25 Segunda", "1:02:10 Final"); aceita separadores como "-", "|" e "—".
  - Mostra um painel parado no canto. A faixa que está tocando fica maior e branca, com uma barra de cor e o andamento dela embaixo; as já tocadas ficam mais apagadas.
  - Quando a faixa muda, a lista rola sozinha e o destaque passa para a próxima; tudo pelo tempo da música.
  - Ajustes: canto, linhas visíveis (3 a 8), tamanho, fundo do painel, afastar da borda e cor de destaque.
  - No vertical o painel pode usar quase toda a largura.
- **Capítulos do YouTube:** o botão "Copiar capítulos para a descrição" copia as linhas no formato do YouTube. O painel avisa quando falta algo:
  - começar em 0:00;
  - pelo menos 3 capítulos;
  - cada um com 10 s ou mais.
- **Convivência:**
  - a lista entra e sai junto com o palco (depois do cartão de abertura);
  - a guia de área segura dos Shorts conhece a lista e pode empurrá-la para fora das faixas;
  - o painel avisa quando a assinatura, o logo ou a etiqueta estão no mesmo canto;
  - a exportação em lote (uma música por vídeo) desliga a lista;
  - os estilos salvos não levam a lista do mix.
- **Desempenho:** a lista só é lida de novo quando o texto muda. O atlas de texto só é redesenhado quando a janela visível muda (no máximo uma vez por faixa), reaproveitando a mesma imagem e a mesma textura.
- **Texto:** acentos e pernas das letras (É, Ã, Ç, g, j) aparecem inteiros; títulos longos terminam em "…".
- **Testes:** `CoverTrackListTest` (leitura das linhas, regras de capítulos, destaque e rolagem pelo tempo de mídia, salvar e limites, painel dentro do quadro).

## [1.30.0-opening-card · Cartão de abertura] — 2026-12-11

- **Cartão de abertura:** novo grupo na Capa.
  - Nos primeiros segundos mostra uma chamada pequena (ex.: "NOVA MÚSICA"), o título, uma linha de cor e o artista. Depois abre para o palco.
  - Estilos:
    - **Cinema:** tela preta que abre do meio para as bordas, com o título saindo do desfoque.
    - **Vidro:** o vídeo escurecido atrás, com o título subindo.
    - **Neon:** o título acende piscando, com brilho na cor de destaque.
  - Ajustes: duração (2 a 8 s), chamada, título e linha de baixo (vazios usam o nome da música e o artista), cor de destaque.
  - Fica parado sobre o quadro final (não treme com a câmera), no mesmo caminho da prévia e do MP4.
  - Funciona no formato deitado e no vertical.
  - Convive com o resto:
    - a entrada do palco, o nome da música e a entrada do player dos Shorts esperam o cartão abrir;
    - o botão Inscreva-se espera o cartão terminar;
    - a exportação em lote usa o título de cada música;
    - os estilos salvos não levam os textos do cartão.
  - A chamada aceita até 40 caracteres.
- **Tempo de mídia:** tudo vem do segundo da música; o piscar do neon também.
- **Testes:** `CoverOpeningTest` (janela de tempo, tudo entra antes de abrir em qualquer duração, textos da música, salvar e limites, layout dentro do quadro).

## [1.29.0-cover-shatter · Capa quebrando no drop] — 2026-12-11

- **Quebrar no drop:** novo ajuste na Capa.
  - Em cada drop analisado a capa trinca, vira cacos de vidro que voam em 3D (giram, viram e chegam perto da câmera) e voltam ao lugar.
  - Controles: quantidade de cacos (18 a 162), força da explosão e duração (0,9 a 2,5 s).
  - Os cacos usam a mesma perspectiva da inclinação 3D da capa, e a luz deles segue a inclinação.
  - Vale só para o formato Quadrado; vinil, CD e fita mantêm o próprio desenho.
  - No drop a capa trinca por cima da capa inteira e só depois se separa. Um drop que chega com os cacos no ar não os puxa de volta.
  - Os cacos recebem o clarão, o mergulho no preto e as entradas/saídas. Os efeitos de tela "sobre a capa" (VHS, CRT, mosaico) não passam para os cacos enquanto eles voam.
  - Enquanto os cacos estão fora, a sombra, o halo, a borda e o reflexo da capa somem junto.
- **Tempo de mídia:** cada caco é calculado no shader a partir do índice, da semente do drop e do tempo desde o drop. A prévia e o MP4 ficam iguais.
- **Render:** novo passe `CoverShatterShader` (triângulos gerados por `gl_VertexID`, VAO vazio), antes das partículas e do POST.
- **Testes:** `CoverShatterTest` (curva de abertura, drop mais recente, trinca antes de abrir, salvar e limites, regras dos shaders).

## [1.28.0-cd-cassette · Capa em CD e em fita cassete] — 2026-12-11

- **Formato da capa:** ganhou **CD** e **Fita cassete**, ao lado de Quadrado e Vinil.
- **CD:**
  - a capa fica impressa no disco inteiro e gira com a música;
  - tem brilho de arco-íris fixo, borda clara, centro de plástico transparente com anel espelhado e furo.
- **Fita cassete:**
  - a capa vira a etiqueta;
  - os dois carretéis giram na janela;
  - a fita passa do carretel da esquerda para o da direita conforme a música avança;
  - tem placa de baixo e parafusos.
- **Controles:** a velocidade e o "Scratch no drop" valem para os dois. Na fita o nome muda para "Rebobinar no drop": os carretéis voltam antes do drop e soltam na batida.
- **Efeitos da capa:** sombra, halo, borda, reflexo, eco, inclinação 3D e shakes seguem o contorno redondo do CD e o retangular da fita.
- **Contorno da fita:**
  - o chão do reflexo e o espectro de chão ficam colados na base da fita;
  - os anéis circulares seguem o retângulo dela em vez de um círculo largo;
  - o nome "Abaixo", a guia de área segura e as partículas usam a altura real da fita.
- **Tempo de mídia:** o giro e a fita vêm do tempo da música e dos drops analisados, então a prévia e o MP4 ficam iguais.
- **Testes:** `CoverVinylTest` ganhou casos para os formatos novos e para a caixa da fita.
- **Redmi:** ainda não testado no aparelho.

## [1.27.0-progress-tags · Barra de progresso nova e etiqueta de BPM/tom] — 2026-12-11

- **Barra de progresso** (aba Capa → Entrada e saída → Barra de progresso), com 5 estilos:
  - **Linha:** a de sempre.
  - **Onda:** a parte tocada ondula e cresce no kick.
  - **Neon:** barra grossa com brilho que pulsa na batida.
  - **Blocos:** 48 blocos acendem um a um, e o atual pisca no ritmo.
  - **Espectro:** a barra é feita das barras do som.
- **Tempo:** com a barra ligada, pode mostrar o tempo passado à esquerda e o total à direita, logo acima dela.
- **Etiqueta de BPM e tom** (aba Capa → "Etiqueta de BPM e tom", desligada por padrão):
  - Uma pílula de vidro escuro num canto, com um ponto que pulsa na batida, por exemplo "128 BPM · Am".
  - Escolha BPM, tom ou os dois.
  - O tom pode aparecer em letras (Am), em Dó Ré Mi (Lá menor) ou em Camelot (8A), o código dos DJs.
  - Também dá para escolher o canto, o tamanho, a distância da borda e a cor.
- **Tom da música:** detectado na análise, a partir das notas da música inteira (perfis de Krumhansl). Quando a música não deixa o tom claro, a etiqueta mostra só o BPM.
- **Análise refeita uma vez:** o cache da análise mudou de versão (v13) para guardar o tom, então cada música é analisada de novo uma vez.
- **Área segura dos Shorts:** a etiqueta entra nos avisos, e "Mover para a área segura" afasta ela da borda.
- **Tempo de mídia:** tudo vem do tempo da música e da análise, então a prévia e o MP4 ficam iguais.
- **Projetos antigos:** abrem com a linha de sempre, sem tempo e sem etiqueta.
- **Testes:**
  - novo `CoverTagsTest` (7 casos), incluindo uma música sintética em Lá menor detectada como Am;
  - `BeatSyncTimelineCodecTest` agora confere o tom.
- **Redmi:** ainda não testado no aparelho.

## [1.26.0-subscribe · Botão "Inscreva-se" animado] — 2026-12-11

- **Botão Inscreva-se** (aba Capa → "Botão Inscreva-se", desligado por padrão):
  - Uma pílula desenhada do zero, sem a marca de nenhuma plataforma.
  - Ela aparece com um pulo, uma seta entra e clica, o botão vira "INSCRITO" com um visto, e o sino ao lado balança. Depois tudo sai suave. Cada aparição dura 4,6 s.
  - **Aparece em:** o segundo da música em que surge.
  - **Repetir:** só uma vez, ou a cada 10 a 300 s.
  - **Tamanho**, **posição horizontal** e **posição vertical**.
  - **Idioma:** Português ("INSCREVA-SE" / "INSCRITO") ou English ("SUBSCRIBE" / "SUBSCRIBED").
  - **Texto do botão** e **texto depois do clique**, até 24 letras cada, para qualquer outro texto.
  - **Sino** e **seta clicando**, cada um com liga/desliga.
  - **Cor do botão.**
- **Onde aparece:** por cima de tudo e parado, sem tremer com os shakes, igual à tela final. Vale para vídeos longos e Shorts.
- **Área segura dos Shorts:** o botão entra nos avisos, e "Mover para a área segura" também tira ele de baixo da legenda.
- **Tempo:** tudo vem do tempo da música, então a prévia e o MP4 ficam iguais.
- **Projetos antigos:** abrem sem o botão.
- **Testes:** novo `CoverSubscribeTest` (10 casos).
- **Redmi:** ainda não testado no aparelho.

## [1.25.0-vinyl · Capa em vinil girando] — 2026-12-11

- **Formato da capa** (aba Capa): **Quadrado** (como antes) ou **Vinil**.
- **Vinil:**
  - A capa vira o selo de um disco que gira com a música.
  - O disco tem sulcos, brilho fixo que não gira com o disco, borda e furo central.
  - Sombra, halo, borda, reflexo, eco, inclinação 3D e shakes valem para o disco.
  - **Velocidade do disco** de 8 a 45 rpm. O padrão é 33 rpm, a velocidade do LP.
  - **Tamanho do selo** de 30% a 70% do disco.
  - **Scratch no drop** (ligado por padrão): antes de cada drop o disco é puxado para trás e solto na batida. Precisa da análise da música.
- **Visualizadores em círculo:** com o vinil, o anel encosta na borda do disco.
- **Tempo:** o ângulo vem só do tempo da música e dos drops analisados, então a prévia e o MP4 ficam iguais.
- **Limites:**
  - Nos templates com cartão de player, o cartão continua quadrado.
  - Os visualizadores retos (barras, onda, espinhos, LED) seguem o contorno quadrado. Com o vinil, os em círculo combinam melhor.
- **Projetos antigos:** abrem iguais, com o formato Quadrado.
- **Testes:** novo `CoverVinylTest` (5 casos).
- **Redmi:** ainda não testado no aparelho.

## [1.24.0-safe-zones · Área segura dos Shorts na Capa] — 2026-12-11

- **Guia de área segura** (aba Capa → "Área segura dos Shorts", só com a prévia vertical):
  - Escolha Shorts, Reels ou TikTok. A prévia mostra em vermelho onde ficam a interface e a legenda do app.
  - O guia é o mesmo do Lyrics Studio, e a escolha vale para os dois.
  - Nunca sai no vídeo.
- **Avisos:** o painel diz o que ficou sob a faixa de cima ou de baixo, por exemplo "Capa sob Título e canal". Os itens conferidos são a capa, o nome da música, a assinatura, o logo e a linha de onda.
- **Mover para a área segura:** um toque leva cada item para a faixa livre, mexendo o mínimo possível.
  - O nome que fica abaixo ou ao lado da capa sobe junto com ela.
  - Quando a capa com o nome não cabe na faixa livre (o Reels tem faixas maiores), aparece **Diminuir até caber**, que reduz a capa e o nome aos poucos.
- **Limites:**
  - A coluna de botões da lateral não entra no aviso: o que fica no centro passa livre por ela.
  - A largura dos textos é estimada no painel, então vale conferir na prévia.
  - Nos templates com cartão de player, o cartão aparece no guia, mas não entra no aviso.
- **Testes:** novo `CoverSafeZonesTest` (6 casos). Os 6 templates de Shorts ficam livres nas 3 plataformas.
- **Redmi:** ainda não testado no aparelho.

## [1.23.0-screen-fx · Transições e efeitos de tela novos] — 2026-12-11

- **Transições novas** (aba Capa → Trechos da música → Transição):
  - **Chicote:** a câmera dá um tranco de lado com rastro de movimento e volta.
  - **Rodopio:** a tela gira e dá zoom com borrão. O zoom é calculado para nunca mostrar a borda.
  - **Virada 3D:** a capa vira em 3D no drop e volta devagar, alternando o lado a cada drop.
  - **Rebobinar VHS:** a fita embola por um instante, com tracking, chuvisco, ondulação e cor vazando.
  - **Choque RGB:** as cores se separam com um soco de zoom.
  - **Estrobo:** quatro clarões rápidos no drop, cada um mais fraco.
- **Efeitos de tela novos** (aba Capa → VHS e tela):
  - VHS: **Fita ondulando** e **Barra de interferência**.
  - Visual: **Profundidade de campo**, em que o fundo longe da capa sai de foco e escurece, e a capa salta para frente.
  - Visual: **Brilho estourado**, **Duotone** e **Retícula** (pontos de impressão).
  - Em 0%, cada efeito desliga.
- **Looks novos:**
  - **Sonho 3D:** profundidade de campo, brilho, Pancada 3D e Virada 3D.
  - **Fita gasta:** ondulação, interferência e Rebobinar VHS.
- **Limite de segurança:** a inclinação 3D da capa tem um teto (yaw 0,90 e pitch 0,60 rad), para a perspectiva nunca virar do avesso, mesmo com shake e virada juntos.
- **Tempo:** tudo vem do tempo da música e dos trechos analisados. A retícula e as linhas usam células fixas do quadro, então a prévia e o MP4 ficam iguais.
- **Projetos antigos:** abrem iguais, com os efeitos novos em 0%.
- **Correções da revisão:**
  - No modo "só nos drops", Chicote, Rodopio e Virada 3D agora alternam o lado de um drop para o outro.
  - A barra de interferência não pula mais a cada 41 s.
  - O rastro do Chicote é um borrão contínuo, sem cópias fantasmas, e tem mais margem de zoom.
- **Limites conhecidos:**
  - A Retícula fica mais suave numa prévia pequena (menos de ~500 px de altura) do que no MP4, para não criar moiré. É o mesmo compromisso das linhas de varredura.
  - Com Profundidade de campo ligada, a separação de cores do fundo também fica desfocada longe da capa.
- **Testes:** novo `CoverScreenFx2Test` (8 casos). O teste de saltos das transições não vale para o Estrobo, que é feito de pulsos secos de propósito.
- **Redmi:** aprovado pelo fundador no APK 1.23.0 (lote dos blocos 20–23).

## [1.22.0-depth-shakes · Shakes com profundidade 3D] — 2026-12-11

- **Shakes novos** (aba Capa → Tremida no beat):
  - **Pancada 3D:** a capa vem para cima da câmera, inclina para frente e volta com mola.
  - **Porta 3D:** a capa gira no eixo como uma porta batendo, alternando os lados.
  - **Paralaxe:** fundo e capa se movem em profundidades diferentes, como uma câmera real.
  - **Terremoto:** tremor pesado e lento, com a capa balançando em 3D.
  - **Dolly zoom:** um empurrão de câmera em que a capa cresce e o fundo recua, sem tremer.
  - **Espiral:** um pequeno giro em espiral que se fecha.
- **Profundidade 3D (controle novo):**
  - Inclina a capa em 3D e separa o fundo e a capa em camadas.
  - Vale também nos shakes antigos: a capa se inclina para o lado do tranco.
  - Em 0% tudo fica plano, como antes.
  - Ao escolher um estilo 3D, a profundidade começa em 60%.
- **Tempo:** tudo é calculado a partir dos golpes analisados e do tempo da música, então a prévia e o MP4 ficam iguais.
- **Visualizadores do 1.21.0** (correção feita depois da revisão):
  - Espinhos e LED não são mais cortados no kick forte.
  - A frente das Ondas sonoras não some mais no meio do caminho.
  - As linhas finas não ficam mais finas que um pixel na prévia.
  - Os visualizadores em círculo acompanham a inclinação 3D da capa.
- **Projetos antigos:** abrem iguais, com a profundidade em 0%.
- **Testes:** novo `CoverDepthShakeTest` (5 casos).
- **Redmi:** aprovado pelo fundador no APK 1.23.0 (lote dos blocos 20–23).

## [1.21.0-cover-rings · 6 visualizadores novos em volta da capa] — 2026-12-11

- **Visualizadores novos que seguem a borda da capa** (aba Capa → Partículas e anel):
  - **Espinhos:** agulhas finas com a ponta acesa.
  - **LED:** um medidor de blocos acesos, mais quente no topo.
  - **Onda dupla:** duas linhas em contrafase, com uma fita de luz entre elas.
- **Visualizadores novos em círculo**, em volta de um círculo que envolve a capa:
  - **Círculo de barras:** espectro em círculo, espelhado dos dois lados.
  - **Órbita:** dois anéis de pontos girando em sentidos opostos. Cada ponto tem o tamanho da sua faixa.
  - **Ondas sonoras:** círculos saindo da capa, dobrados pelo espectro, com uma frente acesa em cada kick.
- **Ajustes novos:**
  - **Espessura:** vale para todos os estilos, inclusive os antigos.
  - **Giro:** só nos estilos em círculo, nos dois sentidos. Nas Ondas sonoras ele vira "Velocidade das ondas".
- **Tempo:** o giro segue só o tempo da música, então a prévia e o MP4 ficam iguais.
- **Projetos antigos:** os estilos antigos ficam iguais, porque a espessura padrão é 50%.
- **Testes:** novo `CoverRingsTest` (4 casos). Render no PC dos 6 estilos, sem erros de GL.
- **Redmi:** aprovado pelo fundador no APK 1.23.0 (lote dos blocos 20–23).

## [1.20.0-cover-size · Mais liberdade no tamanho da capa] — 2026-12-11

- **Tamanho da capa:**
  - A faixa vai de 12% a 125% da altura da tela. Antes ia de 35% a 100%.
  - O valor aparece em "% da altura".
- **Largura máxima (novo):** é o quanto da largura da tela a capa pode ocupar, de 40% a 100%.
  - Antes era fixo em 80%, e por isso a capa travava cedo nos Shorts.
  - Agora a capa pode ocupar quase toda a largura em 9:16.
- **Atalhos:** Mini, Pequena, Média, Grande, Enorme e Tela toda. Os controles deslizantes continuam valendo para o ajuste fino.
- **Cartão do player nos Shorts:** pode ficar bem menor, até 40% do tamanho encaixado. Antes o mínimo era 70%. O máximo continua 130%.
- **Looks:** aplicar um look não mexe mais no tamanho, na posição, na visibilidade da capa nem no tipo de fundo.
- **Projetos antigos:** abrem iguais, com a largura máxima em 80%.
- **Testes:** novo `CoverSizeTest` (5 casos).
- **Redmi:** aprovado pelo fundador no APK 1.23.0 (lote dos blocos 20–23).

## [1.19.0-templates-2 · Templates 2.0 — 6 templates novos, longos e Shorts] — 2026-12-11

- **Templates novos para vídeos longos** (aba Criar → Vídeos longos):
  - **Neon Lateral:** capa à esquerda, nome grande ao lado, linha de onda embaixo e piso neon na cor da capa.
  - **Horizonte:** sem capa. Nome grande sobre o horizonte, com aurora, grade, poeira e linha de onda.
  - **Contorno Líquido:** capa sobre ela mesma desfocada, com contorno líquido, raios de luz, bokeh e logo do canal.
- **Templates novos para Shorts** (aba Criar → Shorts):
  - **Pôster neon:** capa no alto, nome embaixo, linha de onda e piso neon.
  - **Aurora de vidro:** o player de vidro sobre uma aurora, com contorno líquido e bokeh.
  - **Horizonte:** sem capa. Nome grande no meio, linha de onda, aurora e grade.
- **Mecânicas novas.** Todas ficam editáveis em qualquer template de capa:
  - **Capa:**
    - "Mostrar a capa" liga e desliga a capa.
    - "Posição horizontal" e "Posição vertical" movem a capa. Ela nunca sai da tela.
  - **Fundo:** três tipos, que são capa desfocada, preto ou cor profunda. A cor profunda é um gradiente escuro na cor dos Efeitos 2.0.
  - **Nome da música:** quatro lugares, que são no canto, no centro, ao lado da capa ou embaixo da capa. O texto se alinha sozinho e nunca sai da tela.
  - **Linha de onda** (Efeitos 2.0): o espectro vira duas linhas espelhadas que se cruzam, com graves no meio. A altura, a largura e a força das ondas são ajustáveis.
- **Projetos antigos:** abrem iguais, com a capa visível no centro, o fundo desfocado, o nome no canto e a linha de onda desligada.
- **Testes:** novo `CoverTemplates2Test` (7 casos). Render no PC dos templates em 16:9 e 9:16, sem erros de GL.
- **Redmi:** ainda não testado no aparelho.

## [1.18.0-effects-2 · Efeitos 2.0 — fundo, capa e frente, também nos Shorts] — 2026-12-11

- Novo grupo **"✦ Efeitos 2.0 · fundo, capa e frente"** na aba Capa. Cada efeito tem um controle próprio e em 0% fica desligado.
  - **Fundo:**
    - **Grade neon:** piso e teto em perspectiva, correndo para a câmera, com brilho no horizonte. Pulsa no kick.
    - **Poeira flutuante:** pontos de luz subindo devagar, em três profundidades. O tamanho é ajustável.
    - **Aurora:** duas faixas de luz suaves fluindo no alto da tela.
  - **Capa:**
    - **Contorno líquido:** uma linha fina em volta da capa, com ondas suaves que crescem com o grave e o kick. O tamanho das ondas é ajustável.
    - Nos Shorts, o contorno fica em volta da capa do player, nos 3 estilos.
  - **Frente:**
    - **Raios de luz:** feixes vindos do alto, por cima de tudo.
    - **Bokeh:** luzes grandes desfocadas passando na frente da câmera.
  - **Ajustes em comum:** cor (cor da capa, branco ou cor escolhida), velocidade e reação ao som.
- **Efeitos nos Shorts com fundo preto:**
  - Os efeitos de fundo agora aparecem sobre o preto, e a capa desfocada continua escondida.
  - A poeira antiga, a luz vazada, o grão, o logo do canal e o VHS também passam a aparecer.
  - As partículas do kick também aparecem, atrás do cartão.
  - Se nada disso estiver ligado, o fundo continua só preto, sem custo a mais. É o caso dos 3 templates Shorts como vêm.
- **Tempo e reação:** tudo segue o tempo da música e a análise do áudio, então a prévia e o MP4 ficam iguais.
- **Projetos e looks:** projetos antigos abrem com os efeitos novos desligados. Um look troca esses efeitos como troca os antigos.
- **Testes:** novo `CoverExtrasTest` (6 casos). Render no PC em 16:9 e 9:16, com o cartão de vidro, sem erros de GL.
- **Redmi:** ainda não testado no aparelho.

## [1.17.0-create-categories · Criar por categoria] — 2026-12-11

- A aba **Criar** agora separa os templates em três categorias, escolhidas por botões no topo:
  - **Vídeos longos** (YouTube, 16:9): Capa em Destaque e Vitrine Eterna.
  - **Shorts** (9:16): Prévia 30s, Player de vidro e Cápsula de ondas.
  - **Spectrum**: "Spectrum em branco", "Começar por uma música" e os templates de visualizador.
- Cada botão mostra quantos templates a categoria tem. A escolha continua igual ao girar a tela. A tela abre em Vídeos longos.
- O cartão **Lyrics** continua no topo. Nenhum template ou botão saiu da aba.
- Teste JVM em `MainScreensLogicTest`: cada template da galeria está em exatamente uma categoria.
- Redmi: ainda não testado no aparelho.

## [1.16.2-sharp-shorts · Shorts — capa e nomes nítidos na prévia] — 2026-12-11

- **Correção:** na prévia do app, a capa e os nomes dos templates Shorts saíam desfocados. O MP4 já saía nítido, como o fundador confirmou.
  - Antes, o cartão do player era desenhado na imagem reduzida da prévia (80% no Equilibrado, 65% e depois metade no ECO) e passava de novo pelo passe da câmera antes de ser ampliado para a tela.
  - Agora o cartão é desenhado depois do passe da câmera, direto no quadro.
  - Com o player ligado, a prévia desenha o quadro no tamanho da tela. O palco pesado embaixo continua seguindo a qualidade escolhida.
  - O cartão continua acompanhando o tremor, o giro e o zoom da câmera. O shader refaz a mesma conta do passe da câmera, então nada é reamostrado.
  - O borrão de movimento e a separação RGB da câmera não passam mais pelo cartão.
  - O palco embaixo do cartão continua no tamanho de antes na prévia: a escala e o limite da qualidade em uso, incluindo a redução automática quando o aparelho fica lento. Só o cartão ganha a resolução da tela.
  - As faixas pretas do Cinema Engine continuam cobrindo o cartão. O tom filmic, o flare e o quadro de impacto do passe da câmera não passam mais por ele.
- Teste JVM em `CoverPlayerTest` (ordem dos passes e mapeamento igual ao da câmera). Render no PC: 9:16 com e sem câmera, sem erros de GL.
- Redmi: aprovado pelo fundador até 1.16.1. Esta correção ainda não foi testada no aparelho.

## [1.16.1-preview-bars · Shorts — Prévia 30s sem barras] — 2026-12-11

- Novo botão **"Barras da música"** no grupo Player · Shorts. Aparece só no estilo Prévia 30s e vem ligado.
  - Desligado, as barras da forma de onda somem e fica só o quadro enchendo com o progresso.
  - A borda ondulada do quadro continua.
  - A linha de agulhas entre o "30" e o botão de parar continua; ela sai com "Botões, progresso e tempo".
- O efeito só passa a valer no shader (`uBars`). Projetos antigos e os looks mantêm as barras.
- Teste JVM em `CoverPlayerTest`. Render no PC com e sem barras, em 16:9 e 9:16.
- Redmi: aprovado pelo fundador até 1.16.0. Este ajuste ainda não foi testado no aparelho.

## [1.16.0-audio-808 · Analisador 3.3 — kick separado do 808, prévia = MP4 na reação] — 2026-12-11

- **Kick separado do 808 (Analisador 3.3):** quando o grave continua soando e não há o "clique" do batedor (2,5–6 kHz), o golpe é uma nota de 808, não um kick. Ele fica com metade da força, então a tremida, o pulso e as partículas reagem mais ao kick de verdade.
  - Só vale em músicas em que os kicks normalmente têm clique (mediana da subida ≥ 6 dB). Numa música toda feita de 808 nada muda.
  - Medido nas 4 músicas de estudo (phonk slowed):
    - os kicks com clique sobem de 8 a 17 dB (mediana);
    - os golpes tonais sobem de 0 a 2 dB, na maioria 0,1 a 0,5 s depois de um kick;
    - a regra enfraqueceu 14 a 27% dos golpes em 3 músicas e não mexeu na quarta (hardtekk);
    - nenhum golpe foi apagado.
  - A regra só enfraquece: um golpe tonal fraco fica no piso da força e nunca é apagado. Um kick com um 808 começando em cima mantém o clique que tinha.
  - A análise das músicas já analisadas é refeita (cache `beatsync-v12`). Por isso, a próxima exportação de um projeto antigo pode reagir um pouco diferente de um MP4 exportado antes.
  - O valor antigo do botão nos projetos salvos é ignorado ao abrir.
- **Prévia = MP4 na reação:** o MP4 sempre usou a análise da música, mas a prévia trocava para o analisador ao vivo quando o "Kick independente (PCM)" estava desligado. Com isso, a prévia reagia diferente do vídeo.
  - Agora a prévia usa a análise sempre que ela está pronta.
  - O botão saiu do editor, porque nunca mudou o MP4. Também saíram os 5 avisos "Ligue o Beat Sync" da aba Capa.
  - Enquanto a análise não fica pronta, a prévia continua no analisador ao vivo.
- Testes: `Kick808Test`, 2 casos. Usam música sintética com um chiado de fundo, como numa mixagem real, e as notas 808 passam pelas regras 1 a 5.
- Teste no Redmi: pendente. Vale ouvir se o kick e o 808 ficaram com a reação certa.

## [1.15.0-lyrics-translation · Letra — linha de tradução] — 2026-12-11

- **Tradução** como uma segunda linha menor em cada frase, desligada por padrão. Fica no grupo novo "Tradução" do Estúdio de Letra (vale também na letra em cima da Capa):
  - liga e desliga;
  - em cima ou embaixo da frase;
  - tamanho, distância da frase, opacidade e cor.
- **Três jeitos de pôr a tradução:**
  - campo "Tradução" em cada frase, em Editar frases;
  - colar tudo de uma vez: uma linha por frase, na ordem; as linhas vazias são puladas;
  - importar um .lrc com duas linhas no mesmo tempo: a segunda vira a tradução da primeira, e a frase termina na próxima frase, não na tradução.
- **Exportação:** o .lrc salvo leva a tradução do mesmo jeito, e o app lê de volta. O .srt e o .ass continuam com uma língua só: o importador de .srt junta linhas quebradas, então uma segunda linha voltaria colada na frase.
- A tradução anda com a frase (tamanho, giro, tremida no beat) e entra e sai junto com ela. Ela não tem animação letra por letra, para dar para ler. Ganha caixa de fundo quando a frase tem caixa. Tudo sai do tempo da música, então prévia = MP4.
- Projetos antigos abrem com a tradução desligada.
- Revisão:
  - as letras da tradução entram no atlas por último e só quando ela está ligada (uma tradução em japonês não tira mais letras da frase);
  - .lrc com 3 linhas no mesmo tempo (original, romanização, tradução) ou com uma linha vazia no mesmo tempo não espreme mais a frase;
  - o .lrc salvo arredonda o tempo sem perder um segundo (12,996 s vira 00:13.00), então duas frases não se fundem na volta;
  - "Dividir linhas longas" deixa a tradução só na primeira metade;
  - a tradução entra no mesmo tempo da frase, inclusive na máquina de escrever.
- Código: `LyricTranslation` e `LyricLine.translation` em `Lyrics.kt` (JSON, limpeza, colar, LRC); `LyricsMotion.translation`; letras da tradução no atlas do `LyricsRenderer`; painel em `LyricsStudioPanel` e `LyricsLineEditor`. Testes: `LyricsTranslationTest`, 8 casos.
- Teste no Redmi: pendente.

## [1.14.0-end-screen · Capa — tela final do YouTube] — 2026-12-11

- **Tela final** nos últimos segundos da música, desligada por padrão. Fica no grupo novo "Tela final · YouTube" da aba Capa:
  - liga e desliga;
  - duração de 5 a 20 s (20 s é o limite da tela final do YouTube);
  - 3 arranjos: 2 vídeos + inscrever, 1 vídeo + inscrever, só inscrever;
  - texto principal e texto menor editáveis;
  - molduras-guia dos vídeos e do círculo de inscrição (liga e desliga);
  - escurecer o fundo (0–100%);
  - cor das molduras.
- **Parada por cima de tudo:** é a última coisa desenhada, depois da câmera, da letra, das camadas do Studio e da composição final (tremida, lente e grão). Não treme com o kick, então os elementos do YouTube Studio encaixam nas molduras.
- **Entrada em sequência:** primeiro os textos e o escurecimento, depois cada vídeo e a inscrição. Um anel pulsa em volta da inscrição. Tudo sai do tempo da música, então prévia = MP4.
- Em 9:16 e 1:1 os elementos ficam empilhados. O painel avisa que o YouTube só aceita tela final em vídeos normais, não em Shorts.
- Só aparece quando a música tem pelo menos a duração escolhida + 5 s. A thumbnail automática nunca mostra a tela final. Os looks não removem a tela final.
- Projetos antigos abrem sem tela final.
- Revisões: o passe saiu de antes das camadas do Studio para depois da composição final; cria o próprio VAO se o palco não rodou; texto principal vazio fica vazio (não "Sem título"); o atlas de texto é solto enquanto a tela final não está na tela.
- Código: `CoverEndScreen.kt` (matemática pura + shader), uma passagem em `EternoGpuPreview.drawCoverEndScreen`, os campos `end*` em `CoverStageControls` (com JSON). Testes: `CoverEndScreenTest`, 6 casos.
- Teste no Redmi: pendente.

## [1.13.0-shorts-player · Shorts — 3 templates de player de música] — 2026-12-11

- **Três templates novos na galeria, estudados nos 5 vídeos de referência do fundador e redesenhados no estilo do Eterno:**
  - **Shorts · Prévia 30s:**
    - fundo preto, capa pequena, nome e artista;
    - anel "30" com o progresso correndo em volta, botão de parar que pulsa no kick, e uma linha com agulhas de espectro;
    - embaixo, a forma de onda **real** da música (intensidade analisada) passa por uma janela que se enche com o progresso, com borda de tinta ondulada.
  - **Shorts · Player de vidro:**
    - cartão de vidro fosco sobre a capa em cinza, girando (redemoinho), com poeira;
    - capa, nome, artista, barra de progresso, tempo decorrido e restante;
    - a assinatura do canal entre dois osciloscópios;
    - nos kicks, glitch com faixas deslizando e RGB separado.
  - **Shorts · Cápsula de ondas:**
    - pílula com contorno neon (ciano para azul, com uma luz correndo) e uma fita de 26 linhas de seda ondulando com o grave;
    - capa redonda girando como disco;
    - botões aleatório, voltar, pausar, avançar e repetir;
    - abertura animada: uma bolinha cai, vira círculo e estica até virar a pílula.
- **Controles "Player · Shorts"** na aba da Capa:
  - estilo (ou desligado);
  - fundo preto ou capa desfocada;
  - botões, progresso e tempo (liga e desliga);
  - abrir e fechar animado;
  - tamanho, altura na tela e movimento das ondas;
  - glitch no kick (vidro);
  - cor de destaque.
- **No 9:16** os players usam um arranjo compacto (Prévia 30s com capa maior).
- **Herdado da Capa:** o player funciona com os looks prontos, que nunca removem o player, com o kit do canal, a tremida, os efeitos de tela, a letra por cima e a exportação.
- **Render:** um passe novo (`CoverPlayerShader`) entra depois do fundo da Capa e antes do POST, por isso a câmera e os efeitos carregam o player.
  - Com o fundo preto, o passe da Capa nem roda.
  - Sem derivadas no shader.
  - Os textos ficam num atlas (`CoverPlayerText`): título, artista, assinatura e os números 0–9, ":" e "-" para os relógios.
  - Tudo vem do tempo de mídia: prévia = MP4.
- **Depois dos revisores (nada bloqueante):**
  - o vidro calcula o fosco uma vez por pixel, também no glitch;
  - a fita da Cápsula gira as linhas por multiplicação e só roda o laço onde há fita;
  - o brilho do contorno só é calculado perto dele;
  - bordas e textos corretos no modo Econômico;
  - o atlas de texto é liberado ao desligar o player;
  - com o fundo preto, as partículas e o desfoque (que ficariam escondidos) não rodam.
- **Nada de marca de terceiros:** sem logos de apps de música. O texto de marca é a assinatura do canal.
- **Conferido no PC:** o shader foi renderizado em WebGL2 (mesmo GLSL ES 3.00) em 16:9 e 9:16, com glitch e abertura. Ainda falta o Redmi.
- **Testes novos em `CoverPlayerTest` (9 casos):**
  - fita (pico por janela, sem análise, função pura do tempo);
  - encaixe em 16:9, 9:16 e 1:1;
  - abrir e fechar;
  - relógio e progresso;
  - salvar e abrir; projeto antigo fica sem player;
  - looks mantêm o player; templates;
  - contrato shader e renderizador.

## [1.12.1-preview-clock · Prévia segue a música sem a análise PCM] — 2026-12-11

- **Correção:** com o "Kick independente (PCM)" desligado, ou enquanto a música ainda é analisada, a prévia andava por um relógio próprio (soma do tempo entre quadros). Ela não seguia o player: pausar, pular ou mudar a velocidade deixava letra, transições e textos fora do tempo.
  - Agora a prévia usa a posição do player (mesma âncora suavizada, avanço de tela e ajuste de atraso do caminho com PCM) mesmo sem análise.
  - O relógio solto só fica para o editor sem música, para a animação parada não congelar.
- **Exportação sem PCM:** o tempo dos shaders (`engine.time`) também seguia o relógio solto e dependia da velocidade do render. Agora segue o tempo do quadro exportado: prévia = MP4 também sem análise.
- `PlaybackClock` (puro) junta a conta do relógio usada pelos dois caminhos.
  - Sem alocação por quadro (sentinela `NO_TIME` em vez de `Long?`). `hasMedia` é gravado depois da âncora, para não piscar no tempo 0 na primeira música.
- **Mudança visível:** sem PCM, com a música pausada, a prévia agora fica parada (como já ficava com PCM), porque o MP4 naquele ponto também é um quadro parado.
- Testes novos em `PreviewClockTest` (7 casos): pausa, avanço + lead, velocidade, limite de extrapolação, prioridade análise → pedido → player, sem música, e o renderizador sem relógio solto.

## [1.12.0-cover-lyrics · Capa · YouTube — letra em cima da capa] — 2026-12-11

- **A letra da música agora pode aparecer nos vídeos da Capa · YouTube.**
  - Antes ela só existia nos projetos Lyrics, porque o renderizador só desenhava letra na cena LYRICS.
- **Editor:** a aba Personalizar da Capa ganha a escolha "Capa e efeitos | Letra".
  - "Letra" abre o próprio painel do Lyrics Studio ("Letra na capa"): colar ou importar a letra, marcar o tempo, linha do tempo de blocos, estilos, animações, efeitos e ritmo da letra.
  - Fica sem a aba Fundo, porque o fundo é a capa, e sem o grupo de ritmo do fundo.
  - "Mostrar a letra no vídeo" liga e desliga. A primeira letra colada já liga sozinha.
  - A letra sincronizada de outra versão do projeto com a mesma música pode ser reaproveitada (cache por música do L2.3).
- **Render:**
  - `LyricsRenderer.drawOverlay` desenha só o texto, sem fundo, partículas ou logo.
  - O texto vai para o mesmo alvo da cena, logo depois da Capa e antes das camadas do Studio e da composição final.
  - A tremida interna da Capa (POST) não mexe na letra. Os efeitos da composição final, se ligados, pegam a letra junto, como pegam a capa: sacudida não clássica, bloom, grão e lente.
  - Também funciona com a camada de fundo oculta.
  - As linhas de TV (efeito "Linhas de TV") agora contam pela altura real do alvo: a prévia em meia resolução e o MP4 nativo mostram o mesmo número de linhas, o que conserta também a cena Lyrics.
  - "Experimentar" na letra da Capa só mexe na letra: sair do editor da letra descarta o teste, e "Aplicar" nunca desfaz mudanças da capa.
  - Mesmo tempo de mídia: prévia = MP4.
- A thumbnail (1.11.0) não leva a letra.
- Projetos antigos não mudam: a letra começa desligada.
- Testes novos em `CoverLyricsTest` (4 casos):
  - quando aparece;
  - liga na primeira colagem e respeita quem desligou;
  - salvar e abrir o projeto;
  - o overlay entra depois da cena, sem trocar de framebuffer, e a thumbnail não leva letra.

## [1.11.0-cover-thumbnail · Capa · YouTube — thumbnail automática do vídeo] — 2026-12-08

- **Thumbnail do YouTube** (tela de exportação, só na cena Capa · YouTube):
  - Gera um JPEG de 1280×720 com até 2 MB, o limite do YouTube. A qualidade desce de 93 até 70 só se for preciso.
  - **O quadro:** é a própria cena, desenhada fora da tela (EGL pbuffer) pelo mesmo `EternoGpuRenderer` do MP4, num tempo de mídia fixo.
  - **Momento "No drop":** o kick mais forte nos 4 s depois do drop (a mesma busca do "Só o drop"), 45 ms depois do golpe, quando o pulso e o brilho estão no auge.
    - Sem drop, usa o kick mais forte do meio da música; sem kicks, o quadro mais intenso.
    - Nunca cai na entrada nem na saída.
  - **Momento "Onde parei":** usa o ponto atual do player.
  - **Uma foto parada:** sem tremida, sem flash de transição e sem fade de entrada e saída.
- **Título grande:**
  - Mostra o nome da música (ou o nome do arquivo) em maiúsculas, em até 2 linhas equilibradas, e o artista menor.
  - Posição: esquerda, embaixo ou centro.
  - Fontes já incluídas no app (OFL): Anton, Montserrat Black e Bebas Neue.
  - Contorno preto, brilho e artista na cor de destaque tirada da própria imagem, e uma sombra suave atrás para ler em qualquer capa.
  - Com o título ligado, o nome pequeno da cena sai da thumbnail para não aparecer duas vezes.
- O arquivo é salvo onde o usuário escolher. Um diálogo mostra a imagem e tem o botão Compartilhar.
- Testes novos em `CoverThumbnailTest` (7 casos):
  - momento no drop, sem drop e sem kicks;
  - nunca na entrada ou saída;
  - divisão do título;
  - cor de destaque;
  - qualidades do JPEG.

## [1.10.0-text-position · Capa · YouTube — posição livre dos textos e do logo] — 2026-12-08

- Grupos "Nome da música", "12 Assinatura" e "13 Logo do canal" ganham dois controles: **Posição horizontal (← →)** e **Posição vertical (↓ ↑)**.
  - Cada slider só anda para longe do canto escolhido: 0% é o canto, 100% é o outro lado do quadro (com o sinal da direção, ← − e → +).
  - Trocar de canto começa de novo a partir desse canto.
  - Tocar no valor permite digitar; o ↺ e "Voltar ao canto" restauram o canto.
- O retângulo fica sempre inteiro dentro do quadro (`CoverStageMath.textRect` com `moveX` e `moveY`). O tamanho não muda.
  - Guarda da borda a mesma folga do canto, até 3,5% (`SAFE_EDGE`), para o zoom da câmera e a borda CRT não cortarem letras.
  - O logo ganha folga extra para o pulso, a flutuação e o balanço.
- O aviso de logo sobre a assinatura agora considera a posição, não só o canto.
- Projetos antigos ficam no canto. Os looks prontos preservam a posição (é identidade do canal), e o kit do canal salva a posição.
- Testes novos em `CoverTextPositionTest` (10 casos):
  - 0% igual ao de antes;
  - deslocamento sem mudar o tamanho;
  - borda de segurança;
  - folga do logo;
  - um eixo não mexe no outro;
  - direção dos sliders;
  - valores inválidos são corrigidos;
  - JSON;
  - looks;
  - rótulos.

## [1.9.0-audio-direct · Analisador 3.2 — som direto, fiel ao áudio como no Avee] — 2026-12-08

- **Por que o Avee parecia mais fiel:**
  - Lá, cada efeito lê a energia da banda quadro a quadro.
  - Aqui, os efeitos contínuos só reagiam aos kicks que passavam no limiar. Cada um tinha uma queda fixa de 170 ms, e os golpes que a análise não detectava sumiam.
- **Sinal direto** (`AudioPunch.kt`):
  - Quatro bandas: Kick 40–120 Hz, Grave 30–250 Hz, Médio 250 Hz–2,5 kHz e Tudo.
  - Filtradas no tempo (biquads RBJ) à taxa da amostra, com envelope de pico de ataque instantâneo, sem a janela da FFT borrando o ataque.
  - Cada quadro guarda o pico dentro de ±meio hop do seu centro, em 8 bits lineares, normalizado ao p99,5 da própria música.
  - Custo: cerca de 8% da análise.
- **Leitura** (`PunchSignal`):
  - Mistura o nível da banda (como uma barra de espectro) com o golpe: a subida sobre os 2–5 quadros anteriores, que ignora o tremido do 808.
  - Depois vem um pico seguro com soltura escolhida.
  - A borda de subida é interpolada entre quadros.
  - É função pura do tempo de mídia. Prévia = MP4.
- **Capa:** "O que a imagem segue" no grupo 03, com três modos:
  - **Som direto** é o padrão em projetos novos.
  - **Kicks detectados** é o modo antigo; projetos salvos antes desta versão continuam nele.
  - **Misto**.
  - Ajustes: banda, golpe × nível, soltura e ganho.
  - O sinal move pulso, cor no beat, golpe de tela, brilho, textos, logo e o anel. Tremida e partículas seguem nos kicks detectados, que dão um instante exato por golpe.
- **Avanço de exibição** (só na prévia, tocando):
  - 2 × o intervalo medido entre quadros, limitado a 8–50 ms.
  - Compensa o tempo que o quadro leva até aparecer na tela. Visual atrasado incomoda mais que adiantado (ITU-R BT.1359).
  - A exportação não usa.
- Cache da análise: formato v5, pasta `beatsync-v11` (as músicas são reanalisadas uma vez).
- Testes novos (`AudioPunchTest`, 12 casos):
  - pico do kick dentro de um quadro do ataque;
  - tom grave fora da banda média;
  - golpe cai entre kicks sobre um 808 segurado;
  - determinismo e soltura monotônica;
  - fallback sem sinal;
  - JSON antigo segue em kicks detectados;
  - avanço limitado.
  - O codec agora cobre o sinal direto.

## [1.8.0-cover-logo · Capa · YouTube — looks prontos, kit do canal e logo animado] — 2026-12-08

- **Looks prontos** (grupo "★" no topo do painel):
  - Seis looks: Phonk Drift, VHS 90, Neon Club, Lo-fi calmo, Brasa e Tempestade.
  - Um toque troca todos os efeitos: beat, tremida, VHS, cor, trechos, partículas e anel.
  - A capa, o fundo (geometria) e a identidade do canal ficam como estavam: textos, assinatura, logo, entrada e saída (`CoverLooks.merge`).
- **Kit do canal:**
  - "Salvar como kit" guarda os efeitos, a assinatura, os textos, o logo e a imagem do logo.
  - Todo projeto novo da Capa (Destaque ou Vitrine) já começa com o kit, cada um na própria geometria.
  - Também dá para "Aplicar kit" num projeto aberto ou "Apagar kit".
- **Logo do canal** (grupo novo "13"):
  - Usa a mesma imagem de logo das outras cenas.
  - Ajustes: canto, tamanho, distância e opacidade.
  - Animações: parado, pulsar no kick, flutuar, balançar, brilho no kick e glitch no kick. Todas saem do tempo de mídia e do kick analisado.
  - Fica no próprio passe da cena (unidade 2, `uLogoRect`, `uLogoFx`). O halo é uma cópia borrada e ampliada do próprio logo.
  - Um aviso aparece quando o logo e a assinatura estão no mesmo canto.
- Tudo vem desligado. Projetos antigos não mudam.
- Testes novos em `CoverLooksTest`:
  - looks preservam a geometria e a identidade;
  - o kit veste um projeto novo;
  - movimento do logo;
  - JSON.

## [1.7.0-cover-particles · Capa · YouTube — partículas no kick e visualizador em volta da capa] — 2026-12-08

- **Partículas** (grupo novo "07 Partículas e anel"):
  - Cinco estilos: faíscas, brasas, fumaça, chuva neon e raios.
  - Saem das bordas da capa a cada kick analisado; a chuva cai pela tela toda. Os raios só aparecem nos kicks mais fortes.
  - Kick mais forte solta mais partículas.
  - Ajustes: quantidade, tamanho, velocidade e cor (da capa, branco ou escolhida).
  - Sem estado entre quadros: cada partícula é calculada no vertex shader pela idade, força e semente do kick (como o Particle System 2.0). Prévia = MP4.
  - O passe instanciado (até 288 instâncias) desenha antes do POST, então a tremida da câmera leva as partículas junto.
  - Nos trechos calmos, a quantidade segue o nível do trecho.
- **Visualizador em volta da capa:**
  - Quatro estilos: barras, onda, contorno e pontos.
  - O espectro fica espelhado em volta do quadrado, com o grave embaixo.
  - Ajustes: altura, distância da capa e cor.
  - Fica no próprio passe da cena (`uRing`, `uRingColor`). O espectro é lido com `textureLod`, fora do controle uniforme.
  - Nos trechos calmos o visualizador fica mais fraco, mas não some.
- Tudo vem desligado. Projetos antigos não mudam.
- Testes novos em `CoverParticlesTest`: filtro de kicks por estilo (vida, força mínima, limite de 6), modos de cor, JSON e projetos antigos.

## [1.6.0-cover-sections · Capa · YouTube — visual por trecho da música e transições] — 2026-12-08

- **Trechos da música** (grupo novo "06"):
  - O app acha sozinho os trechos calmos e os pesados (drops) da faixa inteira.
  - **"Efeitos no trecho calmo":** nos trechos calmos, a tremida, a reação ao beat, a vinheta, a cor e o VHS ficam numa fração (30% por padrão).
  - No drop, os efeitos voltam inteiros em 120 ms. Ao sair do drop, acalmam em 1,2 s.
- **Transições:**
  - Estilos: clarão, piscar no preto, zoom borrado e glitch. Força ajustável.
  - Momento: só nos drops ou em toda troca de trecho.
  - Como a análise é offline, a transição começa um pouco antes do drop e bate exatamente nele.
  - O nome da música fica legível por cima.
- **Como os trechos são achados** (`SectionMap.from`, uma vez por análise, cache em `BeatSyncBridge.sections()`):
  - Média móvel de 1,5 s da intensidade.
  - Histerese em 40%/62% da faixa da própria música (entre os percentis 10 e 90).
  - Trechos menores que 6 s são absorvidos pelos vizinhos.
  - Cada fronteira vai para a subida (ou queda) mais forte em ±1,5 s e depois para o tempo da grade mais próximo (até 250 ms).
  - Música sem contraste não tem trechos.
- **Nas 4 faixas do fundador, a detecção coincidiu com o perfil de energia:**
  - CALABRIA: 4 drops (12, 51, 115 e 151 s).
  - CHOD: 3 drops (32, 143 e 168 s).
  - MONTAGEM: 3 drops (16, 90 e 115 s).
  - ZANY: 2 drops (13 e 54 s).
- Shader: um uniform novo, `uTransition` (clarão e escurecido). O zoom e o glitch usam o POST e os uniforms do VHS.
- Tudo vem desligado. Templates e projetos antigos não mudam.
- Testes novos em `CoverSectionsTest`:
  - drops na batida, com piscadas curtas ignoradas;
  - drop imediato e saída suave a 60 fps;
  - música sem contraste;
  - transições só nas fronteiras escolhidas;
  - fração do trecho calmo;
  - JSON.
- **Não testado no Redmi.**

## [1.5.0-cover-fx · Capa · YouTube — VHS, efeitos de tela, vinheta e cor no beat] — 2026-12-08

- Nos dois templates de capa:
  - **Vinheta e cor no beat** (grupo novo "05"):
    - **Vinheta no beat (só no fundo):** fecha só enquanto a batida está forte, ou seja, quando há uma sequência de kicks e o trecho está alto. Sobe aos poucos e sai devagar quando a batida some, sem corte. A suavidade da saída vai de 0,35 a 1,6 s.
    - **Cor no beat:** cor da capa, cor escolhida, arco-íris (gira devagar, sem salto entre kicks) ou saturar. A duração vai de 140 a 700 ms.
    - **Sensibilidade:** escolhe quais kicks contam (todos ou só os fortes).
  - **VHS e tela** (grupo novo "08"), cada efeito liga e desliga sozinho:
    - VHS: faixa de tracking rolando com a faixa de troca de cabeça no rodapé, linhas tremendo, cor vazando, linhas de varredura, chuvisco e falhas da fita, cor de fita.
    - "VHS reage ao kick": tracking, tremor e vazamento crescem no golpe.
    - Efeitos novos: aberração de lente, tela de tubo (CRT, curvatura e cantos) e mosaico no kick.
  - **Onde aparecem:** no fundo e na capa, ou só no fundo. O nome da música e a assinatura ficam sempre limpos.
- **Como é calculado:**
  - Pela GPU numa passada só, com geometria e cor no espaço do quadro (`CoverStageShader`, bloco 0 e 3b).
  - Os envelopes dos kicks analisados vêm de `CoverFx.drives` (`MusicEventBus.envelope`): a vinheta junta uma sequência lenta de kicks (ataque de 900 ms) com a intensidade do trecho, passando por um joelho suave.
  - Tudo depende só do tempo de mídia: prévia e MP4 iguais.
- Tudo vem desligado. Templates e projetos antigos não mudam.
- Testes novos em `CoverFxTest`:
  - projetos antigos;
  - vinheta: sobe com a batida, sai sem corte a 60 fps e não aparece em batida fraca e baixa;
  - sensibilidade;
  - cor seguindo cada kick;
  - mosaico e VHS só logo depois do kick;
  - arco-íris contínuo;
  - mesmo quadro em qualquer FPS;
  - JSON.
- **Não testado no Redmi.**

## [1.4.0-cover-motion · Capa · YouTube — tremida no beat e novos movimentos] — 2026-12-08

- Nos dois templates de capa (Capa em Destaque e Vitrine Eterna):
  - **Tremida no beat** (grupo novo "04 Tremida no beat"). Ela treme só nas batidas escolhidas, nunca em hora aleatória:
    - Quando treme: todo kick, só kicks fortes (com limite ajustável), caixa/palma, todo tempo da grade, 1º tempo do compasso, ou tempos 2 e 4.
    - "A cada": toda batida, 2, 4 ou 8 batidas.
    - Ajustes de força, frequência (3 a 18 Hz), duração (60 a 600 ms) e rotação.
  - **6 estilos de tremida novos** (`CoverShakeStyle`):
    - Soco: tranco seco numa direção, com sobra e zoom de impacto.
    - Tremor: vibração grave e densa.
    - Chicote: puxão lateral que alterna os lados.
    - Giro: torção que alterna o sentido.
    - Quique: cai e quica.
    - Glitch: saltos travados com separação RGB.
  - **O que treme:** a câmera inteira, só a capa ou só o fundo.
    - Na câmera inteira há um zoom fixo de margem (overscan) para a borda nunca aparecer, e um rastro de movimento.
    - Batidas próximas se somam com limitador suave e nunca passam da força escolhida.
  - **Movimento aleatório com 6 tipos novos** (`CoverMotionStyle`): Flutuar, Órbita, Oito, Pêndulo, Câmera na mão e Respirar (zoom lento). "Deriva" continua sendo o movimento de antes, idêntico.
- Tudo é função pura do tempo de mídia e dos eventos analisados (`CoverShakeHits`, `CoverShake.evaluate`, `CoverStageMath.motionShape`/`motionZoom`):
  - A lista de batidas é montada uma vez por análise ou ajuste.
  - Usa os kicks já corrigidos no editor de kicks.
  - O compasso assume 4/4 a partir do primeiro tempo da grade.
- Shader: um uniform novo, `uStageZoom` (escala extra do fundo e da capa).
- A tremida vem desligada. Projetos salvos antes desta versão e os dois templates continuam iguais.
- Testes novos em `CoverShakeTest`: desligado e projetos antigos, cada gatilho, filtro de kicks fortes e "a cada N", mesmo quadro em qualquer FPS, limite de força com batidas sobrepostas, força e frequência, overscan, JSON, continuidade dos movimentos e "Deriva" inalterada. **Não testado no Redmi.**

## [1.3.0-slowed-sync · Analisador 3.1 — kicks em phonk slowed + reverb] — 2026-12-07

Estudo com os quatro áudios "Hyper Slowed + Reverb" enviados pelo fundador (CALABRIA 2007 HARDTEKK, CHOD L TEKK, MONTAGEM SETHRON ALT VERSION, ZANY - JAYLO).
- **Causa principal:** o 808 distorcido e lento faz o grave "tremer" umas 20 vezes por segundo. O detector media a subida de um quadro para o outro (11,6 ms), então cada tremida parecia um começo de golpe e os kicks reais ficavam escondidos.
- **Subida contra o pico recente:** a novidade agora compara o grave atual com o mais alto dos quadros de 23 a 58 ms antes (`lagRise`). O tremor some, e um ataque esticado pelo slowed conta inteiro. Para grave sem punch, o ataque ainda precisa ser rápido (a regra antiga, por quadro), para que um 808 "respirando" não vire kick.
- **808 que volta depois de um silêncio é golpe** (`KickPicker.returnsAfterGap`): o sub sobe 12 dB ou mais e os 60 a 150 ms anteriores estavam pelo menos 24 dB abaixo. Antes isso era descartado como "nota de baixo", porque o slowed empurra o punch do kick para baixo da faixa de 120 a 300 Hz.
- **Prioridade para a batida** (`KickPicker.emphasizeGrid`): quando a grade de batidas explica claramente os kicks (pelo menos 50% dos firmes na batida ou no contratempo, 30 pontos acima do acaso), os kicks fora dela ficam com 60% da força. Sem grade clara, nada muda.
- Cache da análise `beatsync-v9` → `beatsync-v10`: músicas já analisadas são analisadas de novo com o detector novo.
- **Medições** (kicks que passam o piso padrão):
  - Sintéticos slowed + reverb com kicks conhecidos: F1 de 0,85 para 0,87, de 0,76 para 0,79 e de 0,66 para 0,82. A música normal continua em 1,00.
  - ZANY: os kicks agora cobrem 71% das batidas, contra 55% antes.
  - CALABRIA: mais kicks caem na grade.
  - MONTAGEM e CHOD quase não mudaram: o kick é pouco visível embaixo do 808, e isso continua sendo um limite.
- Testes novos em `SlowedPhonkKickTest`: tremor do 808 sozinho, kicks slowed com reverb sobre o 808, 808 que volta depois do silêncio (o detector antigo achava 0 de 6) e prioridade da grade. **Não testado no Redmi.**
## [1.2.0-cover-texts · Capa · YouTube — nome da música, assinatura, entrada e saída] — 2026-12-07

- Nos dois templates de capa (Capa em Destaque e Vitrine Eterna):
  - **Nome da música e artista** num canto: liga/desliga, canto, tamanho, distância da borda, opacidade e efeito (revelar, fixo, entra suave, respira, pulsa no beat, brilho passando). Fontes do app (Montserrat Bold e Inter Medium) com sombra suave. Botão para usar o nome do arquivo.
  - **Quando o nome aparece:** sempre, no início, no final, início e final (padrão), repetir a cada X segundos, ou num momento escolhido. "Tempo na tela" ajustável (2 a 30 s, padrão 8 s); cada aparição entra e sai em 0,9 s (`CoverStageMath.songVisibility`). A última aparição termina antes da saída.
  - **Efeito "Revelar"** (padrão): estilo legenda de TV. Uma linha fina na cor da capa cresce primeiro, o texto sobe e se abre a partir da borda alinhada, e sai na ordem inversa. O texto encolhe um pouco para dar lugar à linha, sem passar da margem.
  - **Assinatura do autor** ("Saulo Xongs" por padrão), pequena, num canto, com os mesmos ajustes e efeitos.
  - **Entrada e saída automáticas:** a cena surge do preto com um leve zoom no início e some no fim da música (durações ajustáveis; sem duração conhecida, não há saída).
  - **Barra de progresso** fina no rodapé, desligada por padrão.
- Tudo calculado pelo tempo de mídia (`CoverStageMath.show`, `textAlpha`, `textRect`); textos em textura com mipmap (`CoverTextTexture`), refeita só quando o texto muda. O cartão da música genérico não aparece por cima na cena de capa.
- Projetos de capa salvos antes desta versão abrem sem nome, assinatura nem entrada/saída (ficam como eram); os templates novos já vêm com tudo ligado.
- Exportação em lote: na cena de capa, cada vídeo usa o nome do seu arquivo.
- Testes novos em `CoverStageTest` (padrões, entrada/saída contínua, efeitos, posição nos cantos, JSON, cada modo de "Quando aparece", continuidade, projetos antigos) e em `EternoBatchExportTest`.
- Revisões de determinismo e GLES: sem achado grave. Corrigidos o título no lote, a migração de projetos antigos, a chave do texto alocada a cada quadro e a textura do texto agora liberada quando desligado.
- Revisão visual em WebGL2 (Chromium headless). **Não testado no Redmi.**

## [1.1.0-cover · Capa · YouTube — dois templates novos na aba Spectrum] — 2026-12-07

- **Removidos da galeria:** Estúdio Noturno · Cinema, Void Singularity, Liquid Chrome, Cyber Overdrive e VHS Analog Hell. A cena `GENERATIVE_WORLD` continua no código: projetos salvos abrem com o mundo e os ajustes intactos (aparecem como "Mundos Generativos (legado)"), e os fundos do Lyrics Studio não mudam. O Cinema Engine continua disponível nas cenas GPU.
- **Nova cena `COVER_STAGE`** (`CoverStage.kt`, `CoverStageShader.kt`, `CoverArtTexture.kt`, `CoverStagePanel.kt`): a capa nítida no centro, sobre ela mesma ampliada e desfocada. Uma passada GLSL ES 3.00 + o POST compartilhado.
  - **Capa em Destaque · YouTube** (pedido do fundador): o visual da referência, com beat e deriva leves.
  - **Vitrine Eterna · YouTube** (criação própria): capa em 3D sobre piso de vidro, reflexo, ecos no kick, espectro na cor média da capa, poeira de luz e luz vazada.
- Imagem da capa: a escolhida pelo criador → a capa embutida na música → um cartão gerado com o nome. Textura com mipmaps (máx. 1024 px); o desfoque lê os níveis menores (disco de ângulo áureo, 12 amostras; 7 no Econômico).
- Tudo ajustável no painel Visual: tamanho, cantos, sombra, halo, borda e cor, ângulo 3D; desfoque, ampliação, brilho, saturação e vinheta do fundo; reação ao beat (fundo, capa, os dois ou nenhum) com força e pulso; efeitos do fundo no kick com liga/desliga (zoom, clarão, foco, onda de choque, separação RGB); movimento aleatório (fundo, capa ou os dois) com quantidade, velocidade e rotação; distorções leves (onda, líquido, redemoinho, calor) e extras (poeira, luz vazada, brilho, ecos, reflexo, espectro, granulado).
- Determinismo: movimento e beat são funções puras do tempo de mídia e do kick analisado (`CoverStageMath`); sem análise de beat, o kick fica desligado. Projeto JSON ganha o objeto `cover` (chaves ausentes = padrão).
- Testes: `CoverStageTest` (galeria, presets, JSON, sanitização, alvo do beat, envelope, deriva limitada/contínua, retrato, fonte da capa, contrato do shader). `GenerativeWorldTest` e `CinemaEngineTest` reescritos sem os presets removidos.
- Revisões de determinismo e GLES aplicadas:
  - desfoque do fundo pré-calculado uma vez por quadro numa textura de 512² (1024² com pouco desfoque), custo constante em qualquer resolução de exportação;
  - sem `pow()` de base negativa; derivadas fora de `if`; VAO vazio próprio; bitmap forçado a ARGB_8888; granulado em espaço do quadro;
  - a exportação fixa a capa da música com que começou (`albumArtPin`); a capa e a versão são publicadas juntas; imagem própria ilegível cai para a capa embutida; a prévia recarrega a capa da música aberta ao fim de uma exportação;
  - templates de capa não herdam a foto de fundo do Feline.
- Revisão visual em WebGL2 (Chromium headless, SwiftShader) com o mesmo shader. **Testado no Redmi pelo fundador em 07/12: aprovado.**

## [Repositório · preparação para open source] — 2026-12-05

- Removidos do repositório o `AVRX.zip` (APK de terceiros) e as cinco amostras `.viz` da raiz (imagens de origem desconhecida). Nenhum código os usava. **Atenção:** continuam no histórico do Git.
- `.gitignore`: chaves de assinatura (`*.jks`, `*.keystore`, `*.p12`, `*.pem`), `.env`, kits `GITHUB_SECRET_*.txt`, `*.apk`/`*.aab` e `*.viz`.
- `THIRD_PARTY_NOTICES.md` unificado com o arquivo empacotado no APK.
  - Permanent Marker corrigido para Apache-2.0.
  - Copyright de cada família de fonte, incluindo Montserrat, Oswald e Poppins, que não trazem metadados.
- README em inglês, `CONTRIBUTING.md`, `SECURITY.md`, `CODE_OF_CONDUCT.md` e modelos de bug, sugestão e PR.
- `docs/ETERNO_MASTER_v3.md` não cita mais o nome de um APK modificado.
- **Licença GPL-3.0** (`LICENSE`, texto oficial do gnu.org), escolhida pelo fundador. As partes de terceiros mantêm as suas licenças (Apache-2.0 e OFL-1.1, compatíveis com a GPL-3.0).
- Sem mudança no app: código, versão e comportamento iguais.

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
