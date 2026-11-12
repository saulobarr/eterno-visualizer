# Eterno Studio 5.4.6 — Aura Foundation (Beta experimental)

**Base:** `feat/5.4.5-visual-polish`, versãoCode 18, aprovada no Redmi.
**Ramo de desenvolvimento:** `feat/5.4.6-aura-foundation`.
**Novo versionCode:** 19; APK Beta mantém **`com.eterno.visualizer.beta`** e assinatura persistente via GitHub Actions.

## Motivação

Parecer técnico independente apontou:
1. `VisualizerProjectStore.deserialize` podia devolver `VisualizerSettings()` em erro, arriscando sobrescrever automaticamente um projeto que contenha um enum de cena desconhecido.
2. `EternoGpuRenderer.rebuildTargets` limita cena a 900 px por dimensão de forma independente; no export 9:16 isso pode produzir um buffer quadrado e depois escalar para vídeo vertical.
3. Criar o **Aura** em caminho independente, com detecção musical PCM já existente e output determinístico por tempo de mídia, sem degradar a 5.4.5.

## Entregas no código

- **Proteção da persistência**: o JSON v3 permanece v3, sem migração destrutiva; enum de cena desconhecido, versão diferente de 3 ou JSON inválido interrompem a leitura, sem abrir um projeto falso com presets padrão. `StudioProjectLibrary.open` devolve `null` e o editor não entra no projeto; o snapshot antigo permanece. Enum de paleta, estilo, shake e qualidade usa fallback por campo. O `load` legado mantém fallback para o visual ativo isolado.
- **Aura Signature v1**: `StudioScene.AURA` e `StudioPreset.AURA` com identidade lilás/ciano, projeto pronto em Estilos e na aba Visual. Novo shader GLSL ES 3.0 **original** em `AuraSignatureShader.kt`: núcleo de energia, anel orgânico contínuo que usa **64 bandas espectrais**, halo suave e onda de choque a partir da idade do kick. Sem cópias de presets, logos, vídeos nem shaders proprietários. Nenhum recurso baixado ou extraído de `.viz`.
- **Features determinísticas**: `AuraFeatureSampler` resume seis bandas (sub, bass, lowMid, mid, high, air), loud e centroid sem alocar no loop de 64 pontos. Aproveita as bandas PCM e a suavização stateless já disponíveis no renderer quando a análise termina.
- **Caminho GL isolado**: o novo shader compila **somente na primeira vez que Aura é usado**, não ao abrir outras cenas. Erro do driver faz fallback para fundo escuro **sem travar as cenas legadas**. No Canvas continua disponível o estilo RING simples caso GPU seja desativada; a Signature é projetada para GPU.
- **Aspect ratio**: Aura usa `AuraTargetSizing`, escala uniforme, limite por perfil para a **prévia** (ECO até 960, BAL até 1280, HIGH até 1600 no maior lado) e resolução nativa no **export offline** quando disponível. Os FBOs existentes das outras cenas continuam intactos. Logs `EternoGPU: Aura FBO WxH, viewport WxH` permitem verificar dimensões.
- **Perfil de desempenho**: HUD opcional mostra FPS e CPU draw p50/p95/p99, não tempos GPU. Não há números medidos ou promessas de desempenho antes do QA Redmi.
- **Testes JUnit**: novas verificações de round-trip Aura, compatibilidade de snapshots v3 antigos, fail-closed em cena/version inválidas, resumo espectral de silêncio/frequências, determinismo do sampler, validação das proporções e estrutura do shader.

## O que NÃO foi alterado

`BeatSyncCore`, `BeatSyncSession`, `BeatSyncDecoder`, exportador H.264/AAC, `StudioBackupFormat`, `CompositionModel`, `AudioVisualizer` e assinatura persistente. Versão 5.3 estável e pacote Alpha seguem separados. Renderização de outras cenas preserva o FBO legado e seu estilo anterior.

## Riscos e limitações reais

- **Shader precisa ser validado em hardware**: CI JUnit compila Kotlin/APK, mas não executa GLSL no Redmi. Em driver incompatível Aura pode exibir apenas fundo escuro; os demais presets devem continuar operando.
- **FBO full-resolution para Aura exige mais GPU/memória**; o fallback do framebuffer desliga bloom se não for compatível, sem alterar outros presets. Medir desempenho e temperatura.
- A qualidade de pixel do Aura em 2K ainda não foi comprovada por comparação visual; contêiner MP4 de 1440x2560 não prova que os detalhes foram rasterizados nessa resolução.
- **Aura v1 é apenas o CORE**: múltiplos ecos, partículas sofisticadas, AudioMap personalizável e sistemas de filamentos/água/fogo ficam para futuras versões, depois de medições.
- Paridade prévia/exportação deve ser avaliada com **mesmo tempo musical**; perfis variam a resolução dos efeitos. Ainda não há teste SSIM automatizado.
- Código de renderização usa apenas PCM quando BeatSync READY. Se análise falhar, há fallback legado para a prévia; export continua exigindo timeline pronta.
- Modelo de parâmetros Aura v1 reaproveita parâmetros existentes; não aumenta versão do JSON e não inventa novo formato de backup. Isso conserva projetos antigos.

## QA obrigatório no Redmi

**Antes:** exportar backup JSON e guardar fora do app; não desinstalar Beta 5.4.5.

1. Instale APK Beta v19 **por cima** da v18. Abra os projetos antigos e confira seus visuais, cores HEX, camadas, keyframes, áudio e edição. Salvar/reabrir.
2. Biblioteca > Estilos > **Aura · Signature**. Aplicar a um novo projeto, vincular música e esperar BeatSync READY.
3. Verificar visual **orgânico, contínuo e sem barras clássicas**, núcleo respirando, halo e reação ao kick (inclusive buscar/pausar). Testar 9:16 e 1:1.
4. Ir em **Projeto > Avançado > Mostrar diagnóstico**, anotar FPS e p50/p95/p99 após ao menos 1 minuto; comparar Aura e Prism Orb na mesma música/qualidade. Relatar se esquenta.
5. Alterar cor por HEX, sensibilidade, fluidez, glow, kick; salvar, reabrir e verificar persistência do AURA. Alternar para outra cena e voltar.
6. Exportar prévia rápida 5s com áudio e MP4 completo 30-60s em 1080p; comparar frame com preview. Depois tentar 2K/30 FPS e verificar se há deformação, banding ou lentidão.
7. Exportar backup, restaurá-lo sem apagar projetos e revincular faixa em projeto restaurado.
8. Se o Aura ficar preto: enviar print e, se possível, Logcat filtrado por `EternoAura` e `EternoGPU`. Não apagar dados.
9. Verificar que Chrome Pulse, Tidal Flow, Flame Reactor e Prism Orb continuam funcionando e exportando como antes.

## Próximo passo após QA

Aura Polish: eco via amostragem temporal, filamentos mais elaborados, partículas e granularidade de parâmetros. **Só avançar** quando o projeto no Redmi tiver integridade e a exportação estiver estável.
