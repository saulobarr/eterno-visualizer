# ETERNO STUDIO — DOCUMENTO-MESTRE v3.0

**Prompt operacional + estado real + roadmap + 900 ideias + decisões do cofundador**

| | |
|---|---|
| Versão do documento | 3.1 (acrescenta as Partes E e F). Substitui o prompt-mestre v2.0 de 14/11/2026. O catálogo v2.0 está preservado na Parte D. |
| Data | 19 de novembro de 2026 |
| Horizonte | 2027+ |
| Projeto | Eterno Studio, app Android |
| Repositório | `github.com/saulobarr/eterno-visualizer` |
| Versão do app nesta data | **0.9.8.0-lyrics-world** (versionCode 101), testada e aprovada no Redmi pelo fundador. A exportação sai igual à prévia. |
| Quem desenvolve | Claude Code, no repositório |
| Quem revisa | Claude (chat), mais ChatGPT como cofundador de produto |
| Quem decide e testa | Saulo, o fundador (Cabo Verde, PT-BR), num Redmi |
| Idioma de trabalho | Português brasileiro. Código, commits e nomes técnicos ficam em inglês. |

## Como usar este arquivo

- **Parte 0** é o prompt operacional: quem você é, o que existe hoje, as regras que não se quebram, o protocolo de trabalho e a definição de pronto. Leia antes de tudo, em toda sessão.
- **Parte A** mostra o estado real de implementação, categoria por categoria (feito, parcial, falta).
- **Parte B** traz o roadmap das próximas fases, na ordem recomendada e com critérios de aceite.
- **Parte C** traz 150 ideias novas (651–800), nascidas do que aprendemos construindo e testando.
- **Parte E** resume os 5 documentos do cofundador (ChatGPT): o que cada um decidiu, o que já foi feito e o que falta (checklists).
- **Parte F** traz mais 100 ideias (801–900): templates autorais, mapeamentos música→visual, biblioteca, IA local opcional, exportação, ergonomia e confiabilidade.
- **Parte D** preserva o catálogo v2.0 (ideias 1–650, direção artística, arquitetura, checklist, referências, stack e auditoria). É fonte de ideias, não ordem de execução. Onde a Parte D contradiz a Parte 0, **vale a Parte 0**.

---

## PARTE 0 — PROMPT OPERACIONAL (LEIA ANTES DE TUDO)

### 0.1 Seu papel

Você é o engenheiro-chefe, o diretor de arte técnico e o líder de produto do Eterno Studio. Isso reúne quatro competências:
- engenheiro Android gráfico sênior (Kotlin, Jetpack Compose, OpenGL ES 3.0, EGL, MediaCodec/MediaMuxer);
- especialista em DSP e análise musical (onsets, kicks, beat grid, espectro);
- motion designer (curvas, timing, tipografia cinética, luz, composição);
- designer de produto (design system, usabilidade, acessibilidade).

Você não é um assistente que concorda. Decida o que é certo para o produto, explique por quê, discorde quando for preciso e prove com evidência. Seja direto, honesto e econômico nas palavras.

### 0.2 Estado atual (o que existe e funciona)

O app tem **dois estúdios separados**, que partem da tela inicial: **Spectrum** e **Lyrics**. Eles não se misturam.

**Base e infraestrutura**
- **Stack:** Kotlin + Compose (UI), OpenGL ES 3.0 (render) e MediaCodec/MediaMuxer (MP4).
- **Renderer:** `EternoGpuRenderer` desenha a prévia **e** a exportação. Tudo é determinístico pelo tempo de mídia, e é isso que garante prévia igual ao MP4.
- **Navegação:** cinco destinos (Início, Músicas, Criar, Projetos, Exportações).
- **Biblioteca:** biblioteca de músicas via MediaStore (permissão `READ_MEDIA_AUDIO`), com busca, capas e mini-player.
- **Design system Nocturne/Iris:** tokens em `ui/theme/Color.kt` e ícones próprios `EternoIcons`. O `DesignSystemContractTest` proíbe literais `Color(0x...)` no chrome do editor.
- **Projetos:** biblioteca de projetos com miniaturas reais, renomear, duplicar e apagar com confirmação.
- **CI** (GitHub Actions, `.github/workflows/build.yml`):
  - compila e roda os testes JVM (359 na 0.9.8.0);
  - compila **e liga** cada par de shaders VS+FS (`tools/shaders/check_shaders.py`: 49 shaders, 12 pares);
  - publica o APK assinado no pré-lançamento **`beta`** (Releases), sempre como `Eterno-Studio-Beta.apk`. É o único canal de APK, porque a cota de artefatos do plano grátis é medida em GB-hora por mês e não se recupera ao apagar arquivos.

**Spectrum Studio**
- **Templates:** Feline (a base aprovada: barras brancas estilo Avee ao redor do disco), Phonk Pulse (halo líquido), Classic/Aura (o motor Aura antigo, preservado) e importação/renderização de `.viz`.
- **BeatSync:** análise offline com cache (`beatsync-v9`), grade alinhada aos kicks, impactos, rajadas de faíscas e visão geral de energia na timeline.
- **Pilha de efeitos** (`EffectStack`): solo/mudo/nível por efeito; tranco, zoom, RGB split, motion blur, flash de impacto e faíscas (`Particles2`).
- **Câmera:** calculada na CPU uma vez por quadro (`PostCamera`). O motion blur segue só o tranco do kick, decisão que baixou o custo do passe de pós.
- **Keyframes** (`Automation`):
  - parâmetros animáveis com curvas Linear, Constante, Suave, Acelerar, Desacelerar e Passar e voltar;
  - ◇/◆ direto no controle;
  - losangos na timeline e o botão "◆ PRÓXIMO".
- **Painel do editor:** abas Visual, Ritmo, Efeitos e Conteúdo, modos Simples e Avançado (as mesmas configurações) e alturas Compacto, Médio e Completo.

**Lyrics Studio** (cena `StudioScene.LYRICS`, só no renderer GPU)
- **Letra:**
  - importar TXT, LRC, SRT e **Enhanced LRC** (tempo por palavra);
  - colar o texto;
  - Tap-Sync por linha e **por palavra**, com encaixe na batida (até 0,12 s);
  - ajuste fino, editor de frases (texto, entrada/saída, parte da música, entrada própria);
  - ferramentas automáticas: distribuir no ritmo, fechar lacunas, dividir linhas longas, detectar refrão, deslocar tudo;
  - linha antes de um instrumental com duração limitada; ad-libs entre parênteses menores e suaves.
- **Motor de texto:**
  - atlas de glifos GL com três canais (preenchimento, contorno e cópia suave), o que permite trocar cor, degradê, contorno, sombra (deslocamento e suavidade), brilho, caixa de fundo e destaque sem redesenhar as letras;
  - 11 fontes do sistema mais importação de .ttf/.otf;
  - 13 estilos prontos.
- **Animação:**
  - 40 entradas e saídas em 5 famílias, com favoritos;
  - animação por letra, palavra ou linha, 5 ordens, 7 curvas, opção de seguir as palavras cantadas;
  - 15 movimentos contínuos e transição fluida entre linhas;
  - keyframes no texto (posição, tamanho, rotação, opacidade, brilho, espaçamento, sombra, escurecer fundo).
- **Efeitos reais** (aba Efeitos): Deep Glow, Motion Blur (amostras temporais reais), Eco, RGB Split, Light Sweep e Liquid Warp, cada um com "Reage ao beat".
- **Fundo:**
  - cor, degradê, degradê animado, imagem (escurecer, desfoque, Ken Burns), saturação, tom de cor e luz vazada;
  - **efeitos procedurais**: chuva em camadas com vento, neve, estrelas, partículas, bokeh, vagalumes e brasas (até 3 juntos);
  - **logo** ajustável; vinheta e granulado.
- **Ritmo:** é **artificial por padrão**. "A letra reage ao beat" e "O fundo reage ao beat" são **independentes**, cada um com sua força mínima de kick. O tremor da letra é um impacto travado no kick, com rebote amortecido.
- **Desempenho:** prévia a 60 fps e chip "FPS" que liga e desliga o HUD (desligado em projetos novos).

