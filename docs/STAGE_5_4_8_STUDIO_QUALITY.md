# Eterno Studio 5.4.8 — Crimson + Studio Quality (DRAFT)

**Base:** 5.4.7 `feat/5.4.7-crimson-aveestyle`. **Branch de QA:** `feat/5.4.8-crimson-studio-quality`.

## Por que essa atualização existe

A 5.4.7 compilou e exportou, mas o usuário testou e relatou:
- O visual não parecia o vídeo do Avee: faltavam as **faixas/barras externas grandes**, camadas fluidas, partículas, fundo com profundidade, glow e identidade sofisticada.
- A logo/texto não seguia necessariamente a cor escolhida.
- Templates e editores precisavam evoluir até uma personalização detalhada; Aura e presets simples devem continuar como ponto de partida.
- MP4 oferece poucas resoluções/formatos e há dúvidas de qualidade de pixels e fidelidade à prévia.

O parecer do Claude sobre a 5.4.5 (não uma medição real do Redmi) priorizou:
1. Não deixar o encoder produzir contêiner 2K com raster inferior de FBO 900px.
2. Manter proteção da desserialização e versões antigas.
3. Conservar o BeatSync/FFT PCM determinísticos e comparar prévia/exportação.
4. Desenvolver componentes modulares e fazer medições reais antes de aumentar a complexidade.

## O que está implementado nesta branch

### Crimson
- Refeito apenas seu shader `CrimsonAveeShader.kt`, sem reescrever Aura: anel FFT, arcos superiores, **dois fluxos externos mais amplos** com camadas (edge, ribbons, halo, ghost), eco após kick, smoke/radial rays/particles programáticas.
- Agora não desenha barras legadas por cima do shader.
- `CrimsonControls` possui oito parâmetros independentes para anel, volume/largura de barras, fitas, partículas, atmosfera, logo e ripple.
- Inspector na aba **Visual** (simples + avançado) com sliders funcionais, persistido no JSON v3; a ordem dos presets base está mantida.
- Textura do texto/logo/cronômetro é recolorida no `TITLE_FS` usando `artPalette().middle`, sem vermelho fixo; inclui halo barato em 4 amostras nas bordas do logo.
- Logo continua selecionável via Android OpenDocument e URI persistida; o próprio arquivo precisa continuar acessível.

### Editor
- Acesso rápido na parte superior: Visual, Camadas, Logo/Texto e Prévia sem cobrir o canvas.
- Seletor de canvas 9:16, 1:1 e 16:9.
- Os componentes Aura e Crimson continuam com o mesmo mecanismo de áudio/exports. O editor ainda **não** é um editor de grafos capaz de criar todas as 22 composições do Avee.

### Exportação
- Novos formatos: vertical 480p/720p/1080p/2K/4K; quadrado 720p/1080p/1440p; paisagem 720p/1080p/2K/4K.
- Encoder H.264/AVC por padrão e HEVC opcional, **somente se o aparelho aceitar** dimensão, FPS e bitrate com input Surface.
- Qualidade por bitrate: Compacto/Equilibrado/Alta/Máxima; opção avançada para bitrate manual (6/12/20/36/60/90 Mbps).
- O exportador não troca a opção de resolução/fps/codec silenciosamente. Se o encoder ou a memória GPU não suportarem, mostra erro em vez de gerar qualidade artificial.
- O renderer compartilha a mesma cena e funções de tempo. Não força `HIGH` na exportação se o editor usa outra qualidade; continua renderizando **na resolução nativa** selecionada.
- Não usa mais o limite 900px por eixo do renderer legado durante exportações; preserva a proporção (aspect ratio) e valida que o FBO foi criado no tamanho exato.
- H.264 + AAC / MP4 permanece padrão compatível. HEVC tem compatibilidade de reprodução/distribuição diferente e deve ser validado separadamente.

## Ainda NÃO significa fidelidade de 99–100% ao Avee

O .viz fornecido tem `scene.json` v10 com **22 composições**, incluindo 6 Bars/Segments com forma circular, várias imagens, emissores de partículas, blur, RGB Split, Motion Blur, Edge e Mirror. O vídeo mostra faixas fluidas de grande amplitude e alternância entre logo/marca e nome. Esta versão é uma interpretação GPU com elementos correspondentes, **não um conversor do .viz** nem equivalência exata de todos os efeitos e blend modes. O CGI/frame comparativo no Redmi é obrigatório antes de qualquer porcentagem de fidelidade.

O código evita copiar shaders proprietários. Referências públicas e técnicas open source devem respeitar licença, autoria e permissão.

## Plano técnico rumo ao nível de edição do Avee

**P0 — primeiro concluir QA 5.4.8**
- Medir frame CPU p50/p95/p99, monitoramento GPU/temperatura, riscos de 2K e 4K.
- Comparar frames da música nos mesmos timestamps entre Avee, editor Eterno e MP4 exportado.
- Confirmar barras externas claramente visíveis, controle independente, partículas e logo tint em diferentes HEX/paletas.
- Verificar 9:16, 1:1, 16:9; salvar/reabrir e backup v3; regressão Aura, Prism, Flame, Chrome e legacy.
- Verificar encoder suporta HEVC, 4K e FPS sem travamentos; retomar 1080p quando não suportar.

**P1 — próxima arquitetura**
- Um verdadeiro `SceneGraph` editável e reutilizável, com `LayerRenderer` por componente: SpectrumRing, OuterBars, FluidRibbon, Particles, Image/Logo, Text/Timer, Glow/Blur, Camera.
- Áudio por componente (sub/bass/mid/high/kick) com resposta, attack/release, mapeamento, máscaras, ordem e blend mode.
- Assets reais/links locais com políticas de import/export e falhas legíveis; opção de começar do zero e modelos de alta qualidade.
- Possível leitor de propriedades do .viz fornecido, sem exigir importar executáveis/efeitos proprietários.

**P2 — depois de estabilidade e testes**
- Pipeline de export mais eficiente com perfis por hardware, diagnósticos GPU e possíveis otimizações FBO/pooling.
- Suporte a mais formatos/codecs apenas onde hardware e licenças permitirem.
- Biblioteca de templates avançados de excelência e export de projetos editáveis.

## Checklist no Redmi

1. Faça backup JSON externo. **Não desinstale a Beta anterior**, nem o 5.3 estável.
2. Instale apenas APK Beta persistentemente assinado com versionCode incrementado.
3. No novo projeto Crimson, teste barras com `Barras externas = 200%` e `Ondas fluidas = 200%`, alternando com 0%. A mudança deve aparecer na prévia e no MP4.
4. Mude cor para azul, verde e sólido; **inclusive logo, texto, contador, fundo e partículas** devem responder. Importe PNG transparente.
5. Verifique alternância logo/nome e cronômetro com seek/pausa em tempos exatos.
6. Exporte mesmo trecho: 1080p30 H.264, 2K30 H.264, depois H.265 (se disponível). Compare detalhe, corte, sincronismo e duração. 4K só se o seletor permitir, com teste curto.
7. Em Avançado, confira camadas, posição, escala, efeitos e keyframes; garantir sem regressão de projetos e backups v3.
8. Se fundo preto, coletar `EternoCrimson`, `EternoGPU`; se codec falhar, coletar mensagem do exportador e configuração.
9. Só fazer merge após CI e checklist do aparelho. Até então manter **DRAFT**.
