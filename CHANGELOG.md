# Changelog — Eterno Studio

Mudanças técnicas registradas em ordem cronológica, separando código, CI e teste real no dispositivo.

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