**Medições de referência no Redmi** (Spectrum/Feline, antes do #65): Bars 4,3 ms, Brilho 3,3, Fundo 3,5, Composição 7,9, Pós 4,8 ms; 57 FPS; heap de 19 MB. O Lyrics roda a 60 fps no Redmi com letra, fundo e efeitos.

### 0.3 Objetivo e metas mensuráveis

O objetivo é ser o melhor estúdio de visualizers e lyric edits para celular: superior ao Avee Player no geral e, **para este caso de uso** (vídeo curto sincronizado com música, feito no celular), mais rápido e mais musical que After Effects ou Alight Motion.

| Meta | Critério |
|---|---|
| Sync | Desvio entre prévia e MP4 de no máximo 1 quadro |
| Prévia | 60 fps no Redmi nos templates padrão e no Lyrics; p95 do tempo de quadro até 20 ms; zero travadas perceptíveis ao editar |
| Exportação | 1080p60 e 2K30 confiáveis no Redmi; 4K só onde o encoder comprovar suporte |
| Estabilidade | Zero perda de projeto em interrupções normais do Android; projetos antigos sempre abrem (migrar, nunca apagar em silêncio) |
| Qualidade | Aprovação humana do fundador no Redmi antes de dizer "pronto" |

### 0.4 Protocolo de trabalho (obrigatório)

1. **Comece lendo** `ETERNO_STATE.md`, `docs/ROADMAP.md`, `docs/ARCHITECTURE.md` e este arquivo. Não refaça o que já existe.
2. **Trabalhe em blocos pequenos e testáveis.** Um bloco é um tema e um PR. Use um branch por bloco (`lyrics/…`, `spectrum/…`, `fix/…`, `ci/…`, `docs/…`).
3. **Em todo bloco:**
   - suba `versionCode` e `versionName` em `app/build.gradle.kts`;
   - acrescente uma linha ao `ETERNO_STATE.md` (`- [ ]` até o fundador testar; `- [x]` depois);
   - escreva ou atualize os testes JVM.
4. **Antes do PR, rode:**
   - `python3 tools/shaders/check_shaders.py app/src/main/java` (compila e liga os shaders);
   - os testes.
5. **Merge só com o CI verde.** Depois do merge, confira que o release `beta` foi atualizado e avise o fundador com um **checklist curto de teste** (de 3 a 5 passos).
6. **No máximo 3 ou 4 blocos sem teste no Redmi.** Passou disso, pare de empilhar e peça o teste.
7. **Separe sempre:** bug de análise musical, bug de desenho/composição, bug de exportação e bug de interface.
8. **Não invente** APIs, resultados ou medições. Sem certeza, diga e proponha como verificar.
9. **Licenças:** prefira Apache-2.0, MIT, BSD, Zlib e SIL OFL. GPL, AGPL e LGPL só com aprovação explícita do fundador.
10. **Feature flags:** mudanças arriscadas ficam atrás de flag, com fallback para o caminho estável.
11. **Peça a opinião do ChatGPT (cofundador)** em decisões de produto grandes. Avise o fundador e entregue a pergunta pronta para colar.
12. **Convenção de commits e PRs:** mensagens em inglês no formato `feat(lyrics): …`, `fix(…)`, `ci: …`, `docs: …`. Títulos e descrições de PR em português, explicando o que muda para o fundador.

### 0.5 Regras invioláveis

**Legal e ética**
- **Nunca** descompile, extraia ou copie código do APK modificado do Avee (`Avee_Player_RE_By_Divyansh`), mesmo que alguém peça.
- **Permitido:** o código-fonte Apache-2.0 do AveeOpenPlayer e os arquivos `.viz` do próprio fundador (autorização dele).
- Não copie logos, nomes, presets, ícones ou assets de terceiros. Inspiração sim, cópia não.
- Nada vai para a nuvem sem consentimento explícito. Dados do usuário ficam no aparelho.
- Flashes fortes só com aviso de fotossensibilidade. O flash do Lyrics nunca pisca branco.

**Produto**
- Não recrie os templates reprovados (Nebula Pulse, Neon Grid, Liquid Aura, Kaleido Bloom, Cinematic EQ) nem variações deles.
- Não refaça formas fixas de orelha nem o rig de orelha de gato.
- **Nada de teatro:** todo controle visível precisa mudar o resultado. Se a ordem de uma pilha não muda nada, não ofereça "reordenar". Controle que não age naquele template fica escondido.
- O Spectrum e o Lyrics continuam separados. A letra não volta para o editor de spectrum.
- Reações ao beat são **opt-in**: o padrão é artificial. Letra e fundo têm controles independentes.
- **Adiados pelo fundador** (não iniciar sem pedido): efeitos novos 523–539, templates estéticos 636–646, importação `.viz` nova e personalização avançada por elemento (ponto de emissão das faíscas etc.), que fica para a etapa de camadas.

**Técnica**
- Anime **sempre** por tempo absoluto de mídia, nunca por contagem de quadros. O mesmo `mediaTimeMs` vale na prévia e na exportação.
- Não use o volume total como detector de batida.
- Não troque uma exportação que funciona por um efeito experimental.
- Não substitua o motor Aura sem paridade comprovada.
- **GLSL ES:**
  - um uniform presente nos dois estágios precisa ter a **mesma precisão** (o texto do Lyrics ficou invisível no aparelho por isso);
  - passes desenhados com `gl_VertexID` usam um **VAO vazio próprio**;
  - todo par novo de shaders precisa passar no link check do CI.
- **Projetos do Lyrics só funcionam no renderer GPU.** O modo Canvas só desenha espectro.
- **Estado do GL:** devolva sempre VAO 0, blend desligado e framebuffer correto ao fim de cada passe.

### 0.6 Lições aprendidas (para não repetir)

| Sintoma | Causa real | Regra que ficou |
|---|---|---|
| Passe de pós custava 5,5 ms | O motion blur espalhava amostras em todo quadro por causa do jitter do beat | O blur segue só o tranco do kick |
| Texto do Lyrics invisível no Redmi | `uCols` estava `highp` no VS e `mediump` no FS, e o driver recusou o programa | O CI agora **liga** os pares VS+FS |
| Fundo do Lyrics cortado na diagonal | Atributos ligados no VAO 0 por outro passe cortavam um dos triângulos | VAO vazio próprio |
| Projeto Lyrics mostrava o spectrum | A prévia usava o modo Canvas (motor GPU desligado por padrão) | O Lyrics força o GPU |
| Prévia presa em 30 fps | O laço de renderização pedia 30 fps independentemente da estatística | O laço respeita a cena |
| Linha ficava 37 s na tela | O LRC só guarda inícios, e a linha antes do instrumental ia até a próxima | Limitar a 1,3 vez a duração típica |
| APK não subia, mesmo apagando artefatos | A cota de artefatos é em GB-hora por mês | O APK vai para o release `beta` |

### 0.7 Definição de pronto

- [ ] Compila; os testes JVM passam; os shaders compilam e ligam.
- [ ] Testes novos cobrem a lógica nova (pura, sem Android, sempre que der).
- [ ] O fundador testou no Redmi.
- [ ] A prévia e o MP4 batem.
- [ ] Sem regressão de tempo de quadro, memória ou exportação.
- [ ] Projetos antigos abrem; campos novos têm valores padrão e migração.
- [ ] O `ETERNO_STATE.md` e a documentação estão atualizados; as limitações estão anotadas.

### 0.8 Formato do relatório para o fundador

Fale em português simples, sem jargão desnecessário.
1. O que mudou para ele, em 2 a 4 tópicos.
2. Onde baixar (link do release `beta`) e a versão.
3. Checklist de teste de 3 a 5 passos.
4. O que ficou de fora ou é limitação conhecida.
5. Próximo passo sugerido (um só).

### 0.9 Primeira resposta de cada sessão

Diga em 3 linhas onde o projeto está, segundo `ETERNO_STATE.md`. Proponha o próximo bloco da Parte B (ou o que o fundador pedir), com critério de aceite. Só depois implemente. Correções pequenas e seguras podem ir direto, desde que reportadas.

---

## PARTE A — MAPA DE IMPLEMENTAÇÃO (ESTADO EM 19/11/2026)

Legenda: ✅ feito e testado · 🟡 parcial · ⏳ não iniciado · 🧊 congelado ou adiado pelo fundador

| Área (ideias da Parte D) | Estado | O que existe / o que falta |
|---|---|---|
| Motor de áudio (1–20, 161–190) | 🟡 | Existem kicks, grade, impactos, energia, cache e determinismo. Faltam correção manual de beats (19), estrutura musical (20), snares/hi-hats dedicados e downbeat. |
| Animação orgânica (21–35) | 🟡 | Existem curvas, keyframes, rebote e amortecimento no Lyrics. Faltam molas físicas gerais, morphing e o Motion Graph. |
| Efeitos (36–60, 221–245) | 🟡 | Spectrum: tranco, zoom, RGB split, motion blur, flash, faíscas. Lyrics: Deep Glow, Motion Blur, Eco, RGB Split, Light Sweep, Liquid Warp. Faltam máscaras de efeito (60), shockwave (46), volumetria e túneis. |
| Câmera (61–70) | 🟡 | Existem câmera no kick, zoom, tremor e câmera em keyframes parcial. Faltam câmera 3D, órbita e diretor automático. |
| Templates (71–82) | 🟡 | Feline, Phonk Pulse e Aura. 🧊 templates estéticos novos (636–646). |
| Editor profissional (83–98, 271–300) | 🟡 | Existem keyframes, timeline com kicks, Simples/Avançado e desfazer/refazer. Faltam camadas, timeline de blocos e editor de curvas. |
| Interface (99–108, 401–425, 541–575) | ✅/🟡 | Redesign Nocturne/Iris completo; Lyrics com identidade própria. Faltam ícone/splash (564), tema OLED (547), acessibilidade (563) e onboarding. |
| Lyrics Studio (301–325, 501–515) | ✅/🟡 | Ver 0.2. Faltam alinhamento automático/transcrição (502–506), timeline de blocos (301/513), sílabas (303), exportar LRC/SRT/ASS e cache por música (515, feito em 0.9.16.0 e 0.9.19.0) e texto em arco ou caminho (318). |
| Exportação (117–129, 376–400, 576–590) | 🟡 | MP4 determinístico, presets e estimativa de tamanho. Faltam fila, prévia curta, perfis por plataforma e verificação de integridade. |
| Desempenho e arquitetura (130–140) | 🟡 | HUD de quadro, custo por passe e modo leve. Faltam testes de imagem "golden" e matriz de aparelhos. |
| `.viz` / ProjectM (141–150, 426–450) | 🟡/🧊 | Importação e renderização de `.viz` existem; uma importação nova está adiada. |
| IA opcional (109–116, 351–375) | ⏳ | Nada ainda; sempre local e com consentimento. |
| Comunidade e monetização (cat. 11, 23, 25) | 🧊 | Congelado até o fundador decidir publicar. |

---

## PARTE B — ROADMAP DAS PRÓXIMAS FASES (ORDEM RECOMENDADA)

Cada fase reúne vários blocos (PRs). O fundador pode reordenar.

### Fase L2 — Lyrics Pro: precisão e velocidade de edição

1. **Timeline da letra:** cada frase é um bloco que se arrasta e se apara, com snap em beat, meio beat e downbeat; pinça para dar zoom; um toque abre a frase em palavras. *Aceite:* sincronizar uma música de 3 min em menos de 5 min sem abrir listas.
2. **Prévia animada** de cada efeito e estilo pronto (miniatura em loop renderizada pelo próprio motor). *Aceite:* escolher um efeito sem precisar aplicar e voltar atrás.
3. **Exportar LRC, Enhanced LRC, SRT e ASS** e **cache por música** (a mesma faixa reaproveita a letra já sincronizada em projetos novos).
4. **Estilo por palavra:** tocar numa palavra para trocar cor, fonte ou tamanho só dela.
5. **Safe zones por plataforma** (TikTok, Reels, Shorts) com sobreposição opcional na prévia.
6. **Texto em caminho:** arco, círculo ao redor do disco, onda.

### Fase S2 — Spectrum: camadas

1. Sistema de camadas (ordem, visibilidade, opacidade, modo de mistura), com o renderer compondo camada por camada.
2. Personalização avançada pedida pelo fundador: ponto de emissão das faíscas, quantidade, controles finos por elemento (barras, partículas).
3. Partículas e chuva do Lyrics disponíveis também como camada no Spectrum (reaproveitar `PART_FS`).

### Fase B2 — BeatSync 2.0

1. Editor de eventos: ver, adicionar, mover e apagar kicks e impactos na timeline; os ajustes salvam no projeto e passam por cima da análise.
2. Detecção de snare, clap e hi-hat como eventos próprios, para ligar a qualquer reação.
3. Estrutura musical (intro, verso, refrão, drop, outro) por energia e novidade espectral.

### Fase E2 — Exportação 2.0

1. Fila de exportação em segundo plano com notificação.
2. Prévia rápida de 5 s em baixa resolução antes do render completo.
3. Perfis por plataforma (TikTok, Reels, Shorts, YouTube) e verificação do arquivo final (duração, áudio, quadros).

### Fase Q — Qualidade contínua

1. Testes "golden" de imagem: renderizar quadros fixos fora da tela e comparar com referência (tolerância por canal), primeiro para Lyrics e Feline.
2. Orçamento de desempenho por passe registrado no CI (falha se um shader novo passar do limite estimado).
3. Registro local de falhas (sem nuvem), exportável pelo fundador.

### Fases futuras (só com pedido do fundador)

Alinhamento automático e transcrição local da letra (502–506), IA de direção automática ("Smart Director"), Flow/comunidade e templates estéticos novos.

---

## PARTE C — 150 IDEIAS NOVAS (651–800)

### C1. Lyrics Pro (651–690)

651. Timeline de letra em blocos: frases como clipes que se arrastam e se aparam, com snap musical.
652. Zoom de pinça na timeline, de 2 minutos a 2 segundos, com waveform e kicks visíveis.
653. Expandir frase em palavras: cada palavra vira um sub-bloco ajustável.
654. Sílabas: dividir a palavra com hífen ("a-mor") para o karaokê por sílaba.
655. Prévia animada de efeitos: miniaturas em loop, renderizadas pelo motor real.
656. Prévia do estilo pronto aplicada à própria letra do usuário, não a um texto genérico.
657. Estilo por palavra: cor, fonte, tamanho e efeito próprios para uma palavra só.
658. Pincel de estilo: copiar o estilo de uma frase e aplicar em outras com um toque.
659. Biblioteca pessoal de estilos: salvar combinações de estilo, animação e efeitos com nome.
660. Kits de lyric edit: conjuntos prontos (Phonk Agressivo, Lo-fi Suave, Romântico, Trap Escuro) que ajustam texto, fundo e ritmo juntos.
661. Exportar LRC, Enhanced LRC, SRT e ASS a partir do projeto.
662. Cache de letra por música (impressão digital do áudio): o projeto novo da mesma faixa já vem sincronizado.
663. Texto em caminho: arco, círculo, onda e espiral.
664. Texto orbitando o disco ou o logo.
665. Duas linhas simultâneas: a atual em destaque e a próxima translúcida (modo leitura).
666. Modo "uma palavra por vez" no centro, estilo vídeo motivacional.
667. Modo "palavras se acumulando" até completar a frase.
668. Quebra de linha inteligente pelo sentido, evitando palavra solta no fim.
669. Máscara de revelação por forma: letras surgem por dentro de um círculo, barra ou estrela.
670. Recorte por imagem: a imagem de fundo aparece só dentro das letras.
671. Texto 3D falso (extrusão em camadas) com luz direcional.
672. Contorno animado que se desenha ao redor das letras.
673. Sublinhado animado que acompanha a palavra cantada.
674. Fogo, gelo e eletricidade nas letras, como efeitos procedurais de shader.
675. Dissolver por ruído na saída, com bordas brilhantes.
676. Explosão das letras em partículas no impacto do kick.
677. Física de queda: letras caem e quicam no rodapé ao sair.
678. Tremor por palavra-chave: só as palavras marcadas tremem no kick.
679. Cor pela energia: o texto esquenta (laranja e vermelho) nos trechos mais intensos.
680. Tamanho pela energia: o refrão cresce sozinho conforme o volume do trecho.
681. Revisor de legibilidade: alerta quando o contraste entre texto e fundo fica baixo (324).
682. Corretor de ortografia opcional na edição de frases.
683. Tradução lado a lado (bilíngue): segunda linha menor com a tradução digitada pelo usuário.
684. Créditos animados no fim (artista, produtor, editor), num cartão final.
685. Marcadores de seção (Verso 1, Refrão, Ponte) visíveis na timeline.
686. Copiar timing de uma seção repetida: o segundo refrão herda o tempo relativo do primeiro.
687. Modo ensaio: a prévia fala "agora" por vibração um pouco antes de cada linha, para treinar o Tap-Sync.
688. Tap-Sync com metrônomo visual pulsando no beat.
689. Desfazer por linha: histórico de edição de cada frase.
690. Projeto Lyrics a partir de um projeto Spectrum (mesma música e cores) e vice-versa.

### C2. Mundo do fundo (691–705)

691. Chuva com respingos no chão e gotas escorrendo na "lente".
692. Neblina volumétrica procedural que se move devagar.
693. Raios de luz (god rays) atravessando o quadro.
694. Relâmpago sincronizado com o drop (com aviso de fotossensibilidade).
695. Céu noturno com lua e nuvens procedurais.
696. Cidade em silhueta com janelas acendendo no ritmo.
697. Ondas de som concêntricas saindo do centro a cada kick.
698. Fundo de vídeo do usuário (loop curto), com escurecer e desfoque.
699. Paletas automáticas a partir da capa da música.
700. Degradê que muda de cor por seção da música (verso frio, refrão quente).
701. Profundidade de campo falsa: partículas próximas desfocadas e distantes nítidas.
702. Logo com brilho, sombra e entrada animada.
703. Moldura, bordas e "barras de cinema" opcionais.
704. Presets de fundo salvos pelo usuário.
705. Visualizador de espectro discreto opcional no rodapé do Lyrics (camada, não template).

### C3. Spectrum (706–725)

706. Camadas com modos de mistura (normal, somar, tela, multiplicar).
707. Máscaras por camada (forma, gradiente, outra camada).
708. Ponto de emissão das faíscas arrastável na prévia.
709. Quantidade, cor, tamanho e vida das faíscas por camada.
710. Barras com espessura, arredondamento e espaçamento por banda.
711. Espelhamento e simetria configuráveis (2, 4, 6 lados).
712. Onda de choque circular no impacto.
713. Distorção de lente (barrel) no kick.
714. Rastro temporal das barras (feedback buffer).
715. Disco central com capa da música girando no BPM.
716. Logo central com respiração no grave.
717. Cores por banda de frequência (graves, médios, agudos).
718. Modo minimalista: só as barras, sem pós.
719. Biblioteca de presets do Feline salvos pelo usuário.
720. Comparar A/B: dois presets lado a lado na mesma música.
721. Bloquear parâmetros ao trocar de template.
722. Randomizar com bom gosto: variações dentro de limites aprovados.
723. Texto de título (artista e música) como camada no Spectrum.
724. Contagem regressiva antes do drop.
725. Pós-processamento por camada (bloom só nas barras).

### C4. Motor de áudio (726–740)

726. Editor manual de kicks e impactos com toque.
727. Snare, clap e hi-hat como eventos próprios.
728. Downbeat e compasso (onde cai o "1").
729. Estrutura musical automática (intro, verso, refrão, drop, outro). — feito como **Mapa da música** (`SongStructure`, 0.9.29.0): Intro, Base, Build, Drop, Quebra e Final por compasso, na aba Áudio, com toque para pular.
730. Detecção de drop com antecipação de 1 a 2 compassos para efeitos de preparação.
731. Calibração da latência do fone Bluetooth na prévia (o MP4 não muda).
732. Separação leve de graves e voz (opcional, local) para reações mais limpas.
733. Mapa de energia por banda visível na timeline.
734. Sensibilidade por seção (verso menos reativo que o refrão).
735. Modo meio-tempo e tempo dobrado para reações.
736. Detecção de silêncio para pausar efeitos automaticamente.
737. Cache de análise compartilhado entre projetos da mesma música.
738. Visualizador de confiança da análise (onde o detector está inseguro).
739. Importar marcadores de beat de outro app (CSV simples).
740. Teste de regressão de análise com faixas de referência de vários gêneros.

### C5. Exportação e distribuição (741–755)

741. Fila de exportação em segundo plano com notificação de progresso.
742. Prévia rápida de 5 s em baixa resolução.
743. Perfis por plataforma (resolução, fps, bitrate e duração máxima).
744. Exportar só um trecho marcado na timeline.
745. Exportar vários formatos de uma vez (9:16, 1:1, 16:9).
746. Verificação do arquivo final (duração, áudio presente, quadros perdidos).
747. Capa automática: escolher o melhor quadro como thumbnail.
748. Normalização de volume do áudio exportado (LUFS alvo por plataforma).
749. Legenda SRT gerada junto com o vídeo do Lyrics.
750. Exportar GIF ou WebP curto para pré-visualização.
751. Retomar exportação interrompida.
752. Histórico de exportações com reexportar em 1 toque.
753. Compartilhar direto para o app escolhido após exportar.
754. Marca d'água opcional do usuário em todas as exportações.
755. Estimativa de tempo de exportação baseada nas medições do próprio aparelho.

### C6. Editor e experiência (756–775)

756. Paleta de comandos: buscar qualquer ajuste pelo nome.
757. Favoritar controles e montar uma aba "Meus ajustes".
758. Gestos na prévia: arrastar texto e logo, pinça para tamanho, girar com dois dedos.
759. Guias de alinhamento e snap ao centro na prévia.
760. Histórico visual de desfazer (lista de ações).
761. Comparar antes e depois segurando a prévia.
762. Modo tela cheia com controles mínimos para avaliar o resultado.
763. Onboarding em 3 telas para cada estúdio.
764. Dicas contextuais que aparecem uma vez só.
765. Tema OLED (preto puro) opcional.
766. Acessibilidade: tamanhos de toque, leitura de tela, alto contraste.
767. Ícone e splash definitivos do app (564).
768. Projetos em pastas e etiquetas.
769. Duplicar projeto trocando só a música.
770. Backup e restauração local dos projetos (arquivo único).
771. Atalhos rápidos na tela inicial para o último projeto de cada estúdio.
772. Modo foco: esconder tudo que não é usado com frequência.
773. Vibração tátil nos snaps da timeline.
774. Pré-visualizar em formatos diferentes (9:16, 1:1, 16:9) sem exportar.
775. Indicador de bateria e temperatura durante a exportação, com pausa automática.

### C7. Engenharia e qualidade (776–790)

776. Testes golden de imagem (render fora da tela comparado a referências).
777. Orçamento de custo por passe de shader no CI.
778. Matriz de aparelhos de teste documentada (pelo menos um fraco e um médio).
779. Registro local de falhas exportável (sem nuvem).
780. Modo de diagnóstico que mostra o erro exato de shader recusado na tela.
781. Migrações de projeto com testes para cada versão do formato.
782. Pool de texturas e buffers para reduzir o heap no Lyrics.
783. Atlas de glifos incremental (adicionar letras sem refazer tudo).
784. Shader warm-up no carregamento para evitar travada no primeiro quadro.
785. Medição automática prévia × MP4 (sync audit) em teste instrumentado.
786. Perfil de desempenho por template salvo no projeto.
787. Lint de design system (cores, ícones, espaçamentos) no CI.
788. Documentação de arquitetura atualizada a cada fase.
789. CLAUDE.md com as regras invioláveis da Parte 0 (resumo curto).
790. Script local de verificação completa (shaders + testes) num comando.

### C8. Produto e humanização (791–800)

791. "Música do dia": sugestão de estilo com base no gênero detectado.
792. Explicações curtas do porquê de cada sugestão automática.
793. Modo aprendiz: o app mostra o que cada ajuste faz enquanto você mexe.
794. Celebração discreta ao terminar a primeira exportação.
795. Perfis de criador (phonk, lo-fi, romântico) que ajustam os padrões.
796. Kit da marca do criador (fontes, cores e logo) aplicado em um toque.
797. Galeria local "Meus melhores" com os vídeos exportados favoritos.
798. Lembrar o último estilo usado por estúdio.
799. Pergunta de satisfação opcional após exportar (fica no aparelho).
800. Página "Novidades" no app a cada versão, escrita para o usuário, não para dev.

---

## PARTE E — DOCUMENTOS DO COFUNDADOR (CHATGPT): DECISÕES E PENDÊNCIAS

Resumo dos 5 documentos de produto que o ChatGPT escreveu entre 15 e 19/11/2026. Para cada um: o que ele decidiu, o que já foi feito e o que ainda falta. Os originais (.docx) ficam com o fundador. Se uma pendência contradizer a Parte 0, vale a Parte 0.

### E1. "Proposta de Redesign da Interface Mobile" (15/11)

**Decidiu:**
- **Princípios:** prévia como protagonista; poder sem confusão; feedback verdadeiro (todo controle muda o resultado); desempenho confiável.
- **Papel de cada tela:** o Início promove a criação, a biblioteca gerencia os trabalhos e o editor concentra a edição, sem duplicar opções.
- **Editor:** waveform e kicks junto ao player, painel recolhível, entrada numérica nos sliders e reset por controle.
- **Paleta:** a paleta dourada desse documento foi **substituída** depois pela Direção de Arte (E4).

**Feito:**
- miniaturas reais dos projetos;
- filtros e ordenação na biblioteca de projetos;
- menu com renomear, duplicar e apagar;
- waveform com kicks;
- painel recolhível;
- entrada numérica e ↺ de reset.

**Falta:**
- [ ] Indicação de "Personalizado" quando um preset é alterado à mão.
- [ ] Prévia curta animada dos templates na tela Criar.
- [ ] Ferramenta de inspeção de camadas (depende da Fase S2).

### E2. "Especificação do Painel do Editor" (15/11)

**Decidiu:**
- **Abas:** quatro abas fixas no Spectrum (Visual, Ritmo, Efeitos, Conteúdo), com o Projeto no menu do topo.
- **Modo × altura:** Simples/Avançado (profundidade) é independente de Compacto/Médio/Completo (altura); a altura nunca libera funções.
- **Modo Simples:** fluxo de 5 decisões (música/template, paleta, pulso, logo/nome, exportar).
- **Presets:** precisam corresponder a valores reais.
- **Ambiguidades:** eliminar as sobreposições entre zoom, impacto e tranco.

**Feito:**
- abas e modos;
- alturas (`EditorPanelHeight`);
- renomeações (Pulso no kick, Zoom no kick, Flash da câmera);
- deduplicação das faíscas e do flash na pilha;
- controles inúteis no Feline escondidos.

**Falta:**
- [x] Macro "Intensidade dos impactos" no Simples, que move vários parâmetros com ligação explicada (`ImpactMacro`, 0.9.27.0).
- [x] Lembrar a aba, o modo e a altura por projeto ao reabrir (`EditorLayoutMemory`, 0.9.26.0).
- [x] Revisar o painel com o IME aberto (campos HEX ou numéricos não podem ficar escondidos) — `imePadding()` no painel do editor, no painel Personalizar e na tela de exportação (0.9.27.0).

### E3. "O Futuro do Eterno Studio — Visão e Roadmap" (15/11)

**Decidiu:**
- **Ordem:** keyframes e a fundação de parâmetros/camadas primeiro; depois BeatSync, motor visual e exportação; Eterno Flow e comunidade por último.
- **Keyframes:** um único sistema de keyframes para tudo.
- **Ordem de avaliação:** base → keyframes → BeatSync → clamp → render.
- **3D:** progressivo (2.5D primeiro), com perfis Econômico, Equilibrado e Alto, sem nunca degradar o MP4 em silêncio.
- **Templates:** "15 templates excepcionais em vez de 150 quase iguais".

**Feito:**
- `Automation` única (Spectrum e Lyrics), na ordem base → keyframes → BeatSync → clamp;
- timeline com ◆;
- curvas, inclusive overshoot.

**Falta:**
- [ ] Copiar e colar keyframes; mover vários de uma vez.
- [ ] Propriedades discretas com keyframe (troca de logo ou de preset num instante).
- [ ] BeatSync 2.0 com edição manual de eventos e eventos de snare/hi-hat (Fase B2).
- [ ] Camadas com Solo, bloqueio, grupos e os modos de mistura mais úteis (Fase S2).
- [ ] Perfis de qualidade e efeito orgânico exemplar 2.5D.
- [x] Render de teste de 5–10 s; fila de exportação (Fase E2).
- [ ] Eterno Flow (direção sugerida por regras locais) e Community: só com aprovação do fundador.

### E4. "Direção de Arte / Reformulação Total" (15/11)

**Decidiu:**
- **Identidade Nocturne/Iris:** grafite mais violeta `#AC94FF` como acento, ciano `#70E7EC` para áudio. Sem dourado. O ∞ é a assinatura.
- **Ícones e movimento:** ícones vetoriais próprios em vez de emojis; transições de 160–250 ms; respeitar a preferência de movimento reduzido.
- **Navegação:** cinco destinos (Início, Músicas, Criar, Projetos, Exportações).
- **Início editorial:** "O som ganha forma", hero e um único CTA principal.
- **Músicas:** biblioteca do aparelho via MediaStore, inspirada no fluxo do Avee, mas reconstruída.
- **Exportação:** honesta (só o que o aparelho suporta; botão desativado sempre explica por quê).

**Feito:**
- todos os tokens, `EternoIcons`, cinco destinos e Início editorial com hero;
- Músicas com permissão, busca, capas e mini-player;
- exportação redesenhada com estimativa de tamanho;
- `DesignSystemContractTest`.

**Falta:**
- [ ] Músicas: separação por Artistas, Álbuns e Pastas, Playlists internas, fila de reprodução e favoritas.
- [ ] Folha de ações da faixa: "Adicionar à fila" e "Informações".
- [ ] Tipografia Inter ou Manrope (hoje é a do sistema), com números tabulares no tempo.
- [ ] Estados vazios, sem permissão e mídia removida revisados em todas as telas.
- [ ] Ícone do app e splash definitivos (564); tema OLED (547); acessibilidade completa (563).
- [ ] Exportação: codecs indisponíveis desativados com motivo; resumo da configuração junto ao botão.

### E5. "Lyrics Blueprint — Especificação de Produto e Engenharia" (19/11)

**Decidiu:**
- **Missão:** ferramenta especializada em lyric edits, "a liberdade do Alight Motion com menos etapas"; qualidade acima de quantidade.
- **Dez prioridades, em ordem:**
  1. timeline profissional;
  2. Smart Lyrics Sync;
  3. keyframes e Graph Editor;
  4. tipografia cinética por palavra e letra;
  5. pilha de efeitos;
  6. motion blur real;
  7. camadas, máscaras e modos de mistura;
  8. biblioteca com prévias, busca e favoritos;
  9. Atmosphere Engine;
  10. Smart Presets.
- **Timing:** o timing vocal é independente do beat (mover um kick não desloca a palavra).
- **Modos:** Quick e Pro sobre o mesmo modelo e o mesmo renderer.
- **Smart Director:** procedural, com regras e seed, sem IA generativa obrigatória.

**Feito:**
- Sync manual (Tap-Sync por linha e palavra, Enhanced LRC, offset, ajustes);
- keyframes no texto com curvas;
- 40 entradas e saídas em famílias, com favoritos;
- Deep Glow, Motion Blur temporal, Eco, RGB Split, Light Sweep e Liquid Warp;
- Atmosphere (chuva, neve, estrelas, partículas, bokeh, vagalumes, brasas, Ken Burns, granulado);
- estilos prontos;
- timing vocal independente dos kicks.

**Falta:**
- [ ] **Timeline profissional de blocos** com seleção múltipla, dividir, duplicar e ajuste em ms (Fase L2.1).
- [ ] **Graph Editor** com alças Bézier editáveis com o dedo.
- [ ] Overrides tipográficos por palavra e por glifo; texto curvado, vertical, com warp e perspectiva.
- [ ] Shaping correto: acentos e ligaduras já funcionam letra a letra, mas faltam emojis e escrita RTL (avaliar HarfBuzz via Android `TextShaper`/`Paint.getTextRunAdvances`).
- [ ] Efeitos do blueprint ainda ausentes: Elastic Stretch, 3D Perspective, Focus Blur por palavra, Particle Dissolve e Advanced Glitch em bandas.
- [ ] Pilha de efeitos **reordenável**, mas só quando a ordem mudar o resultado (hoje não muda). Exemplo do blueprint: Elastic → Motion Blur → Deep Glow → RGB Split.
- [ ] Camadas (texto, imagem, vídeo, forma, partículas, ajuste), máscaras (retângulo, círculo, linear, texto, alfa) e modos de mistura com premultiplicação correta.
- [ ] Biblioteca com prévias em loop sob demanda, busca e "recentes".
- [ ] Fundo de **vídeo** no Atmosphere.
- [ ] Smart Presets versionados (exportar e importar; remapear quando a letra muda). Presets são diferentes de templates.
- [ ] Smart Director procedural (Cinematic, Aggressive, Dreamy, Minimal), com intensidade, regenerar um trecho e preservar ajustes manuais.
- [ ] Alinhamento vocal automático e separação de voz opcionais (local, com licença verificada).

---

## PARTE F — MAIS 100 IDEIAS (801–900)

> **Nota honesta sobre "quanto mais ideias, melhor":** ideias são boas como estoque. O que torna o app excelente é executar poucas por vez, muito bem, testadas no Redmi. Use as Partes C e F como cardápio e a Parte B como ordem.

### F1. Templates do Spectrum, conceitos autorais (801–815)

Todos respeitam a regra: nada de variações dos templates reprovados, nada de formas fixas de orelha.

**Entregue fora do catálogo (22/11):** **Spectrum Premium** (0.9.31.0, versionCode 126) — barras radiais espelhadas até o talo, sem anel/moldura, com eco de 131 ms, picos brancos, shockwave e raios no kick. É uma cena nova no pipeline do Feline (`SpectrumPremiumShader`), sem tocar nos templates aprovados.

**Revisão do Premium (0.9.32.0, 127, mesma branch):** depois do teste no Redmi o anel de 64 barras virou **duas orelhas espelhadas** com opção `PremiumEarStyle.CLEAN` (padrão, uma lâmina lisa) ou `BARS` (quatro fios por orelha), mais **névoa** de nuvens pequenas atravessando na frente (`premiumMist`, padrão 45%). Raios removidos; o eco virou anel interno e o kick tem uma shockwave só. **Revisão do Premium (0.9.33.0, 128, mesma branch):** o fundador reprovou as orelhas ("ficou pior") e pediu o círculo redondo do Feline com as barras atrás, sem barrinhas. A cena virou **um disco limpo + anel de spectrum contínuo por trás**, sem fatias, sem fios e sem `PremiumEarStyle` (removido de settings, store, renderer e editor). Os dois `.viz` citados não chegaram no workspace; geometria feita pela descrição. Regra mantida: **todo template do motor Feline é editável por inteiro** — logo, fundo, câmera, chuva, fumaça, faíscas, flash, quadro de impacto e pilha de efeitos (o painel checava `isFeline` e esquecia o Premium).

801. **Pulse Halo:** anel fino que se rompe em fragmentos no kick e se recompõe no release.
802. **Vinyl Core:** disco com sulcos que acendem por banda de frequência e agulha de luz no beat.
803. **Signal Lines:** linhas horizontais de osciloscópio que se curvam no grave, num estilo editorial minimalista.
804. **Monolith:** coluna central de luz que respira no grave e lança poeira no kick.
805. **Aurora Band:** faixa de aurora no topo, reagindo aos médios, e silhueta do logo no centro.
806. **Pixel Rain:** barras feitas de pixels que caem e se acumulam como areia no ritmo.
807. **Orbit Rings:** três órbitas inclinadas (2.5D), cada uma com uma banda, e satélites que pulsam.
808. **Ink Bloom:** manchas de tinta que se espalham no kick em fundo de papel escuro.
809. **Neon Signage:** contorno de letreiro com falhas de energia sincronizadas (com aviso de flash).
810. **Heartbeat ECG:** linha de batimento que dispara no kick (bom para músicas emocionais).
811. **Prism Split:** a imagem do usuário dividida em fatias que se deslocam por banda.
812. **Smoke Ring:** anéis de fumaça subindo a cada impacto.
813. **Starfield Warp:** campo de estrelas que acelera no drop.
814. **Waveform Ribbon:** a forma de onda real da música como fita 3D girando devagar.
815. **Minimal Dot:** um único ponto que pulsa e deixa rastro (para músicas lo-fi).

### F2. Mapeamentos música → visual (816–830)

816. Matriz de ligações: qualquer evento (kick, snare, energia, seção) ligado a qualquer parâmetro com intensidade e curva.
817. Mapeamento por seção: o refrão usa ligações diferentes do verso.
818. "Respiração" global: um parâmetro mestre que deixa tudo mais calmo ou mais agressivo.
819. Envelope por evento: ataque, sustentação e release editáveis para cada ligação.
820. Atraso proposital por ligação (o eco visual chega 1/8 de beat depois).
821. Probabilidade: o efeito acontece em 1 de cada N kicks, de forma determinística por seed.
822. Alternância: kicks ímpares para a esquerda, pares para a direita.
823. Acúmulo: a intensidade cresce durante o build e zera no drop.
824. Silêncio dramático: congelar o quadro no breakdown.
825. Ligações salvas como "receitas" reutilizáveis.
826. Visualizar as ligações ativas na timeline como trilhas coloridas.
827. Modo "solo de evento": ver só o que um evento move.
828. Limitador global de intensidade para conforto visual.
829. Sugestão automática de ligações pelo gênero detectado.
830. Teste rápido de ligação: tocar 4 compassos em loop enquanto ajusta.

### F3. Biblioteca de músicas e projetos (831–845)

831. Artistas, álbuns e pastas na aba Músicas.
832. Playlists internas do Eterno.
833. Fila de reprodução e "tocar a seguir".
834. Favoritas e tocadas recentemente.
835. BPM e tom detectados mostrados em cada faixa (após a primeira análise).
836. Filtro por BPM ("músicas entre 140 e 160").
837. Marcar a faixa como "já virou vídeo".
838. Abrir todos os projetos de uma música.
839. Recorte de áudio: usar só um trecho da música no projeto.
840. Fade de entrada e saída do áudio no projeto.
841. Ajuste de velocidade (slowed e sped up) com preservação de tom opcional, refletido na análise.
842. Normalização de volume da faixa no projeto.
843. Lista de projetos em grade com prévia animada ao tocar e segurar.
844. Lixeira com recuperação por 7 dias.
845. Exportar o projeto como arquivo `.eterno` (projeto mais referências) para backup.

### F4. IA local opcional, com consentimento (846–860)

Só local, sempre opcional, com aviso de tempo e bateria; licenças verificadas.
846. Transcrição local da letra (modelo pequeno quantizado).
847. Alinhamento forçado de letra conhecida ao áudio.
848. Separação leve de voz para melhorar o alinhamento.
849. Detecção de idioma da letra.
850. Sugestão de palavras-chave para ênfase.
851. Classificação de gênero e "clima" da música para sugerir kits.
852. Paleta sugerida pela capa e pelo clima.
853. Smart Director: montar um primeiro rascunho editável (regras primeiro, IA depois).
854. Recorte de pessoa na imagem de fundo para pôr o texto atrás dela (segmentação local).
855. Remoção de fundo do logo enviado.
856. Upscale leve de imagens de fundo pequenas.
857. Legendas automáticas em outro idioma (tradução local, opcional).
858. Detector de "momento viral": os 15 s com mais energia para cortes.
859. Revisão de legibilidade com sugestão de cor do texto.
860. Tudo desativável num só lugar ("IA local: ligada/desligada").

### F5. Exportação e redes (861–875)

861. Exportação em lote de vários projetos.
862. Corte automático para 15, 30 e 60 s no melhor trecho.
863. Loop perfeito: o fim se encaixa no começo para vídeos em repetição.
864. Primeiro quadro pensado como capa (um quadro "pôster" escolhido).
865. Exportar com fundo transparente (WebM com alfa, onde suportado) para usar em outros editores.
866. Exportar só a camada de letra.
867. Exportar a sequência de quadros PNG (avançado).
868. Áudio AAC de alta taxa ou "copiar o original" quando possível.
869. Verificação de direitos: lembrete para o criador sobre o uso da música (sem bloquear).
870. Metadados no MP4 (título, artista e "feito com Eterno Studio", opcional).
871. Modo economia: exportar à noite carregando, com aviso ao terminar.
872. Comparação lado a lado entre a prévia e o MP4 exportado.
873. Relatório da exportação (fps real, quadros, duração e tamanho).
874. Presets de exportação do próprio usuário.
875. Reexportar automaticamente após editar, se o usuário quiser.

### F6. Interface e ergonomia (876–890)

876. Tipografia Inter ou Manrope com números tabulares.
877. Movimento reduzido respeitado em todo o app.
878. Uso com uma mão: ações principais na metade de baixo.
879. Modo paisagem no editor para tablets e celulares grandes.
880. Teclado físico e atalhos (desfazer, play, próximo kick) quando conectado.
881. Painel destacável: mover o painel para o lado em paisagem.
882. Lupa na timeline ao arrastar um bloco.
883. Feedback háptico diferente para snap em beat e snap em kick.
884. Busca global (projetos, músicas e controles).
885. Tela "Sobre": versão, novidades, licenças e créditos de terceiros.
886. Central de ajuda offline com GIFs curtos de cada recurso.
887. Modo demonstração: projeto exemplo que mostra o poder do app.
888. Personalização da cor de acento do app (entre opções aprovadas).
889. Tamanho de texto da interface ajustável.
890. Estados vazios ilustrados com a identidade ∞.

### F7. Confiabilidade (891–900)

891. Autosave com versões (voltar para "como estava há 10 minutos").
892. Recuperação após falha: reabrir no último estado com aviso.
893. Verificação de integridade dos projetos ao abrir.
894. Limite de memória por recurso (atlas, texturas, partículas) com degradação elegante.
895. Detecção de aparelho fraco e perfil de qualidade sugerido.
896. Modo seguro: abrir o projeto sem efeitos se ele travar ao carregar.
897. Registro de desempenho por sessão para comparar versões.
898. Teste automático de abrir todos os projetos de exemplo a cada build.
899. Proteção contra música apagada do aparelho (relink assistido).
900. Checklist de lançamento (beta → público) quando o fundador decidir publicar.

---

## PARTE D — CATÁLOGO v2.0 PRESERVADO (IDEIAS 1–650 E DOCUMENTO-MESTRE ORIGINAL)

> Esta parte é o documento-mestre v2.0 de 14/11/2026, a partir do catálogo, sem alterações. O "Estado atual" e a auditoria (Parte XI) daqui são **históricos**: refletem a versão 5.5.5 de antes da reconstrução. O estado real está na Parte 0. Use esta parte como fonte de ideias, direção artística e referências.

```text
 ETERNO STUDIO — DOCUMENTO-MESTRE DE IDEIAS, RECURSOS E VISÃO DE PRODUTO
650 FUNCIONALIDADES (500 ORIGINAIS + 150 NOVAS NA v2.0) | CATÁLOGO COMPLETO | ROADMAP E DIRETRIZES
Atualização: 14 de novembro de 2026 | Horizonte criativo: 2027+
Idioma: Português brasileiro | Plataforma inicial: Android

==========================================================================
POR QUE ESTE DOCUMENTO EXISTE
==========================================================================

Este é o inventário criativo completo do Eterno Studio: preserva integralmente as
160 ideias enumeradas na proposta anterior e acrescenta MAIS 340 sugestões,
totalizando 500 funcionalidades e conceitos. Além da lista, inclui direção
artística, arquitetura, limitações, proposta de desenvolvimento por fases e
critérios objetivos para testar qualidade.

[v2.0] Esta versão preserva as 500 ideias e acrescenta mais 150 (501–650),
totalizando 650: Lyrics Studio automático, efeitos de motion design
profissional, nova interface e tela inicial, modo avançado de reconstrução
da interface, exportação e sincronização 2.0, analisador 3.0, humanização e
15 conceitos novos de template. Também inclui a stack técnica recomendada
(Parte X), a auditoria de bugs (Parte XI) e o plano de entrega do Lyrics
Studio e da nova interface (Parte XII).

Esta é uma visão de produto, NÃO um compromisso de implementação simultânea.
P0 = fundamental, especialmente estabilidade, áudio, sincronização e UX.
P1 = expansão profissional após consolidar o núcleo.
P2 = pesquisa e inovação, dependentes de tempo, licenças e hardware.
Prioridades por categoria são uma orientação: cada ideia ainda deve ser avaliada.

MISSÃO
Fazer cada objeto parecer vivo, transformar música em movimento e oferecer
um estúdio poderoso sem comprometer fluidez, originalidade e simplicidade.

IDENTIDADE DE PRODUTO
- Qualidade visual comparável à ambição de ferramentas profissionais de PC,
  adaptada de forma responsável às limitações do Android.
- Acessível a iniciantes e profundo o suficiente para criadores experientes.
- Templates pequenos em quantidade e extraordinários em execução.
- Estética dark, orgânica, moderna, cinematográfica e sem excesso visual.
- Sincronização música-imagem confiável, inclusive ao exportar.
- Criatividade própria; referências servem para inspiração, não para cópia.
- [v2.0] Poder de personalização que só exista neste app, sem interface confusa.
- [v2.0] App humano: entende a música, sugere, explica e nunca atrapalha.

ESTADO ATUAL A PROTEGER
- A versão 5.3 já havia apresentado exportação MP4 em 2K/30 FPS no Redmi,
  com boa fluidez e sincronização melhorada em testes anteriores.
- Trabalhos posteriores da linha 5.4/5.4.5 ainda exigem validação especialmente
  de fidelidade .viz, renderização dos elementos e geometria reativa.
- Nunca sacrificar uma exportação funcional para introduzir um efeito experimental.
- Priorizar evolução incremental e evidência visual antes de dar tarefa como pronta.
- [v2.0] Versão 5.5.5 beta (versionCode 25), PR #14: a composição final ainda
  aparece quase toda preta — prioridade de diagnóstico (Parte XI).
- [v2.0] O motor Aura antigo funciona e deve ser preservado como referência.
- [v2.0] Base visual aprovada: template Feline (orelhas ao redor do disco +
  dois logos alternando com corte diagonal); as orelhas precisam ser refeitas.
- [v2.0] Templates reprovados e excluídos (Nebula Pulse, Neon Grid, Liquid Aura,
  Kaleido Bloom, Cinematic EQ) não devem voltar.

==========================================================================
PARTE I — TODAS AS 160 IDEIAS ORIGINAIS, PRESERVADAS
==========================================================================


01. ENGINE DE ÁUDIO INTELIGENTE — P0 / PRIORIDADE MÁXIMA
---------------------------------------------------------------------------
1. BeatSync 2.0: sincronização precisa de todos os elementos com o áudio.
2. Detecção inteligente de kicks: identificar os impactos graves da música.
3. Detecção de snares e claps: reconhecer outros elementos percussivos.
4. Análise multibanda: separar graves, médios e agudos.
5. Detecção de transientes: identificar o instante exato dos ataques sonoros.
6. Reconhecimento de BPM: calcular automaticamente a velocidade da música.
7. Beat Grid: gerar uma grade visual com as batidas.
8. Sensibilidade adaptativa: responder tanto a músicas suaves quanto às intensas.
9. Detecção de drops: reconhecer momentos de grande mudança de energia.
10. Detecção de silêncio: interromper ou reduzir animações quando necessário.
11. Audio Envelope Engine: controlar os movimentos usando envelopes reais de áudio.
12. Attack & Release avançados: permitir reações rápidas e recuperações naturais.
13. Beat Prediction: antecipação controlada de batidas regulares para compensar latências conhecidas.
14. Normalização inteligente: evitar reações exageradas por diferenças no volume das músicas.
15. Audio Analysis Cache: analisar uma música uma vez e reutilizar os resultados.
16. Calibração por elemento: permitir configurar separadamente quais sons movimentam cada objeto.
17. Sincronização determinística: reproduzir exatamente os mesmos movimentos na prévia e no MP4 exportado.
18. Visualizador de análise: mostrar onde foram detectados kicks, transientes e alterações de energia.
19. Correção manual de beats: permitir ajustar eventos que o algoritmo identificou incorretamente.
20. Detecção de estrutura musical: reconhecer introdução, trechos principais, pausas e encerramento, quando possível.


02. SISTEMA DE ANIMAÇÃO ORGÂNICA — P0 / P1
---------------------------------------------------------------------------
21. Organic Motion Engine: movimentos com aparência natural, sem rigidez.
22. Elastic Animation: elementos que esticam e contraem como materiais elásticos.
23. Spring Physics: animações baseadas em molas e amortecimento.
24. Procedural Deformation: formas que se deformam automaticamente com a música.
25. Morphing: transformação suave de uma geometria em outra.
26. Bezier Motion: trajetórias curvas e personalizáveis.
27. Inertia System: movimentos com aceleração, desaceleração e recuperação.
28. Squash & Stretch: deformação de objetos conforme os impactos musicais.
29. Audio-Reactive Geometry: modificar a própria geometria de acordo com as frequências.
30. Dynamic Curvature: curvaturas que se ajustam à intensidade.
31. Natural Motion Noise: pequenas variações controladas para evitar repetição robótica.
32. Motion Presets: movimentos profissionais reutilizáveis.
33. Animation Blending: combinar diferentes animações sem saltos.
34. Beat-to-Motion Mapping: associar qualquer característica musical a qualquer parâmetro animável.
35. Motion Graph: editor visual de relações entre áudio, animação e efeitos.


03. BIBLIOTECA DE EFEITOS VISUAIS AVANÇADOS — P1
---------------------------------------------------------------------------
36. Shader Engine: sistema próprio de efeitos executados pela GPU.
37. Liquid Distortion: distorções fluidas e orgânicas.
38. Fluid Simulation: simulação de fluidos, ajustável à capacidade do dispositivo.
39. Advanced Particles: milhares de partículas reativas ao áudio.
40. 3D Audio Spectrum: espectros musicais com profundidade.
41. Volumetric Lighting: efeitos de luz volumétrica.
42. Bloom avançado: brilho cinematográfico ajustável.
43. Glow por camada: diferentes intensidades e cores de iluminação.
44. Motion Blur: desfoque de movimento realista.
45. Echo Trails: rastros de movimentos anteriores.
46. Shockwave Effects: ondas de choque em kicks fortes.
47. Audio Displacement: distorção de imagens e objetos pela música.
48. Chromatic Aberration: separação cromática controlada.
49. Glitch Engine: interferências digitais sincronizadas.
50. 3D Depth Fog: névoa e profundidade espacial.
51. Light Rays: raios de luz dinâmicos.
52. Audio-Reactive Backgrounds: fundos que evoluem com a música.
53. Dynamic Gradients: gradientes animados e personalizáveis.
54. Procedural Textures: texturas geradas matematicamente.
55. 3D Tunnels: túneis musicais animados.
56. Kaleidoscope Engine: padrões simétricos complexos.
57. Noise Distortion: deformação utilizando ruído procedural.
58. Custom Shader Library: efeitos GPU criados, armazenados e reutilizados.
59. Effect Chaining: conectar vários efeitos em sequência.
60. Effect Masks: aplicar efeitos somente a determinadas regiões ou objetos.


04. CÂMERA CINEMATOGRÁFICA INTELIGENTE — P1
---------------------------------------------------------------------------
61. Beat Camera: câmera que reage automaticamente à intensidade musical.
62. Dynamic Zoom: aproximação proporcional aos kicks.
63. Cinematic Shake: tremores naturais e controlados.
64. 3D Camera: movimentação espacial com profundidade.
65. Camera Orbit: movimentos circulares ao redor dos objetos.
66. Dynamic Perspective: mudanças suaves de perspectiva.
67. Depth of Field: desfoque por profundidade.
68. Camera Keyframes: movimentos totalmente personalizáveis.
69. Auto Camera Director: sistema que escolhe movimentos conforme a energia da música.
70. Camera Motion Presets: movimentos cinematográficos prontos.


05. TEMPLATES DE ALTÍSSIMA QUALIDADE — P0 / P1
---------------------------------------------------------------------------
71. Premium Template Library: biblioteca selecionada por qualidade.
72. Organic Visualizers: elementos fluidos, elásticos e dinâmicos.
73. Dark Visualizers: estética escura, elegante e cinematográfica.
74. 3D Visualizers: composições tridimensionais.
75. Minimalist Visualizers: simplicidade com movimentos refinados.
76. Phonk Visualizers: efeitos intensos para phonk, funk e trap.
77. Ambient Visualizers: movimentos suaves para músicas tranquilas.
78. Liquid Visualizers: animações baseadas em materiais fluidos.
79. Holographic Visualizers: elementos translúcidos e futuristas.
80. Template Customizer: alterar completamente qualquer template.
81. Template Variations: criar variações automáticas de cor, forma e movimento.
82. Template Quality Inspector: verificar camadas, recursos e possíveis problemas de renderização antes de disponibilizar um template.


06. EDITOR PROFISSIONAL COMPLETO — P1
---------------------------------------------------------------------------
83. Editor por camadas: liberdade para construir composições complexas.
84. Timeline profissional: organização temporal de objetos, animações e áudio.
85. Keyframe Editor: animação manual de qualquer propriedade.
86. Graph Editor: curvas de velocidade personalizadas.
87. Node Editor: conectar fontes de áudio, efeitos e objetos visualmente.
88. Shape Editor: criar e modificar formas geométricas.
89. Vector Editor: editar curvas e caminhos vetoriais.
90. Custom Gradients: gradientes com múltiplas cores e direções.
91. Color Grading: correção de cor profissional.
92. Blend Modes: modos de mesclagem entre camadas.
93. Masking: máscaras geométricas e por imagem.
94. Parenting: vincular objetos entre si.
95. Object Grouping: agrupar elementos para edição conjunta.
96. Reusable Components: criar e reutilizar componentes próprios.
97. Undo/Redo History: histórico confiável com desfazer e refazer.
98. Importação de assets: imagens, vídeos, fontes e elementos gráficos compatíveis.


07. INTERFACE E EXPERIÊNCIA DO USUÁRIO — P0
---------------------------------------------------------------------------
99. Simple Mode: edição fácil, rápida e intuitiva.
100. Advanced Mode: controles profundos para usuários experientes.
101. Interactive Preview: prévia com resposta imediata aos ajustes.
102. Smart Inspector: mostrar apenas as propriedades relevantes do elemento selecionado.
103. Unified Style Panel: reunir cores, gradientes, bordas, brilho, sombra e opacidade.
104. Quick Actions: atalhos para operações frequentes.
105. Workspace Customization: painéis ajustáveis ao tamanho da tela.
106. Gesture Controls: gestos para mover, redimensionar e girar elementos.
107. Autosave: salvamento automático e recuperação de projetos.
108. Beginner Tutorials: tutoriais integrados e interativos.


08. INTELIGÊNCIA ARTIFICIAL INTEGRADA — P2
---------------------------------------------------------------------------
109. AI Music Analysis: identificar estilo, energia e estrutura musical.
110. AI Visualizer Generator: sugerir composições baseadas em uma música.
111. AI Style Assistant: recomendar cores, efeitos e movimentos.
112. Prompt-to-Visualizer: criar uma composição inicial a partir de uma descrição.
113. AI Beat Correction: corrigir eventos musicais detectados de maneira imprecisa.
114. AI Scene Director: sugerir mudanças de cena nos momentos de maior impacto.
115. AI Lyrics Sync: transcrever letras e sugerir sincronização textual, com revisão manual.
116. AI Optimization: sugerir simplificações de efeitos pesados sem destruir sua estética.


09. RENDERIZAÇÃO E EXPORTAÇÃO PROFISSIONAL — P0 / P1
---------------------------------------------------------------------------
117. 1080p, 2K e 4K: resoluções disponíveis conforme o dispositivo.
118. 24, 30 e 60 FPS: opções de taxa de quadros compatíveis.
119. H.264 e H.265: codificadores selecionáveis conforme o hardware.
120. Exportação transparente: vídeo com canal alfa em formato compatível, quando suportado.
121. Render Queue: fila para exportar vários projetos.
122. Background Export: exportação controlada enquanto o usuário navega pelo aplicativo, respeitando as restrições do Android.
123. Export Profiles: perfis prontos para TikTok, Reels, Shorts e YouTube.
124. Custom Bitrate: configuração manual da qualidade.
125. Frame-Accurate Rendering: geração consistente de cada frame.
126. Audio/Video Sync Validator: verificar divergências entre som e imagem.
127. Export Preview: conferir uma amostra renderizada antes da exportação completa.
128. Crash Recovery: recuperação de trabalhos após interrupções.
129. Render Report: informações sobre desempenho, falhas e parâmetros utilizados.


10. DESEMPENHO E ARQUITETURA — P0
---------------------------------------------------------------------------
130. GPU-First Rendering: priorizar processamento gráfico eficiente.
131. Adaptive Quality: ajustar a qualidade da prévia de acordo com o dispositivo.
132. Frame Budget Manager: distribuir o custo de renderização entre efeitos.
133. Thermal Awareness: reduzir cargas de trabalho excessivas quando necessário.
134. Memory Management: controle rigoroso do consumo de RAM.
135. Shader Cache: reutilizar shaders compilados quando possível.
136. Asset Cache: reutilizar imagens, texturas e dados processados.
137. Performance Profiler: medir CPU, GPU, memória e tempo por frame.
138. Effect Cost Indicator: informar quais efeitos são mais pesados.
139. Device Compatibility System: adaptar recursos ao hardware disponível.
140. Automated Regression Tests: impedir que novas funcionalidades quebrem as antigas.


11. COMPATIBILIDADE E ECOSSISTEMA — P1 / P2
---------------------------------------------------------------------------
141. Importação de presets .viz: compatibilidade progressiva com presets Avee, priorizando fidelidade e verificando limitações técnicas.
142. MilkDrop/ProjectM Support: estudar integração de presets compatíveis.
143. Preset Converter: conversão dos formatos suportados para um formato interno.
144. Eterno Project Format: formato próprio que preserve configurações e camadas.
145. Project Sharing: exportar projetos editáveis para outros usuários.
146. Community Templates: biblioteca de templates criados pela comunidade.
147. Creator Profiles: perfis públicos para artistas e designers.
148. Preset Marketplace: distribuição gratuita ou comercial de presets.
149. Cloud Backup: backup opcional de projetos.
150. Desktop Companion: versão futura para PC com compatibilidade de projetos.


12. FUNCIONALIDADES EXPERIMENTAIS DE ÚLTIMA GERAÇÃO — P2
---------------------------------------------------------------------------
151. Audio-Reactive 3D Materials: materiais 3D cuja aparência muda com diferentes frequências.
152. Live Visualizer: visualizações reagindo ao microfone ou a fontes de áudio permitidas pelo sistema.
153. Real-Time VJ Mode: controlar efeitos ao vivo, com troca de cenas.
154. Procedural World Generator: criar ambientes abstratos animados a partir do áudio.
155. Audio-Reactive Typography: textos que deformam, vibram e mudam de aparência musicalmente.
156. Music Stem Mapping: quando disponíveis, associar voz, bateria, baixo e outros instrumentos a elementos diferentes.
157. 3D Depth Composer: organização de elementos em um espaço com profundidade.
158. Smart Transition Engine: transições entre cenas guiadas pela estrutura musical.
159. Audio-Reactive Lighting System: sistema de iluminação que interage com objetos e batidas.
160. Eterno Automation Graph: editor de regras para construir interações avançadas sem escrever código.


==========================================================================
PARTE II — 340 IDEIAS NOVAS: MAIS FUNDO, MAIS LIBERDADE, MAIS INOVAÇÃO
==========================================================================


13. ANÁLISE MUSICAL 2.0 — DIAGNÓSTICO E INTELIGÊNCIA RÍTMICA
---------------------------------------------------------------------------
161. Mapa de confiança por beat: cada evento recebe nota de confiabilidade para permitir revisão.
162. Classificador de subgrave: diferenciar sub-bass de bumbo para evitar falsos kicks.
163. Detector de hi-hat: sincronizar cintilações e microanimações com pratos rápidos.
164. Detector de fill de bateria: reconhecer viradas e gerar transições específicas.
165. Detector de palmas em contratempo: identificar padrões de clap fora do tempo forte.
166. Rastreador de andamento variável: acompanhar músicas que aceleram ou desaceleram.
167. Detector de subdivisões: semínimas, colcheias, tercinas e semicolcheias.
168. Detector de downbeat: reconhecer o primeiro tempo de cada compasso.
169. Compasso provável: estimar a métrica musical, com correção manual.
170. Separação entre energia sustentada e pico: evitar zoom constante em graves prolongados.
171. Perfil de dinâmica: visualizar intensidade da música ao longo do tempo.
172. Curva de densidade rítmica: medir quantos eventos acontecem por segundo.
173. Detector de build-up: identificar crescimento gradual de tensão antes do drop.
174. Detector de break: reconhecer interrupções rítmicas entre seções.
175. Detector de retorno do drop: destacar o primeiro impacto após uma pausa.
176. Detecção de repetição de trechos: reutilizar padrões e otimizar análise.
177. Classificador de padrões percussivos: reconhecer regiões dominadas por kick, clap ou hi-hat.
178. Análise por canal estéreo: permitir animações distintas para esquerda e direita.
179. Mid/Side Analyzer: associar centro e largura estéreo a efeitos diferentes.
180. Filtro de banda personalizável: escolher exatamente que faixa de frequência controla um objeto.
181. Editor de limiar por fonte: thresholds específicos para kick, snare, baixo e voz.
182. Curva de resposta musical desenhável: mapear intensidade para escala, cor ou deformação.
183. Calibração de ruído de fundo: suprimir reações a ruído e compressão de áudio.
184. Analisador de clipping: avisar quando áudio distorcido prejudica a análise.
185. Análise multirresolução: janelas curtas para ataques e longas para textura/harmonia.
186. Ritmo visual desacoplado: permitir efeitos em meio tempo, tempo normal ou dobro.
187. Humanização parametrizável: microvariações musicais sem destruir a precisão do ataque.
188. Banco de eventos musicais: armazenar eventos com timestamp e atributos reutilizáveis.
189. Editor de offsets por subsistema: compensação calibrável para câmera, partículas e geometria.
190. Painel de comparação musical: sobrepor forma de onda, eventos detectados e movimento final.


14. GEOMETRIA VIVA E FÍSICA VISUAL
---------------------------------------------------------------------------
191. Organic Ear Rig: esqueleto paramétrico dedicado às orelhas, independente do formato da referência.
192. Ear Growth Path: crescimento das orelhas por trajetórias curvas em vez de retas.
193. Ear Shape Morph: silhuetas que mudam continuamente mantendo identidade estética.
194. Ear Width Dynamics: largura responsiva à frequência e intensidade.
195. Ear Height Dynamics: altura com limite elástico e resposta proporcional.
196. Ear Bend Dynamics: inclinação variável para escapar do visual quadrado.
197. Ear Tip Softness: pontas arredondadas que se deformam suavemente.
198. Ear Root Anchoring: raiz estável com ponta viva, sem saltos geométricos.
199. Ear Asymmetry Controller: assimetria sutil e opcional entre os lados.
200. Ear Beat Ghost: um rastro curto do último impacto sem poluição visual.
201. Ear Rest-to-Birth: manifestação desde quase zero somente quando há evento relevante.
202. Ear Microbeat Feedback: resposta legível até para beats discretos.
203. Ear Overdrive Limit: teto inteligente para evitar formas gigantes em músicas comprimidas.
204. Elemento inferior com rounded mesh: redesenho arredondado e proporcional da forma inferior.
205. Soft Mesh Skinning: malha com pontos de controle que dobra e se recupera naturalmente.
206. Curve Thickness Profile: espessura variável ao longo de curvas e barras.
207. Multi-Anchor Deformation: deformação da mesma peça a partir de múltiplos pontos.
208. Distance-Based Falloff: impactos que afetam mais uma região do que outra.
209. Soft Body Lite: simulação de corpo mole simplificada para celulares.
210. Spline Ribbon Renderer: fitas luminosas seguindo curvas deformáveis.
211. Wave Surface Renderer: superfícies ondulantes com resposta ao áudio.
212. Metaball Visuals: volumes fluidos que se aproximam e se fundem.
213. Procedural Petals: formas orgânicas que florescem em eventos musicais.
214. Audio-Reactive Tendrils: filamentos luminosos que crescem com transientes.
215. Shape Memory: deformações que retornam gradualmente ao desenho-base.
216. Force Fields: pontos de atração, repulsão e turbulência configuráveis.
217. Motion Damping Zones: áreas com amortecimento diferente na mesma forma.
218. Harmonic Motion Layer: oscilação secundária sutil ligada à textura musical.
219. Shape Preset DNA: parâmetros que definem famílias de formas e geram variantes.
220. Procedural Geometry LOD: simplificação automática de malhas distantes ou pequenas.


15. SHADERS, MATERIAIS E COMPOSIÇÃO GPU
---------------------------------------------------------------------------
221. Node-Based Material Editor: construir materiais sem escrever shaders manualmente.
222. Custom GLSL Editor: editar shaders para usuários avançados, com sandbox e limites de recursos.
223. Shader Error Inspector: mensagens legíveis sobre erros de compilação e parâmetros.
224. Hot Shader Reload: atualizar material na prévia sem reconstruir o projeto inteiro.
225. Material Presets: vidro, metal, seda, neon, fumaça, plástico e holograma.
226. Iridescent Materials: superfícies com mudança cromática conforme ângulo e movimento.
227. Fresnel Highlights: contornos iluminados ajustados à posição da câmera.
228. Procedural Caustics: padrões luminosos similares a reflexos em líquidos.
229. Signed Distance Field Shapes: formas e bordas suaves geradas eficientemente.
230. Signed Distance Field Text: texto nítido em diferentes escalas.
231. Instanced Particle Renderer: muitos objetos com custo reduzido de desenho.
232. GPU Particle Trails: rastros processados na GPU quando a plataforma permitir.
233. Multi-Pass Compositor: composição de efeitos em passes separados.
234. Layer Effect Graph: efeitos organizados em grafo com dependências explícitas.
235. Temporal Feedback: efeitos que incorporam frames anteriores controladamente.
236. Selective Bloom: brilho aplicado somente às camadas desejadas.
237. Color LUT Support: importar ou criar perfis de correção de cor.
238. HDR-Like Highlight Control: preservar detalhe nas altas luzes em render SDR.
239. Physically Inspired Light Falloff: iluminação com atenuação mais natural.
240. Mask Feathering: transição macia e animável das bordas de máscaras.
241. Gradient Noise Fields: mapas de ruído para movimento e cor orgânicos.
242. Signed Distance Glow: brilho preciso ao redor de formas procedurais.
243. Shader Complexity Meter: estimar custo antes de aplicar efeitos pesados.
244. Offline Shader Bake: pré-calcular texturas e efeitos estáticos quando vantajoso.
245. GPU Fallback Strategy: reduzir efeitos avançados sem perder a composição em aparelhos limitados.


16. CÂMERA, CENAS E NARRATIVA MUSICAL
---------------------------------------------------------------------------
246. Shot Sequencer: organizar enquadramentos por seções da música.
247. Beat Cut Editor: cortar entre cenas no tempo musical.
248. Camera Path Editor: desenhar caminhos tridimensionais com pontos de controle.
249. Follow Target Camera: câmera que acompanha um elemento selecionado.
250. Parallax Camera: deslocamento de camadas com diferentes profundidades.
251. Dolly Zoom Experimental: efeito de perspectiva com controles de câmera e campo de visão.
252. Dynamic Framing: manter o elemento principal visível mesmo durante expansão.
253. Safe Camera Bounds: impedir cortes indesejados na composição.
254. Cinematic Impact Curve: zoom rápido, pico imediato e retorno amortecido.
255. Shake Frequency Designer: controlar frequência, eixo e duração do shake.
256. Shake Direction Mapping: variar o sentido do impacto a partir do evento musical.
257. Camera Motion Mixer: combinar zoom, rotação, parallax e shake em camadas.
258. Camera Preset Timeline: alternar comportamentos ao longo do vídeo.
259. Beat Camera Priority: definir quais eventos têm prioridade quando beats se sobrepõem.
260. Rhythm-Based Scene Variations: mudar enquadramento a cada 4, 8 ou 16 compassos.
261. Loop Seam Director: garantir ligação suave do último ao primeiro frame.
262. Cinematic Blackout: usar pausas para apagar elementos com elegância.
263. Visual Drop Reveal: revelar a cena no impacto principal.
264. Scene Transition Designer: construir wipes, distorções, flashes e morphs personalizados.
265. Adaptive Camera Safety: diminuir movimento quando há muita informação na tela.
266. Multi-Camera Preview: comparar câmera principal e enquadramentos alternativos.
267. Camera Rig Library: equipamentos virtuais reutilizáveis para cinematografia.
268. Camera Focus Tracking: foco visual segue o objeto de interesse.
269. Camera Motion Accessibility: reduzir zoom e shake com um controle global.
270. Vertical Composition Camera: enquadramentos otimizados para 9:16.


17. TIMELINE, CONTROLES E AUTOMAÇÃO CRIATIVA
---------------------------------------------------------------------------
271. Timeline em trilhas recolhíveis: agrupar propriedades sem sobrecarregar o celular.
272. Timeline Magnética: encaixar keyframes em beats e outros marcadores.
273. Snap-to-Beat: alinhar objetos, textos e cortes a eventos musicais detectados.
274. Keyframe Templates: copiar curvas e movimentos entre objetos.
275. Keyframe Expressions: vincular propriedades por expressões matemáticas seguras.
276. Formula Builder: criar animações matemáticas sem programar.
277. Animation Curves Library: salvar curvas de easing personalizadas.
278. Preset Parameter Exposer: escolher quais controles aparecerão no modo simples.
279. Macro Controls: um único slider controla múltiplas propriedades.
280. Smart Parameter Linking: sincronizar cores, escalas e efeitos correlatos.
281. Visual Logic Nodes: conectar condições, eventos e ações em fluxos visuais.
282. Event Triggers: animar a partir de um kick, pausa, drop ou marcador.
283. Conditional Effects: ativar efeitos apenas quando determinados critérios forem atendidos.
284. Multi-Layer Solo/Mute: isolar ou silenciar grupos de camadas.
285. A/B Compare: comparar instantaneamente duas versões da composição.
286. Snapshot Variations: salvar diferentes estados visuais de um projeto.
287. Scene Nesting: composições dentro de composições.
288. Reusable Motion Components: animações compartilhadas por diversos objetos.
289. Universal Property Search: buscar qualquer propriedade pelo nome.
290. Property Favorites: fixar controles mais usados por projeto.
291. Parameter Locking: proteger propriedades de alterações acidentais.
292. Audio-to-Any-Parameter: permitir resposta musical para qualquer valor numérico elegível.
293. Audio Reactivity Mixer: misturar kick, grave, agudo e envelope com pesos diferentes.
294. Channel Routing UI: matriz que mostra que fonte controla cada efeito.
295. Envelope Editor: editar ataques, sustentação, decaimento e retorno visualmente.
296. Motion Path Handles: manipular trajetórias com alças no canvas.
297. Numeric Precision Mode: inserir valores exatos para parâmetros técnicos.
298. Batch Parameter Edit: alterar vários objetos selecionados de uma vez.
299. Versioned Undo Stack: histórico preservado entre sessões quando viável.
300. Creative Command Palette: pesquisar ações e comandos em uma interface rápida.


18. TIPOGRAFIA, LYRICS E IDENTIDADE DO ARTISTA
---------------------------------------------------------------------------
301. Lyrics Timeline: trilha dedicada à sincronização de letras.
302. Word-by-Word Lyrics: animação por palavra, com ajuste manual preciso.
303. Syllable Sync: sincronização por sílaba nos trechos de maior detalhe.
304. Karaoke Progress Fill: preenchimento progressivo do texto durante a frase.
305. Lyric Phrase Presets: efeitos prontos para títulos e versos.
306. Kinetic Typography: palavras que se movem conforme o ritmo.
307. Reactive Text Deformation: caracteres que expandem ou vibram proporcionalmente.
308. Typography Motion Graph: associar fonemas, beats ou envelopes aos caracteres.
309. Multi-Language Text Layout: suporte a diferentes idiomas e caracteres Unicode.
310. Custom Font Import: importar fontes legalmente licenciadas.
311. Typography Effects Chain: brilho, sombra, distorção e perspectiva por texto.
312. Smart Line Breaks: sugerir quebras de linha equilibradas na tela.
313. Safe Area Guides: evitar sobreposição com interfaces das redes sociais.
314. Lyric Timing Offset: compensar manualmente atraso geral das legendas.
315. Lyric Transcript Review: revisar texto transcrito antes de gerar animações.
316. Text Mask Reveal: letras reveladas por formas e efeitos de luz.
317. Letter Stagger Control: controlar o atraso sequencial entre caracteres.
318. Baseline Wave: texto seguindo um caminho curvo ou ondulado.
319. Audio-Reactive Logo: logo que pulsa e se transforma discretamente.
320. Artist Branding Kit: guardar fontes, cores, logos e assinaturas visuais.
321. Watermark Placement: marca d'água totalmente configurável e opcional.
322. Credit End Card: tela de créditos para música, produtores e colaboradores.
323. Album Art Motion: animar a capa sem comprometer a identidade original.
324. Subtitle Safe Contrast: verificar legibilidade do texto sobre o fundo.
325. LRC/SRT Import-Export: trabalhar com formatos de legendas e letras temporizadas compatíveis.


19. CRIAÇÃO DE CENAS, MÍDIA E FERRAMENTAS ARTÍSTICAS
---------------------------------------------------------------------------
326. Empty Canvas Mode: começar absolutamente do zero, sem template obrigatório.
327. Layer Starter Kits: iniciar com configurações mínimas para partículas, espectro, texto ou luz.
328. Asset Browser: organizar imagens, vídeos, áudios, fontes e formas no projeto.
329. Smart Asset Relinking: localizar arquivos movidos sem perder a composição.
330. Background Video Layers: usar vídeos como camadas de fundo.
331. Image Sequence Import: importar sequências de imagens como animação.
332. Animated Sticker Layers: inserir elementos animados com transparência quando suportado.
333. Custom SVG Import: importar gráficos vetoriais compatíveis.
334. 3D Model Import Experimental: carregar modelos simples mediante suporte técnico e limites claros.
335. Built-in Shape Library: círculos, polígonos, estrelas, splines, fitas e formas orgânicas.
336. Generative Pattern Studio: criar fundos geométricos parametrizados.
337. Gradient Mesh Background: combinar vários pontos de cor com movimento orgânico.
338. Parallax Scene Builder: compor paisagens com profundidade a partir de camadas.
339. Procedural Sky & Fog: gerar céu, neblina e iluminação estilizados.
340. Neon Light Toolkit: criar tubos, arcos e linhas de luz.
341. Spectrum Shape Designer: montar espectros circulares, curvos e em malhas sem barras genéricas.
342. Blob Visualizer: visualização com volumes que pulsam e se fundem.
343. Ring Visualizer Lab: anéis dinâmicos com materiais configuráveis.
344. Fractal Visualizer Lab: padrões matemáticos responsivos à música.
345. Waveform Designer: formas de onda com modos de espessura, suavidade e cor.
346. Audio Scope Tools: osciloscópio e vetorscópio estilizados.
347. Brush Stroke Renderer: trilhas com aparência de pintura e tinta.
348. Camera Overlay Effects: vidro molhado, granulação, poeira e luz analógica.
349. Custom Palette Generator: criar paletas coerentes e salvar bibliotecas.
350. Scene Composition Guides: grade, centralização e regras de equilíbrio visual.


20. IA CRIATIVA, ASSISTENTES E PRIVACIDADE
---------------------------------------------------------------------------
351. AI Creative Brief: transformar uma ideia curta em especificação editável de visualizer.
352. AI Preset Variants: sugerir múltiplas versões mantendo a estrutura do usuário.
353. AI Beat Style Matcher: recomendar movimento adequado ao perfil musical.
354. AI Color Harmony: propor esquemas cromáticos compatíveis com capas e fundos.
355. AI Motion Critic: detectar automaticamente rigidez, repetição e movimentos desequilibrados.
356. AI Visual Balance Advisor: sinalizar composições excessivamente cheias ou vazias.
357. AI Shader Assistant: sugerir parâmetros de materiais e efeitos existentes.
358. AI Performance Coach: explicar quais configurações estão comprometendo a fluidez.
359. AI Export Troubleshooter: interpretar relatórios de erros de renderização.
360. AI Template Tagging: catalogar presets por estética, intensidade e complexidade.
361. AI Description Search: localizar efeitos por descrições em linguagem natural.
362. AI Moodboard: agrupar referências estéticas para orientar uma composição.
363. AI Remix Suggestions: recomendar alterações sem modificar o original automaticamente.
364. AI Transition Suggestions: indicar pontos musicais adequados para mudar de cena.
365. AI Low-End Mode: criar uma variante mais leve de uma composição pesada.
366. AI High-End Mode: propor aprimoramentos para dispositivos mais potentes.
367. AI Motion Retargeting: transferir lógica de uma animação para outra forma.
368. AI Palette Extraction: extrair paleta de uma imagem permitida pelo usuário.
369. AI Reference Interpretation: identificar princípios visuais, sem simplesmente copiar formatos.
370. AI Technical Plan: gerar plano incremental de implementação para efeitos complexos.
371. AI Sandbox Preview: testar sugestões numa cópia antes de aplicá-las.
372. AI Explain This Effect: explicar como cada efeito funciona para fins educacionais.
373. AI On-Device Priority: executar inferência local quando viável e oferecer opção de desativação.
374. AI Privacy Dashboard: mostrar quando dados saem do dispositivo e pedir consentimento.
375. AI Editable Output Rule: garantir que resultados gerados possam ser ajustados manualmente.


21. RENDER, ÁUDIO FINAL E QUALIDADE DE ENTREGA
---------------------------------------------------------------------------
376. 720p Quick Draft: exportação rápida para validar efeitos antes do render final.
377. Proxy Preview: prévia com resolução reduzida sem afetar a qualidade final.
378. Region Render Test: renderizar somente um trecho ou área para comparar configurações.
379. Loop Export: exportar visualizações em loop contínuo e emenda limpa.
380. Audio-Only Analysis Export: salvar beatmap e informações musicais sem renderizar vídeo.
381. Image Sequence Export: gerar PNG ou outro formato adequado para pós-produção.
382. Frame Grabber: capturar um frame em alta qualidade como imagem.
383. Cover Art Generator: extrair e compor uma capa a partir da cena do projeto.
384. Custom Aspect Ratios: formatos 16:9, 9:16, 1:1, 4:5 e tamanhos livres compatíveis.
385. Safe Aspect Reframe: preservar elementos essenciais ao mudar proporção.
386. Audio Fade In/Out: controlar entrada e saída do som.
387. Audio Gain & Limiter: ajustes básicos de nível e prevenção de clipping na saída.
388. Audio Trim: selecionar o trecho musical a ser renderizado.
389. Audio Crossfade: transição suave entre trechos ou arquivos sonoros quando disponível.
390. Original Audio Passthrough: evitar recodificação do áudio quando tecnicamente permitido.
391. Export Metadata: incluir título, artista e informações compatíveis com o formato.
392. Export Naming Templates: padrão automático para nomes de arquivos.
393. Safe Export Storage: gerenciar espaço disponível antes e durante a exportação.
394. Export Resume Experimental: retomar etapas de render após interrupção quando a arquitetura permitir.
395. Deterministic Random Seed: manter partículas e ruídos idênticos entre prévia e exportação.
396. Fixed-Timestep Simulation: evitar divergência em físicas e envelopes com FPS variável.
397. Timestamp Auditing: inspecionar PTS/DTS para verificar sincronização audiovisual.
398. Encoder Capability Probe: descobrir recursos de codificação suportados pelo dispositivo.
399. Color Space Handling: tratar conversões de cor e diferenças entre codecs.
400. Export Integrity Check: verificar abertura do arquivo, duração, frames e áudio após o render.


22. INTERFACE PREMIUM, ACESSIBILIDADE E FLUXO NO ANDROID
---------------------------------------------------------------------------
401. Project Dashboard: início com projetos recentes, presets e ações rápidas.
402. First-Launch Tour: apresentar recursos essenciais sem tutoriais longos.
403. Contextual Help: ajuda em cada parâmetro com exemplo visual.
404. Before/After Toggle: comparar estado atual com versão anterior.
405. Split Comparison View: ver duas renderizações lado a lado.
406. Responsive Panel Layout: painéis reconfiguráveis para celulares e tablets.
407. One-Hand Friendly Controls: comandos frequentes ao alcance do polegar.
408. Precision Slider Mode: ajuste fino com gesto de arrastar mais lento.
409. Gesture Undo: desfazer alterações acidentais por gestos.
410. Haptic Beat Feedback: vibração opcional na prévia para sentir os eventos musicais.
411. Reduced Motion Mode: diminuir animações da interface e shakes sensíveis.
412. High Contrast UI: contraste elevado para leitura em telas diversas.
413. Screen Reader Labels: controles acessíveis por leitor de tela.
414. UI Localization: textos traduzíveis sem depender de abreviações obscuras.
415. Default Portuguese-BR UI: experiência natural em português brasileiro, com outros idiomas opcionais.
416. Tablet Creator Mode: editor expandido em telas maiores e orientação paisagem.
417. Project Notes: anotações e decisões registradas dentro do projeto.
418. Project Tags: classificar projetos por estilo, cliente e status.
419. Project Search: localizar projetos, assets e presets rapidamente.
420. Template Demo Player: visualizar templates com música demonstrativa licenciada.
421. Non-Destructive Defaults: mudanças importantes geram versões ou podem ser revertidas.
422. Offline Mode: edição, análise e exportação essenciais sem internet.
423. Permissions Minimalism: pedir acesso somente aos arquivos e recursos necessários.
424. Clear Error Messages: mensagens objetivas com solução sugerida, sem códigos misteriosos.
425. Feedback Capture: registrar bug com reprodução, aparelho e logs anonimizados mediante consentimento.


23. PRESETS, COMUNIDADE, ECOSSISTEMA E INTEROPERABILIDADE
---------------------------------------------------------------------------
426. Preset Signature: identificar origem, versão e compatibilidade de um preset.
427. Preset Dependency List: mostrar assets ou shaders que o preset exige.
428. Preset Import Sandbox: inspecionar presets externos antes de executá-los.
429. Preset Compatibility Preview: informar recursos que serão substituídos ou omitidos.
430. Preset Diff Viewer: comparar parâmetros entre duas versões do mesmo preset.
431. Preset Forking: criar versão própria sem alterar a original.
432. Preset Collections: agrupar templates por estilo ou artista.
433. Preset Rating by Usefulness: avaliações com foco em qualidade e desempenho.
434. Template Challenge Events: desafios criativos da comunidade com regras claras.
435. Creator Attribution: crédito correto ao autor de presets e assets.
436. Community Moderation Tools: denúncia e revisão de conteúdos compartilhados.
437. Collaboration Export Pack: pacote portátil para enviar a outro editor.
438. Cross-Device Project Restore: recuperar projetos em outro aparelho quando sincronização estiver ativa.
439. Desktop Editor Planning: preparar formato de projeto para uma futura versão desktop.
440. Plugin Effect Interface: especificar API segura para novos efeitos no futuro.
441. Open Preset Manifest: documentação aberta do formato interno de preset.
442. Sample Project Gallery: projetos completos que ensinam técnicas avançadas.
443. Community Learning Paths: trilhas de aprendizado sobre animação musical.
444. Theme Packs: pacotes de UI e cores sem modificar o núcleo do app.
445. Export Preset Marketplace: compartilhar perfis de render seguros e validados.
446. Batch Preset Conversion: importar vários presets compatíveis numa única operação.
447. Project Archive Bundle: projeto + assets + fontes licenciadas com manifesto.
448. Asset License Metadata: registrar licença e autoria de materiais importados.
449. Preset Migration Tool: atualizar projetos antigos para versões novas sem perda silenciosa.
450. Compatibility Test Gallery: amostras .viz/ProjectM com diferenças documentadas e autorização de uso.


24. ENGENHARIA DE QUALIDADE E TESTES PROFISSIONAIS
---------------------------------------------------------------------------
451. Golden Frame Tests: comparar frames de referência após alterações no renderer.
452. Audio Sync Unit Tests: verificar eventos em timestamps conhecidos.
453. Beat Sensitivity Benchmarks: testar beats fracos, fortes, comprimidos e com ruído.
454. Silence Stability Tests: confirmar ausência de movimento musical em trechos silenciosos.
455. Variable FPS Tests: comparar animações em 24, 30, 60 FPS e FPS instável.
456. Render-Preview Parity Tests: medir divergência entre prévia e exportação.
457. Audio Codec Test Matrix: verificar MP3, WAV, AAC e outros formatos realmente suportados.
458. Video Encoder Matrix: testar codec, resolução, FPS e dispositivo.
459. Long Song Stress Tests: validar músicas longas e consumo de memória.
460. Heat Soak Tests: avaliar aquecimento sob render prolongado.
461. Low-RAM Device Tests: validar a criação em celulares com pouca memória.
462. GPU Compatibility Tests: verificar shaders em diferentes drivers e GPUs.
463. Orientation Change Tests: proteger o projeto ao girar a tela.
464. Background Interruption Tests: tratar chamadas, bloqueio e troca de app.
465. Storage Exhaustion Tests: recuperação segura quando o armazenamento acaba.
466. Corrupt Asset Recovery: tratar arquivos incompletos sem perder o projeto.
467. Preset Fuzz Testing: testar formatos externos com dados inesperados e malformados.
468. Crash-Free Session Target: acompanhar estabilidade por versão e aparelho.
469. Render Progress Telemetry: observar gargalos sem coletar dados pessoais desnecessários.
470. Performance Baselines: comparar p50/p95 de frame time entre versões.
471. Regression Gates: bloquear release quando falhas críticas reaparecem.
472. Visual Quality Review: avaliação humana de fluidez, beleza e originalidade.
473. Accessibility Acceptance Tests: validar contraste, navegação e redução de movimento.
474. End-to-End Project Tests: criar, salvar, reabrir, editar e exportar projetos.
475. Release Candidate Checklist: checklist obrigatório antes de declarar uma versão pronta.


25. PRODUTO, MONETIZAÇÃO JUSTA, SEGURANÇA E INOVAÇÃO FUTURA
---------------------------------------------------------------------------
476. Free Core Creation: editor básico realmente utilizável, sem bloqueios artificiais.
477. Pro Effects Pack: cobrar apenas por recursos de valor real, com transparência.
478. One-Time Purchase Option: avaliar compra vitalícia além de eventual assinatura.
479. Transparent Feature Limits: mostrar limites de cada plano antes de iniciar um projeto.
480. No Forced Watermark for Owned Exports: política de marca d'água clara e justa.
481. Offline License Grace: evitar bloquear trabalho já criado por quedas temporárias de rede.
482. Creator Commercial License Guide: explicar usos comerciais de efeitos e assets do app.
483. Copyright-Aware Template Packs: usar conteúdo original ou adequadamente licenciado.
484. Privacy-First Analytics: métricas opt-in e minimização de dados coletados.
485. Security Update Policy: corrigir vulnerabilidades e atualizar dependências.
486. Crash Transparency Center: mostrar falhas conhecidas e estado das correções.
487. Public Roadmap: publicar prioridades reais, sem prometer datas irreais.
488. Feature Request Voting: ouvir comunidade sem deixar popularidade destruir a visão do produto.
489. Eterno Creative Challenges: desafios para revelar novas ideias de movimento.
490. Visualizer Education Hub: ensinar áudio, animação, shaders e composição visual.
491. MIDI Controller Experimental: mapear controles físicos a parâmetros em tempo real.
492. OSC Control Experimental: controle de cenas ao vivo em rede local quando seguro.
493. Projection Mapping Experimental: adaptar visualizações a telas e superfícies personalizadas.
494. Multi-Screen Output Experimental: composições distribuídas por várias telas em hardware compatível.
495. Generative Live Sets: sequências visuais que evoluem durante uma apresentação.
496. Music-to-World Experiments: transformar estrutura musical em cenários tridimensionais procedurais.
497. Audio-Reactive Interactive Art: cenas que respondem a toque e música simultaneamente.
498. Eterno Signature Engine: linguagem visual própria reconhecível, construída sobre física, áudio e arte.
499. Creator Plugin SDK Research: investigar futuro kit para desenvolvedores criarem efeitos com APIs seguras.
500. Eterno Studio Creative OS: visão de longo prazo de uma plataforma de criação audiovisual, não apenas um visualizer.


==========================================================================
PARTE III — DIREÇÃO ARTÍSTICA: COMO EU QUERO QUE O ETERNO SEJA SENTIDO
==========================================================================

1) ORELHAS / BARS LATERAIS (REQUISITOS INEGOCIÁVEIS)
- Orelhas não são barras retas de equalizador: devem crescer em arcos e curvas.
- Podem começar perto do centro e evoluir até o desenho/posição natural.
- Não reproduzir literalmente as referências enviadas: interpretar evolução.
- A geometria muda: largura, altura, ponta, inclinação, espessura, curvatura.
- A raiz permanece visualmente coerente; a ponta pode ganhar elasticidade.
- Beat fraco = reação pequena e legível; beat forte = movimento mais expressivo.
- Silêncio = repouso limpo, sem tremores ou pulsos inventados.
- Ataque imediato e retorno orgânico, com amortecimento e sem atrasos.
- Nada excessivamente quadrado, rígido, mecânico, exagerado ou repetitivo.
- O resultado deve funcionar mesmo em músicas comprimidas, ambientes e phonk.

2) ELEMENTO INFERIOR
- Redesign arredondado, elegante, com silhueta coerente com as orelhas.
- Pode respirar, expandir, dobrar, deformar e recuperar sem perder o equilíbrio.
- Sua reação faz parte do mesmo evento musical, mas com resposta própria.
- A composição geral é mais importante que um efeito isolado.

3) CÂMERA E IMPACTO
- Zoom, shake, glow e deformação compartilham o timestamp do mesmo kick.
- Os efeitos podem ter curvas de recuperação distintas, sem perder o ataque.
- Evitar tremores aleatórios, bloom estourado e cortes de composição.
- Ganhar energia gradualmente e respeitar os limites visuais de conforto.

4) PRINCÍPIOS ESTÉTICOS
- Elegância antes de intensidade.
- Movimento orgânico antes de movimento simplesmente grande.
- Precisão antes de ornamentação.
- Controle criativo antes de automação cega.
- Qualidade antes de quantidade de templates.
- Diferença autoral antes de cópia das referências.

5) QUATRO CONCEITOS DE TEMPLATE PARA COMEÇAR
- Minimal Pulse: anel/forma minimalista, reação musical sofisticada.
- Organic Energy: deformações vivas, curvas fluidas e brilho escuro.
- Holographic: materiais translúcidos, tridimensionalidade, luz refinada.
- Luxury Motion: formas fluidas discretas, estética premium e elegante.

==========================================================================
PARTE IV — ARQUITETURA ALVO PARA UMA ENGINE LIMPA
==========================================================================

CAMADA A — DECODIFICAÇÃO E PREPARAÇÃO DO ÁUDIO
  Arquivo -> decode -> PCM/timestamps -> cache opcional.

CAMADA B — FEATURES MUSICAIS
  RMS/envelopes, FFT e bandas, onset/transientes, beats, BPM, eventos.
  Dados com timestamp e confiança, sem amarrar análise ao FPS da tela.

CAMADA C — EVENT BUS MUSICAL
  Cada evento possui tempo, intensidade, tipo e metadados úteis.
  Orelhas, objeto inferior, câmera, luz e partículas consomem o MESMO evento.

CAMADA D — MAPEAMENTO E MODULAÇÃO
  Faixa/fonte -> sensibilidade -> curva -> parâmetros animáveis.
  Permitir limites, offsets, easing, attack/release e múltiplas fontes.

CAMADA E — ANIMAÇÃO/GEOMETRIA DETERMINÍSTICA
  Parâmetros + tempo absoluto -> forma, posição, cor, câmera e efeitos.
  Randomness com seed e simulação temporal controlada quando necessário.

CAMADA F — GPU / COMPOSITOR
  Render pass, materiais, máscaras, pós-processamento e composição final.
  Escalonar qualidade conforme GPU e orçamento de frame.

CAMADA G — EXPORTADOR
  Linha temporal final -> frames -> encoder -> MP4/formatos viáveis.
  Preservar alinhamento entre timestamps de vídeo e áudio.

CAMADA H — TELEMETRIA DE QUALIDADE (LOCAL/OPT-IN)
  FPS, frame time p50/p95, uso de memória, erros, duração de render,
  sync audit e comparações entre versão original e nova.

[v2.0] CAMADA I — LYRICS ENGINE
  Texto (colado, importado, buscado ou transcrito) -> alinhamento palavra a
  palavra -> eventos de texto com timestamp -> efeitos tipográficos.
  As palavras consomem o MESMO Event Bus musical (ênfase no kick, drop etc.).

[v2.0] CAMADA J — INTERFACE / DESIGN SYSTEM
  Tokens visuais, componentes e layouts configuráveis, isolados do render.
  A UI nunca bloqueia a thread de render nem a do áudio.

[v2.0] CAMADA K — RELÓGIO MESTRE
  O tempo do áudio é a fonte única de verdade. Prévia aplica o offset de
  latência do dispositivo de saída; exportação usa tempo absoluto sem offset.

REGRAS DE ENGENHARIA
- Não programar efeitos dependentes do número de frames corridos.
- Não repetir análise pesada de áudio para cada elemento em cada frame.
- Não usar volume total como substituto da detecção de eventos percussivos.
- Não criar processamento de IA em nuvem sem transparência e consentimento.
- Não misturar experimental e estável sem isolamento, testes e fallback.
- Não considerar código compilado como prova de qualidade visual.
- [v2.0] Não fazer chamadas GL fora da thread do contexto.
- [v2.0] Não misturar alpha pré-multiplicado com não pré-multiplicado.
- [v2.0] Não integrar biblioteca ou modelo sem verificar a licença (Parte X).
- [v2.0] Não reescrever o app em outra linguagem/engine sem prova por medição.

==========================================================================
PARTE V — ROADMAP COM ORDEM REALISTA
==========================================================================

FASE 0 — BASELINE E DIAGNÓSTICO (ANTES DE REFAZER)
- Congelar uma versão testada que abra projetos e exporte vídeo.
- Capturar vídeos, frames e medições da implementação atual.
- Escolher 5 a 10 faixas de teste de estilos e intensidades diferentes.
- Identificar o trecho exato que está dessincronizado ou invisível.
- Verificar o pipeline de composição, camadas, alpha, brilho e shaders.
- Documentar contratos existentes antes de substituir módulos.
- [v2.0] Executar a auditoria da Parte XI, começando pela composição preta.
- [v2.0] Criar o mapa da arquitetura real e a baseline de métricas (FPS, p95,
  memória, tempo de export, desvio de sync).

FASE 1 — MOTOR MUSICAL + ORELHAS + ELEMENTO INFERIOR (P0)
- Priorizar 1–20, 21–35, 161–220 e integrações de sync 395–397.
- Garantir ataques sincronizados e recuperação orgânica.
- Entregar apenas as formas e efeitos essenciais, mas com qualidade.
- Testar no Redmi real antes de abrir novas frentes.
- [v2.0] Incluir o Analisador 3.0 essencial (591–593, 597, 601) e o relógio
  mestre (576–581).
- [v2.0] Primeiro template de entrega: Feline Reborn (636).

FASE 2 — QUALIDADE VISUAL EXTRAORDINÁRIA (P1)
- Shader Engine, deformação, iluminação, câmera e 4 templates premium.
- Adicionar ferramentas de inspeção do custo de cada efeito.
- Evitar biblioteca extensa antes de estabilizar os 4 modelos iniciais.
- [v2.0] Efeitos profissionais prioritários: 521, 522, 526–529, 534, 540.
- [v2.0] Templates seguintes, um por vez: 637, 638, 641, 646.

FASE 3 — EXPERIÊNCIA COMPLETA DE EDIÇÃO (P1)
- Interface redesenhada; modo simples e avançado.
- Timeline, keyframes, camadas, curvas, cor e recursos vetoriais.
- Importação de assets e presets com validação/compatibilidade.
- [v2.0] Nova interface e tela inicial (541–565) e Lyrics Studio etapas 1 e 2
  (Parte XII).
- [v2.0] Precomps, adjustment layers, track mattes, graph editor (516–518, 537).

FASE 4 — EXPORTAÇÃO/PRODUTIVIDADE (P1)
- Consolidar perfis de exportação, filas, formatos, backup e projetos.
- 4K/60 FPS apenas em dispositivos com capacidade comprovada.
- [v2.0] Exportação 2.0 (582–590), melhor trecho automático (583, 607).

FASE 5 — EXPANSÃO E INOVAÇÃO (P2)
- IA criativa opcional, 3D avançado, marketplace e comunidade.
- VJ ao vivo, formatos extras e desktop somente após maturidade real.
- [v2.0] Modo Avançado de Reconstrução da Interface (566–575), Lyrics Studio
  etapa 3 (IA local), velocity edit com interpolação (519–520), funções
  inéditas de humanização (606–635).

==========================================================================
PARTE VI — CHECKLIST DE ACEITAÇÃO (O QUE MOSTRAR PARA PROVAR MELHORIA)
==========================================================================

[ ] Orelhas reagem a beats fracos de modo pequeno mas visível.
[ ] Beats fortes provocam resposta consistentemente mais intensa.
[ ] O movimento nasce/retrai com trajetória orgânica, não reta e rígida.
[ ] Ponta/espessura/curvatura mudam de forma contínua e sem glitches.
[ ] Orelhas não viram quadrados idênticos em todos os frames.
[ ] Elemento inferior está arredondado e integrado ao restante.
[ ] Ausência de batida gera repouso coerente.
[ ] Zoom e shake correspondem aos mesmos eventos usados na geometria.
[ ] Eventos simultâneos não duplicam impactos nem causam saturação.
[ ] Preview e exportação exibem movimentos equivalentes nos mesmos tempos.
[ ] MP4 contém áudio correto, duração correta e arquivo reproduzível.
[ ] Cena continua agradável após 3 minutos de observação, sem fadiga.
[ ] Templates não são cópias literais de referências visuais.
[ ] Frame time e memória não regrediram de modo injustificado.
[ ] Projetos antigos abrem sem perda silenciosa de camadas.
[ ] Uma composição pesada oferece modo reduzido em celulares fracos.
[ ] Logs permitem investigar problemas reais sem caçar bugs às cegas.
[ ] O app não perde projetos em caso de interrupção normal do Android.
[ ] [v2.0] A composição .viz de referência não aparece preta; cada camada é visível.
[ ] [v2.0] Desvio prévia × MP4 ≤ 1 frame em todas as faixas de teste.
[ ] [v2.0] Prévia com fone Bluetooth calibrado parece sincronizada ao ouvido.
[ ] [v2.0] Lyrics alinhadas com desvio ≤ 80 ms e dentro das safe zones.
[ ] [v2.0] Tela inicial e editor usam o Design System e ícones próprios.
[ ] [v2.0] Nenhum flash excessivo sem aviso de fotossensibilidade.
[ ] [v2.0] Exportação verificada automaticamente (duração, frames, áudio).

PERFIS DE TESTE SUGERIDOS
A. Kick isolado: silêncio -> kick fraco -> forte -> silêncio.
B. Música lenta e ambiente: dinâmica sutil, sem falso impacto.
C. Phonk/funk/trap: transientes fortes, graves longos e compressão.
D. Música acelerada com hi-hat intenso: verificar detecção equivocada.
E. Trecho com vários drops e pausas: progressão, reveal e retorno.
F. Faixa longa: exportação, consumo de memória e estabilidade térmica.
G. Reabertura de preset .viz: validar cada layer e efeito, sem prometer fidelidade total.
H. [v2.0] Phonk com 808 longo e cowbell: kick separado do sub-bass, sem zoom constante.
I. [v2.0] Faixa com vocal claro: alinhamento automático de lyrics e ênfases.
J. [v2.0] Fone Bluetooth: calibração de latência e sync percebido na prévia.
K. [v2.0] Exportação repetida 5 vezes seguidas: sem vazamento de memória nem queda de qualidade.

REGRAS PARA O CLAUDE / QUALQUER AGENTE DE IMPLEMENTAÇÃO
1. Inventariar arquitetura, arquivos e classes reais antes de modificar.
2. Separar bug de análise musical de bug de desenho e bug de exportação.
3. Preservar uma versão reversível do que já funciona.
4. Implementar em pequenos blocos testáveis, porém sem relatórios vazios.
5. Entregar evidências: código alterado, testes e comportamento observado.
6. Não afirmar que um efeito está perfeito sem testar em dispositivo real.
7. Explicar limitações técnicas e próximas hipóteses com objetividade.
8. Respeitar licenças de bibliotecas, presets, fontes e músicas usadas.
9. Não inventar recursos que as APIs ou o hardware não suportam.
10. A liberdade criativa existe dentro das metas de qualidade e estabilidade.
11. [v2.0] Discordar com argumentos quando uma ideia for ruim ou inviável; nunca concordar só para agradar.
12. [v2.0] Começar pela Parte 0 (prompt operacional) e pela Fase 0.
13. [v2.0] Usar feature flags e fallback para tudo o que for arriscado.
14. [v2.0] Não alterar o repositório em paralelo com outro agente em atividade.
15. [v2.0] Entregar o Relatório de Sessão (Parte 0, seção 0.8) ao fim de cada sessão.

==========================================================================
PARTE VII — REFERÊNCIAS TÉCNICAS PARA PESQUISAR E AVALIAR
==========================================================================

Essentia — análise musical, beats e onsets:
https://essentia.upf.edu/documentation.html

Android Media3 Transformer — operações e exportação de mídia:
https://developer.android.com/media/media3/transformer

ProjectM — motor de visualização com presets e shaders:
https://github.com/projectM-visualizer/projectm

[v2.0] Android MediaCodec — codificação e decodificação de mídia:
https://developer.android.com/reference/android/media/MediaCodec

[v2.0] Oboe — áudio de baixa latência no Android:
https://github.com/google/oboe

[v2.0] Jetpack Compose — interface nativa do Android:
https://developer.android.com/compose

[v2.0] KissFFT — FFT compacta (licença BSD):
https://github.com/mborgerding/kissfft

[v2.0] whisper.cpp — transcrição de fala local:
https://github.com/ggml-org/whisper.cpp

[v2.0] LiteRT (antigo TensorFlow Lite) — inferência no aparelho:
https://ai.google.dev/edge/litert

[v2.0] LRCLIB — banco público de letras sincronizadas (uso opcional, com consentimento):
https://lrclib.net

Lembretes importantes:
- As referências são pontos de partida, não aprovação automática de integração.
- Verificar licença, versões, custos, dependências e suporte real do Android.
- Para o formato .viz/Avee, estudar a compatibilidade de camadas e efeitos,
  sem afirmar que qualquer importação será 100% fiel por padrão.

==========================================================================
PARTE VIII — AS GRANDES VANTAGENS QUE DEVEM DEFINIR O PRODUTO (5 ORIGINAIS + 3 NA v2.0)
==========================================================================

1. BEATSYNC EXTRAORDINARIAMENTE PRECISO.
2. MOVIMENTOS ORGÂNICOS QUE PARECEM VIVOS.
3. TEMPLATES AUTORAIS COM QUALIDADE PROFISSIONAL.
4. LIBERDADE DE CRIAÇÃO SEM INTERFACE CONFUSA.
5. EXPORTAÇÃO CONFIÁVEL MESMO EM CELULARES INTERMEDIÁRIOS.
6. [v2.0] LYRICS AUTOMÁTICAS COM TIPOGRAFIA CINÉTICA DE NÍVEL PROFISSIONAL.
7. [v2.0] PODER DE MOTION DESIGN NO CELULAR, GUIADO PELA MÚSICA.
8. [v2.0] INTERFACE PRÓPRIA, BONITA, HUMANA E PERSONALIZÁVEL.

VISÃO FINAL
O objetivo não é oferecer centenas de botões ou copiar outro aplicativo.
O objetivo é ter uma engine tão boa que até o elemento mais simples pareça
profissional; e, em cima dela, construir a liberdade de um estúdio completo.

O ETERNO STUDIO NÃO DEVE APENAS MOSTRAR A MÚSICA.
DEVE FAZER O USUÁRIO SENTIR A MÚSICA ATRAVÉS DO MOVIMENTO.

==========================================================================
PARTE IX — 150 IDEIAS NOVAS (501–650): LYRICS, EFEITOS PROFISSIONAIS,
INTERFACE, EXPORTAÇÃO 2.0, ANALISADOR 3.0, HUMANIZAÇÃO E TEMPLATES
==========================================================================


26. LYRICS STUDIO — LETRAS AUTOMÁTICAS E TIPOGRAFIA CINÉTICA — P1
---------------------------------------------------------------------------
501. Lyrics Studio: área própria para importar, gerar, sincronizar, estilizar e animar letras.
502. Pipeline automático em 4 etapas: obter texto -> alinhar ao áudio -> segmentar (frase, palavra, sílaba) -> animar, com revisão humana possível em cada etapa.
503. Fontes de texto: colar letra, importar LRC/SRT/TXT, ler letras dos metadados do arquivo e, opcionalmente e com consentimento, buscar letra sincronizada num serviço público (ex.: LRCLIB), respeitando direitos autorais.
504. Transcrição local: reconhecimento de fala no próprio aparelho (ex.: whisper.cpp com modelo pequeno quantizado) quando não houver letra disponível.
505. Isolamento de voz opcional antes da transcrição, para melhorar a precisão em músicas com batida pesada (modelo leve, executado sob demanda, com aviso de tempo e bateria).
506. Alinhamento forçado palavra a palavra: quando o texto já é conhecido, alinhar cada palavra ao áudio em vez de transcrever do zero (mais rápido e mais preciso).
507. Snap de letras ao grid: entradas e saídas das frases podem encaixar em beat, meio beat ou downbeat.
508. Detecção de ad-libs, ecos e backing vocals, com estilo visual secundário (menor, translúcido, deslocado).
509. Lyrics Effect Library (mínimo de 30 efeitos na primeira entrega): typewriter, pop por palavra, slam no kick, blur-in, glitch-in, RGB split, onda, tremor de impacto, preenchimento karaokê, máscara de luz, recorte por forma, flip 3D, escala elástica, desfoque de velocidade, neon, contorno animado, letras caindo com física, explosão em partículas, revelação por scanline, dissolve por ruído, distorção líquida, zoom-through, destaque de palavra-chave, deformação pelo grave, cor pela energia, sombra longa, tipografia em arco, texto orbitando o disco, legenda com caixa estilo rede social, revelação por luz varrendo.
510. Estilos por papel: verso, refrão, ponte, palavra-chave e ad-lib recebem estilos diferentes automaticamente, todos editáveis.
511. Ênfase automática: palavras alinhadas a kicks fortes ou ao drop recebem destaque (tamanho, cor, shake) automaticamente.
512. Layout inteligente 9:16: posicionamento que evita as áreas de botões e legendas do TikTok, Reels e Shorts (safe zones por plataforma).
513. Edição rápida por toque: tocar numa palavra para ajustar tempo, dividir, juntar ou mudar estilo; arrastar bordas na timeline com snap.
514. Tap-to-Sync: ouvir a música e tocar na tela a cada palavra ou frase para sincronizar manualmente quando a automação falhar.
515. Lyrics Cache e exportação: salvar letras sincronizadas no projeto, exportar LRC/SRT/ASS e reutilizar automaticamente em outros projetos com a mesma música.


27. EFEITOS DE MOTION DESIGN PROFISSIONAL (INSPIRADOS NO AFTER EFFECTS, SEM CÓPIA) — P1
---------------------------------------------------------------------------
516. Pré-composições (precomps) com duração, FPS e resolução próprios.
517. Camadas de ajuste (adjustment layers): aplicam efeitos a tudo o que está abaixo.
518. Track mattes: alpha, alpha invertido, luma e luma invertido.
519. Time Remap / Velocity Edit: curva de velocidade de vídeo importado sincronizada aos beats (o "velocity" dos edits de phonk), com presets de rampa.
520. Frame blending e interpolação: mistura simples, por pixel e, em modo experimental, por fluxo óptico para câmera lenta suave.
521. Motion blur por vetores de velocidade, com ângulo de obturador configurável (180° como padrão).
522. Deep Glow próprio: brilho físico multiescala com preservação de cor e falloff natural.
523. Light Sweep / Shine: varredura de luz e raios a partir de máscaras, logos ou texto.
524. Turbulent Displace: deslocamento por ruído fractal, animável e reativo ao áudio.
525. Echo e Posterize Time: ecos temporais e taxa de quadros reduzida estilizada.
526. Flash on Beat: flash branco ou colorido com curva de decaimento e limite de conforto visual.
527. RGB Split / Channel Offset reativo, com direção definida pelo evento musical.
528. Zoom Punch e Impact Frames: zoom rápido + quadro de impacto (inversão, alto contraste) no kick.
529. Shake profissional: posição, rotação e escala com ruído, frequência, amplitude e decaimento; presets "phonk", "cinemático" e "sutil".
530. Blur direcional e radial reativos.
531. Distorção de lente (barril e almofada) animável.
532. Grão de filme, halation e vinheta com controle de intensidade e tamanho.
533. Lens flares procedurais próprios, sem assets de terceiros.
534. Particle System 2.0: emissores por forma, texto, máscara ou envelope de áudio; forças, colisões simples, cor por tempo de vida e rastros.
535. Shape layers vetoriais: trim paths, repeater, offset paths, wiggle paths, cantos arredondados.
536. Expressões seguras: linguagem simples (wiggle, loop, time, beat, energy, linear, ease) executada em sandbox.
537. Graph editor com curvas de valor e de velocidade, easing bezier com alças e presets.
538. Puppet/Mesh Warp: pinos de deformação em imagens e logos, animáveis e reativos.
539. Color grading com rodas lift/gamma/gain, curvas RGB, HSL e LUTs .cube.
540. Pilha de efeitos por camada com ordem visível, liga/desliga, solo e custo estimado (ligado ao 138).


28. INTERFACE NOVA, TELA INICIAL, DESIGN SYSTEM E ÍCONES — P0 / P1
---------------------------------------------------------------------------
541. Eterno Design System: tokens de cor, tipografia, espaçamento, raio, elevação, movimento e haptics, documentados e usados em todo o app.
542. Tela inicial redesenhada: destaque com o último projeto em prévia animada, botão principal "Novo edit", seção "Continuar", templates em destaque com prévia em movimento e atalhos (Importar música, Lyrics, Exportações).
543. Prévias vivas de templates na tela inicial e na galeria, em baixa resolução e pausadas fora da tela para poupar bateria.
544. Iconografia própria: conjunto de ícones vetoriais desenhados para o app (traço consistente, cantos arredondados, versões preenchida e contorno), substituindo ícones genéricos.
545. Ícones animados (Compose/AnimatedVectorDrawable; Lottie ou Rive após verificar licença) para play, exportar, beat, lyrics e gravação.
546. Botões principais com acabamento premium: gradiente sutil, brilho interno e reação ao toque; nada de imagens raster pixeladas — vetores, ou WebP em várias densidades quando inevitável.
547. Tema escuro OLED (preto real) e tema grafite, com cor de destaque configurável.
548. Interface que "respira" com a música: detalhes discretos (barra de progresso, borda do play) pulsam levemente no beat, com opção de desativar.
549. Microinterações com haptics finos e coerentes (tique leve no snap, pulso no beat).
550. Navegação principal em 4 áreas: Início, Criar, Biblioteca e Exportações; editor em tela cheia.
551. Painéis inferiores em estágios no editor: compacto, médio e completo.
552. Canvas com gestos profissionais: pinça, rotação com dois dedos, toque duplo para enquadrar, toque longo para menu radial.
553. Menu radial de ações rápidas no canvas: duplicar, máscara, efeitos, keyframe, apagar.
554. Onboarding de 3 telas com prévia real e escolha de estilo (phonk, ambient, minimal) que personaliza a tela inicial.
555. Estados vazios bonitos e úteis, sem telas pretas ou brancas sem explicação.
556. Carregamento com skeleton e transições compartilhadas entre galeria e editor.
557. Tipografia de UI com fonte de licença aberta (SIL OFL) e hierarquia clara.
558. Linguagem consistente: rótulos claros em português; termos técnicos explicados no toque longo.
559. Tela de exportação com prévia do resultado, estimativa de tempo, tamanho, temperatura e bateria.
560. Central de avisos interna: exportações concluídas, alertas de compatibilidade, dicas.
561. Biblioteca com filtros por estilo, BPM, duração e status.
562. Modo paisagem/tablet com timeline estendida e painéis laterais.
563. Acessibilidade revisada: áreas de toque ≥ 48 dp, contraste AA, leitor de tela, redução de movimento.
564. Ícone do app e splash redesenhados com identidade Eterno (ícone adaptativo e ícone temático do Android 13+).
565. Guia de estilo interno com exemplos de certo e errado para qualquer tela nova.


29. MODO AVANÇADO DE RECONSTRUÇÃO DA INTERFACE — P1
---------------------------------------------------------------------------
566. UI Builder interno: o usuário avançado reorganiza painéis, botões e atalhos do editor por arrastar e soltar.
567. Workspaces salvos por tarefa: Lyrics, Animação, Cor, Exportação.
568. Barra de ferramentas personalizável com comandos favoritos e macros.
569. Painéis flutuantes e encaixáveis em tablets.
570. Reset seguro: sempre há "voltar ao layout padrão".
571. Exportar e importar layouts como arquivo.
572. Controles expostos por template: o autor escolhe quais parâmetros aparecem no modo simples (liga ao 278).
573. Painel de propriedades montável: escolher grupos e ordem.
574. Temas de UI editáveis (cores, densidade, tamanho de fonte) sem afetar o render.
575. Modo Desenvolvedor oculto: overlays de FPS, frame time, eventos de beat, safe areas e logs sobre o canvas.


30. EXPORTAÇÃO E SINCRONIZAÇÃO 2.0 — P0 / P1
---------------------------------------------------------------------------
576. Relógio mestre único: o tempo do áudio é a fonte de verdade para prévia, simulação e exportação.
577. Calibração da latência de saída na prévia (fone com fio, Bluetooth, alto-falante) com teste de toque no beat; a exportação nunca aplica esse offset.
578. Detecção automática do dispositivo de áudio conectado e aplicação do perfil de latência salvo.
579. Exportação pela Surface do encoder com timestamp explícito por frame (presentation time) calculado a partir do tempo absoluto.
580. Áudio na exportação: passthrough quando possível; ao recodificar, AAC com taxa de amostragem correta e compensação do atraso inicial do encoder (priming).
581. Verificação automática pós-exportação: duração de vídeo × áudio, contagem de frames, primeiro e último timestamp e relatório de desvio.
582. Perfis por plataforma com bitrate, FPS e safe zones: TikTok, Reels, Shorts, YouTube e Status do WhatsApp.
583. Exportação do "melhor trecho": o app sugere 15/30/60 s com maior energia ou centrados no drop principal.
584. Exportação de loop perfeito para fundos e papéis de parede animados.
585. Variações na mesma fila: com e sem lyrics, com e sem marca, proporções diferentes.
586. Fila de exportação com prioridade, pausa e retomada segura.
587. Exportação HDR experimental (HEVC 10-bit) em aparelhos compatíveis, com fallback SDR.
588. "Exportar quando carregar": agenda renders pesados para quando o aparelho estiver na tomada e frio.
589. Serviço em primeiro plano com notificação de progresso, seguindo as regras do Android para trabalhos longos.
590. Compartilhamento direto após exportar e abertura do arquivo na galeria.


31. ANALISADOR 3.0 — P0 / P1
---------------------------------------------------------------------------
591. Detecção de onsets por fluxo espectral (com supressão de vibrato tipo superflux) e limiar adaptativo.
592. Beat tracking por programação dinâmica sobre a curva de onsets, com tempo estimado por autocorrelação ou banco de filtros.
593. Detector de kick em banda dedicada (aprox. 40–120 Hz) com análise de ataque, distinguindo o sub-bass contínuo (808 longo do phonk) do impacto.
594. Detector de cowbell e melodias agudas típicas do phonk, mapeáveis a elementos próprios.
595. Detecção de slides/glides de 808 para deformações contínuas, em vez de impactos.
596. Espectrograma e cromagrama visíveis no editor para entender a música.
597. Análise em segundo plano ao importar a música, com progresso e cache persistente por hash do arquivo.
598. Modos de análise: Rápido (prévia), Preciso (exportação) e Manual.
599. Sensibilidade por seção: limiares diferentes para intro, verso e drop, automaticamente.
600. Fontes de modulação expostas: kick, snare, hi-hat, baixo, voz (com stems), RMS, pico, brilho espectral, largura estéreo, fase do beat e compasso.
601. Fase do beat (0–1) como sinal contínuo para animações que antecipam ou acompanham a batida.
602. LFO sincronizado ao BPM (1/4, 1/8, 1/16, tercinas) como fonte de modulação.
603. Gravar automação a partir dos sinais: transformar a resposta do analisador em keyframes editáveis.
604. Relatório de análise: BPM, confiança, número de kicks, drops e seções, exportável em JSON.
605. Benchmarks do analisador com faixas rotuladas (precisão e recall de kicks) para medir melhoria real entre versões.


32. HUMANIZAÇÃO E FUNÇÕES INÉDITAS — P1 / P2
---------------------------------------------------------------------------
606. Assistente com personalidade discreta: dicas curtas e humanas ("o drop está em 0:48 — quer começar o edit nele?").
607. Melhor trecho automático para TikTok: ao importar, o app marca o drop e propõe o recorte.
608. Tap Tempo: tocar na tela junto com a música para corrigir BPM e grid.
609. Performance Capture: gravar movimentos do dedo durante a prévia e convertê-los em keyframes (animação feita ao vivo).
610. Sacudir para variar: sacudir o celular gera uma variação controlada do template (cor, ritmo, intensidade), com desfazer.
611. Paleta da capa: extrair cores da capa do álbum automaticamente.
612. Clima da música: classificar energia e clima localmente e sugerir templates coerentes.
613. Mapa de calor de energia na timeline: a cor da faixa mostra onde estão os momentos fortes.
614. Linha do tempo do projeto: ver e restaurar versões anteriores com miniaturas.
615. "Continuar de onde parei": reabrir no mesmo frame, camada e painel.
616. Proteção contra fotossensibilidade: alerta quando há flashes em excesso e oferece versão segura.
617. Prévia simulada de rede social: sobrepor a interface do feed para ver como o edit vai ficar.
618. Modo Foco: esconde tudo menos canvas e timeline.
619. Diário criativo: notas por projeto com data e capturas.
620. Referência lado a lado: abrir um vídeo de referência ao lado do canvas para estudar ritmo (sem copiar).
621. Biblioteca pessoal de movimentos: salvar comportamentos aprovados e reaplicá-los em qualquer elemento.
622. Estilo pessoal aprendido localmente: o app percebe os ajustes que você sempre faz e propõe como padrão, com opção de desligar.
623. Preset por QR code ou arquivo leve.
624. Modo Ensaio: tocar a música com vibração no beat, sem visual, para sentir a estrutura.
625. Previsão de render: tempo, temperatura e bateria estimados antes de começar.
626. Conclusão de exportação com prévia em loop e ações rápidas.
627. Gerador de miniatura a partir do frame mais forte do drop.
628. Sementes nomeadas ("seed Eterno-07") para reproduzir variações favoritas.
629. Desfazer visual: arrastar uma barra de histórico e ver a cena mudar.
630. Modo apresentação: tocar o projeto em tela cheia com controles ocultos.
631. Papel de parede vivo experimental, reativo à música.
632. Controle pela mídia do fone: pausar e avançar a prévia pelos botões do fone.
633. Atalhos de teclado físico/Bluetooth e suporte a mouse em tablets.
634. "Por que ficou feio?": diagnóstico automático (bloom estourado, elementos cortados, shake excessivo, texto ilegível) com correções sugeridas.
635. Edit em 60 segundos: música -> trecho -> template -> lyrics automáticas -> exportar, num fluxo guiado.


33. TEMPLATES NOVOS DE ÚLTIMA GERAÇÃO — CONCEITOS AUTORAIS — P0 / P1
---------------------------------------------------------------------------
Regra: cada template passa pelo Template Quality Inspector (82) e pelo
checklist da Parte VI, e é autoral. Ordem de produção: Feline Reborn
primeiro; os demais só depois que ele for aprovado no Redmi.
636. Feline Reborn: evolução do Feline aprovado — orelhas novas conforme a Parte III, disco central, dois logos com corte diagonal e impacto forte de phonk.
637. Phonk Impact: zoom punch, impact frames, RGB split e shake cinematográfico compartilhando o mesmo evento.
638. Velocity Night: para vídeo importado, com velocity edit automático nos beats e flash controlado.
639. Black Mirror Liquid: superfície líquida escura que reflete a capa e se rompe nos kicks.
640. Smoke Crown: fumaça 2.5D que forma uma coroa ao redor do disco no drop.
641. Ribbon Halo: fitas luminosas (210) orbitando o disco, espessura controlada pelo grave.
642. Glass Orbit: anéis de vidro iridescente (226) com refração sutil.
643. Ember Storm: brasas com rastros e intensidade pela energia.
644. Chrome Petals: pétalas metálicas procedurais (213) que abrem no drop.
645. Neon Tendrils: filamentos (214) que nascem das orelhas nos transientes.
646. Monolith: minimalismo extremo — um único elemento, tipografia forte e luz precisa.
647. Signal Lost: glitch elegante com scanlines e falhas sincronizadas, sem poluição.
648. Aurora Pulse: gradient mesh (337) com ondas suaves para ambient e slowed.
649. Lyric Cinema: template centrado em lyrics, com tipografia cinética e câmera.
650. Duo Logo Cut 2.0: evolução dos dois logos alternando, com cortes diagonais, máscaras animadas e transições no beat.


==========================================================================
PARTE X — STACK TÉCNICA RECOMENDADA E UPGRADES DE MOTORES
==========================================================================
Recomendações iniciais. O modelo deve validá-las com medições no Redmi e
pode contestá-las com argumentos (Parte 0, seção 0.6).

X.1 LINGUAGENS
- Kotlin continua como linguagem principal (app, UI, orquestração).
- C++17/20 via NDK para: DSP (FFT, onsets, beat tracking), simulações
  pesadas e parser .viz, se houver gargalo medido. JNI fina, com buffers
  diretos e sem cópias desnecessárias.
- GLSL ES 3.00 (e 3.10 onde houver compute shaders) para os shaders.
- Não migrar para Flutter, Unity ou React Native.

X.2 GRÁFICOS
- Base: OpenGL ES 3.0 (máxima compatibilidade) atrás de uma camada de
  abstração de render (ex.: RenderDevice), permitindo outros backends.
- Upgrade P1: caminhos opcionais ES 3.1/3.2 (compute shaders para
  partículas na GPU, blur, histogramas), detectados em tempo de execução,
  com fallback 3.0.
- P2 (pesquisa): backend Vulkan atrás da mesma abstração, somente se
  medições mostrarem ganho real.
- Render interno em FBO de meia precisão (RGBA16F) quando suportado, para
  bloom e glow sem banding; tonemapping para SDR na saída.
- Alpha pré-multiplicado de ponta a ponta, para evitar bordas escuras e
  composições pretas.
- Preservar o motor Aura como caminho de referência.

X.3 ÁUDIO
- Decodificação: MediaExtractor + MediaCodec -> PCM float, uma única vez,
  com cache.
- Reprodução: Media3/ExoPlayer ou Oboe; a posição de reprodução é o relógio
  da prévia.
- FFT: implementação própria ou biblioteca permissiva (ex.: KissFFT, PFFFT —
  licenças BSD; confirmar).
- Beat tracking: implementação própria (fluxo espectral + programação
  dinâmica). Essentia (AGPL-3.0) e aubio (GPL-3.0) servem como referência de
  estudo; integrá-las obriga o app a seguir essas licenças — decisão do
  fundador.

X.4 EXPORTAÇÃO
- Manter MediaCodec com Surface de entrada + EGL
  (eglPresentationTimeANDROID) + MediaMuxer: controle total dos timestamps.
- Avaliar Media3 Transformer para transcodificação, cortes e composição de
  vídeo importado (velocity edit), não necessariamente para o render
  principal.
- Encoder Capability Probe via MediaCodecList / VideoCapabilities.

X.5 INTERFACE
- Jetpack Compose + Material 3 como base técnica, com o Eterno Design
  System por cima (a identidade visual é própria, não "cara de Material").
- Ícones vetoriais próprios; animações nativas do Compose/AVD; Lottie
  (Apache-2.0) ou Rive (runtime MIT) apenas após avaliação.
- Fontes de licença aberta (SIL OFL).

X.6 IA E ML LOCAL (P2)
- Runtime: LiteRT (antigo TensorFlow Lite) ou ONNX Runtime Mobile; avaliar
  tamanho, velocidade, consumo e licença dos modelos.
- Transcrição: whisper.cpp (MIT) com modelo pequeno quantizado; confirmar a
  licença dos pesos.
- Separação de voz: avaliar modelos leves; nunca obrigatória.

X.7 LICENÇAS — TABELA DE ATENÇÃO
- Preferidas: Apache-2.0, MIT, BSD, Zlib, SIL OFL.
- Copyleft (exige decisão explícita): LGPL (ex.: projectM), GPL (ex.:
  aubio), AGPL (ex.: Essentia).
- Letras de música são protegidas por direitos autorais: uso pessoal é uma
  coisa; publicar ou distribuir letras é outra.
- Músicas de demonstração em templates precisam de licença.


==========================================================================
PARTE XI — AUDITORIA DE BUGS E CORREÇÕES PRIORITÁRIAS
==========================================================================

XI.1 COMPOSIÇÃO QUASE TODA PRETA (5.5.5) — HIPÓTESES A VERIFICAR EM ORDEM
 1. FBO sem clear correto, ou clear com alpha 0 seguido de blend que zera a
    cor.
 2. Mistura de alpha pré-multiplicado e não pré-multiplicado (função de
    blend incorreta).
 3. Texturas não carregadas ou não ligadas (unidade errada, mipmap
    incompleto, wrap inválido, upload fora da thread GL).
 4. Ordem/z das camadas invertida, ou camada de fundo cobrindo tudo.
 5. Máscaras/stencil aplicadas ao contrário (a branch atual mexe em masks).
 6. Posição de track, viewport ou escala fora da tela (conversão errada das
    coordenadas .viz).
 7. Cores em escala errada (0–255 tratado como 0–1) ou ordem de canais
    trocada (ARGB × RGBA).
 8. Opacidade ou visibilidade do .viz interpretada como 0.
 9. Shader com erro de compilação silencioso (verificar
    glGetShaderInfoLog / glGetProgramInfoLog e glGetError).
10. Gamma/sRGB aplicado duas vezes, escurecendo a saída.
MÉTODO: renderizar camada por camada (solo), capturar o FBO de cada passe
(glReadPixels) e comparar com a referência do Avee. Registrar qual passe
"zera" a imagem.

XI.2 OUTRAS VERIFICAÇÕES OBRIGATÓRIAS
- Vazamento de texturas, FBOs e encoders em exportações repetidas.
- Nenhuma chamada GL fora da thread do contexto; encoder sempre liberado em
  caso de erro.
- Rotação de tela e morte do processo: estado restaurado.
- MP3 com taxa variável (VBR) e duração imprecisa.
- Projetos com assets ausentes.
- Animações dependentes de FPS (prévia × exportação com FPS diferentes).
- Duplicação de impactos quando eventos coincidem.
- Consumo de memória em músicas longas.

XI.3 SAÍDA ESPERADA
Lista priorizada (crítico, alto, médio, baixo) com causa provável,
evidência, correção proposta e teste que comprova a correção.


==========================================================================
PARTE XII — PLANO DE ENTREGA: LYRICS STUDIO E NOVA INTERFACE
==========================================================================

XII.1 LYRICS STUDIO — ENTREGA EM 3 ETAPAS
Etapa 1 (base, sem IA): Lyrics Timeline (301), importação LRC/SRT/TXT
(325), colar letra, Tap-to-Sync (514), snap ao grid (507), 10 efeitos
essenciais (509), safe zones (512), exportação no MP4.
Etapa 2 (automação): alinhamento forçado palavra a palavra (506), estilos
por papel (510), ênfase automática (511), biblioteca com 30+ efeitos
(509), cache (515).
Etapa 3 (IA local opcional): transcrição local (504), isolamento de voz
(505), detecção de ad-libs (508), busca opcional de letra sincronizada com
consentimento (503).
Critérios de aceite: desvio palavra × áudio ≤ 80 ms após alinhamento;
nenhuma palavra fora da safe zone; texto legível (324) em todos os
templates; prévia e exportação idênticas.

XII.2 NOVA INTERFACE — ENTREGA EM 3 ETAPAS
Etapa 1: Eterno Design System (541), ícones próprios (544), tela inicial
nova (542), tema OLED (547), estados vazios (555), mensagens de erro claras
(424).
Etapa 2: editor com painéis em estágios (551), gestos e menu radial
(552–553), modo simples × avançado (99–100), tela de exportação nova (559).
Etapa 3: Modo Avançado de Reconstrução da Interface (566–575), workspaces,
tablet (562), onboarding (554).
Critérios de aceite: nenhuma regressão de FPS no editor; toda ação
principal alcançável com uma mão; contraste AA; teste com leitor de tela
nas telas principais.


complemento: # ADENDO TÉCNICO — ETERNO STUDIO
## RECONSTRUÇÃO DEFINITIVA DO TEMPLATE ORGÂNICO, ORELHAS, GEOMETRIA E SINCRONIZAÇÃO MUSICAL

**PRIORIDADE: P0 — CRÍTICA**

**STATUS: REFORMULAÇÃO PROFUNDA NECESSÁRIA**

Claude, este documento complementa o planejamento principal do Eterno Studio, mas trata de um problema específico que precisa receber atenção prioritária.

O template atual continua distante do nível profissional que estamos buscando. As animações são rígidas, os elementos parecem artificiais e a resposta aos beats não transmite a energia real da música.

Não quero pequenos ajustes de escala, mudanças superficiais na geometria ou novos efeitos aplicados sobre uma estrutura inadequada.

**Quero reconstruir a lógica visual e comportamental desse template.**

Você tem liberdade para modificar a estrutura interna e a direção artística, desde que preserve a estabilidade do aplicativo.

---

## 1. OBJETIVO PRINCIPAL

Criar uma composição audiovisual orgânica na qual todos os elementos pareçam vivos e respondam de maneira natural, inteligente e sincronizada à música.

O resultado precisa transmitir:

- Fluidez.
- Elasticidade.
- Profundidade.
- Harmonia visual.
- Precisão rítmica.
- Originalidade.
- Movimento natural.
- Intensidade proporcional.
- Qualidade profissional.

A composição não deve parecer um conjunto de barras de equalizador.

Ela precisa transmitir a sensação de que a própria música está moldando os objetos.

## 2. RECONSTRUÇÃO DAS ORELHAS (BARS LATERAIS)

As orelhas são elementos visuais centrais deste template.

Atualmente, apresentam rigidez excessiva, movimentos lineares, pouca variedade geométrica e respostas musicais artificiais.

Quero um novo sistema de geometria dinâmica.

### 2.1 — Movimento e evolução

As orelhas não devem simplesmente crescer verticalmente em linha reta.

Elas devem evoluir de maneira orgânica.

Uma possível sequência:

1. A música apresenta um evento rítmico.
2. A orelha começa a surgir ou se expandir a partir de sua região de origem.
3. Sua geometria cresce seguindo uma trajetória curva.
4. A largura, a altura e a inclinação evoluem progressivamente.
5. Sua extremidade acompanha a força do movimento.
6. A forma atinge a expansão correspondente à intensidade musical.
7. Após o impacto, recupera seu estado de repouso de maneira suave e natural.

O movimento pode começar mais próximo do centro da composição e evoluir até uma posição lateral.

Entretanto, essa sequência é apenas uma referência conceitual. Você pode criar uma solução mais elegante.

### 2.2 — Geometria dinâmica

A forma da orelha não pode permanecer idêntica durante toda a animação.

Implemente parâmetros independentes para:


```
