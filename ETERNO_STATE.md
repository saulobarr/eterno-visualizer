# ETERNO_STATE — registro contínuo do projeto

**Atualizado:** 2026-11-12. **Fase ativa:** Fase 7 — versão candidata em validação, CI verde do código e testes de aparelho pendentes.

## Base da fase
- Repositório: `saulobarr/eterno-visualizer`; `main` é antiga (5.3).
- Base de desenvolvimento real: commit `012b4915492d22462a32df52668ab846b0b888c9`, branch `fix/5.6.2-particles-shader-and-viz-parity`, PR #20.
- Base de versão: `0.5.6.2-viz-particles-fix` / versionCode 31.
- CI da base: **sucesso**, GitHub Actions run `43311671424`.
- Teste em Redmi da correção 5.6.2: **não confirmado**. Não declarar quadro final `.viz` corrigido.

## Decisões vinculantes
1. Preservar `VisualizerProjectStore`, `active_visual`, backups, Aura, prévia e MP4.
2. Sem merge automático de fase; exige workflow verde, testes e resumo explícito.
3. Sem alocações por quadro nas próximas alterações de loops críticos.
4. Textos de UI novos em `res/values/strings.xml`, com tradução pt-BR por padrão.
5. Wrapper Gradle 8.14.2 oficial e SHA-256 verificado; Gradle em CI deve usar `./gradlew`.
6. Projetos `.viz` preservados integralmente; renderizador experimental não é idêntico ao Avee.
7. Código aberto de terceiros somente com licença verificada e atribuição.

## Escopo atual — Fase 0
- Criar README útil, CHANGELOG e este estado.
- Integrar Gradle Wrapper Gradle 8.9 verificado e migrar build CI para `./gradlew`.
- Introduzir recursos Android pt-BR e ícone adaptativo sem alterar o comportamento de edição.
- Planejar migração de pacotes, preservando builds; a movimentação de código funcional é incremental.
- Reavaliar proteção de JUnit; piso conservador só após contagem comprovada no CI.

## Pendências / testes de aceite
- [x] Wrapper oficial versionado (JAR + scripts + properties), gerado por Gradle 8.9 e SHA-256 validado no GitHub Actions.
- [ ] CI executa o Wrapper, produz APK e relatórios JUnit sem falhas.
- [x] README/CHANGELOG/STATE publicados.
- [x] Recursos Android e ícone compilam na CI verde (run 43323299671).
- [ ] Avaliar ícone e textos visualmente no Redmi; migração completa de UI continua pendente.
- [ ] Conferir abertura do projeto 5.3 / 5.6 e assinatura Beta no Redmi.
- [x] Primeira migração de geometria para `render/` (compilação ainda precisa ser validada).
- [ ] Prosseguir migração dos demais pacotes apenas com CI verde.

## Progresso da compilação
- Build baseado no wrapper, verificação SHA, relatórios JUnit e APK: CI **sucesso** no run 43323299671.
- Migração inicial de títulos/ações do painel de composições para strings.xml: nova alteração exige reconfirmação na CI.

## Próximo passo
Wrapper gerado e verificado. Workflow alterado para `./gradlew` e bootstrap transitório removido. Validar agora a CI e conferir abertura/compatibilidade no Redmi antes de encerrar a Fase 0.

## Riscos conhecidos fora do escopo
- O compositor `.viz` ainda não foi confirmado visualmente após a correção de `uSpriteKind`.
- Alguns efeitos e assets Avee não têm renderização fiel.
- Tempos p50/p95 de GPU, temperatura e sincronização medidos no Redmi permanecem desconhecidos.


## Fase 1 — resultado desta entrega
- Base: branch `phase-0-v2-infra-foundation` (commit `5b50134`), CI verde `43324079735`.
- Branch: `phase-1-v2-native-render-geometry`. CI verde `43325766786` (testes e APK).
- `EternoGpuPreview.kt`: geometria passa a crescer sob demanda, com staging FloatBuffer direto redimensionado somente quando necessário, em vez do teto fixo de 100 mil floats.
- Limite explícito de 1.572.864 floats para proteger dispositivos fracos; qualquer vértice além desse limite é contabilizado no HUD (sem descarte silencioso).
- `render/GeometryBufferPlanner.kt` + três testes unitários (crescimento, limite, entradas inválidas).
- Já existiam alvos nativos na exportação (`AuraTargetSizing`) e pool de FBO no compositor `.viz`, preservados.
- Não implementado nesta entrega: instanced rendering, biblioteca genérica de pós-processamento de Fase 2, comparação raster de linhas de 1 px no Redmi, p50/p95 GPU e testes de longa duração.
- **Nenhum teste de aparelho declarado.** A nitidez real 2K ainda requer inspeção visual no Redmi.
- Próximo: Fase 2, ampliar catálogo de efeitos mantendo modelos antigos, serialização e ordenação; não atualizar `main` automaticamente.

## Fase 2 — marco intermediário de implementação
- Branch: phase-2-v2-deterministic-effects-core, base na Fase 1.
- CI verde no commit 91399a9 (GitHub Actions #380): testes e APK.
- RANDOMDISPLACEMENT: ruído suave e determinístico por semente, elemento e tempo de mídia, com controles existentes de reatividade, posição, escala e opacidade.
- 15 pós-efeitos GLSL ES 3.0: Blur, RGB Split, Motion Blur direcional, Mirror, Color Correction, Twirl, Liquify, Kaleidoscope, Zoom Blur, Pixel, Edge, God Rays, Spherify, Curve, Bulge/Pinch.
- FBO ping-pong entre cena e scratch sob demanda; falhas contabilizadas no HUD.
- Máximo de 32 efeitos por composição com serialização v3 compatível; novos testes JVM de catálogo, compatibilidade e determinismo.
- Nenhuma biblioteca nova incorporada; implementação própria. GL Transitions (MIT) continua somente candidato à Fase 3.
- NÃO É O ACEITE COMPLETO DA FASE 2. Faltam itens de elemento 3D, parametrização específica, testes visuais e prova de fidelidade dos projetos .viz.
- Riscos: GPU de entrada pode ficar sem memória no scratch FBO nativo em 2K; medir imagem e desempenho no Redmi antes do merge.
- Próximo: mapear os 11 elementos oficiais, testar efeitos em aparelho e avançar para transições/templates apenas após os critérios relevantes.

## Fase 2 — avanço do catálogo de elementos (CI #385)
- Todas as 11 famílias de elemento foram declaradas com IDs estáveis, `StudioElement` e serialização v3, incluindo BOX3D (rótulo 3DBOX).
- Elementos visuais TEXT, IMAGE, APPLOGO, STATTEXT, BARS, PARTICLES, BOX3D e FOV têm renderização nativa inicial integrada no compositor; structural COMPOSITION/AUDIOPROVIDER/DUMMYELEMENT não devem desenhar pixels.
- FOV faz deformação de perspectiva bidimensional (não promete depth buffer completo). BOX3D faz projeção geométrica 3D de wireframe; não é instancing.
- Editor expõe inclusão, ordenação, edição, seleção e exclusão de elementos, texto personalizado, imagens via SAF com persistência de leitura.
- Efeitos/elementos adicionais podem ser sobrepostos a .viz importado sem reintroduzir as antigas camadas sintéticas.
- GitHub Actions #385: testes e APK aprovados no commit 5c5f37a.
- Pendente de aceite: agrupamento COMPOSITION hierárquico, AUDIOPROVIDER por elemento, blend modes avançados, materiais 3D, testes GPU no Redmi, imagens EXIF e paridade .viz.
- Não considerar o arquivo .viz fiel até comparação quadro a quadro em dispositivo.


## Fase 3 — marco de código concluído (GitHub Actions #399 verde)
- Branch: `phase-3-v2-premium-templates-transitions`, base na Fase 2. Run CI `43334553187`, SHA `cdf0e5a2`.
- Cinco presets premium em primeiro lugar na galeria: NEBULA PULSE, NEON GRID, LIQUID AURA, KALEIDO BLOOM e CINEMATIC EQ, cada um com fundo procedural original e composição editável de barras, partículas, texto, imagem, logo e 3 efeitos GPU.
- Miniaturas desenhadas separadamente por template via Compose Canvas; antigos presets continuam acessíveis.
- `StudioImageLayer` importa foto por SAF, reduz decode a 2048 px, corrige EXIF (rotações 90/180/270), crop proporcional, parallax/zoom ligados ao tempo/kick e recarrega no novo contexto EGL.
- `StudioIdentityTransition`: 15 shaders em um catálogo de 15 modos (não fade uniforme), alternância de logo/nome por tempo de mídia; seleção do efeito, duração (200 a 2500 ms) e 5 easings persistidos no projeto.
- Intro/outro com envelope por tempo de mídia nas camadas nativas; STATTEXT com atraso próprio. Compatibilidade de serialização v3 preservada.
- Testes de contrato de transitions, presets, serialização e clock aprovados na CI; nenhum APK testado em dispositivo.
- **Aceite físico pendente:** exportar 10–15s de cada template no Redmi, medir p50/p95, verificar 15 shaders reais, conferir fotos e logo importados, nitidez 2K e identidade visual.
- **Lacunas conhecidas:** modo 3D é wireframe aproximado; shader GLSL não é executado nos testes JVM; fonte do texto ainda limitada; possível alocação extra em cenas grandes; não há fallback de cópia local para URI revogada.
- Próximo: Fase 4, testes sintéticos de DSP e análise de latência, mantendo codec e projeto antigos.


## Fase 4 — análise e calibração (GitHub Actions #406 verde)
- Branch: `phase-4-v2-rhythm-calibration`, base na Fase 3. Run `43336045610`, SHA `35e5bb1aa`, testes + APK aprovados.
- Detector offline adicional e determinístico de caixa (snare) e hi-hat, estimativa de BPM, grade de batidas e drops, sem remover timeline legada de 64 bandas e kicks.
- Métricas puras de precisão/recall/erro máximo em ms, testes de eventos sintéticos e seek fora de ordem; **não há ainda comparativo de latência real antes/depois no Redmi**.
- Cache binário v2 com limites de tamanho, chave SHA-256 baseada em URI, tamanho e primeiro bloco de conteúdo; invalidação por mudança de chave. Cache não substitui o original nem arquivos de projeto.
- Perfis manuais e persistentes por saída (alto-falante, fio, Bluetooth) para compensação `beatSyncOffsetMs`; seleção explícita, sem fingir detecção de rota. Controles de áudio agora incluem SNARE, HI_HAT, DROP nas camadas/efeitos.
- Fallback para áudio antigo e exportação por tempo de mídia preservados. Compatibilidade com schema de projeto v3 verificada nos testes.
- Riscos/pendências: calibração por clique + flash no dispositivo, leituras de timestamps reais da saída de áudio, comparativo de precisão de kick antes/depois, streaming de microfone, maior resolução espectral e implementação de cache LRU. Não declarar sincronização física corrigida.
- Próximo: Fase 5, exportação MP4/MediaCodec, codecs realmente suportados e validação do arquivo.


## Fase 5 — infraestrutura de exportação (CI #415 verde)
- Branch: `phase-5-v2-professional-export`, base na Fase 4; CI #415 (`43337673014`) verde no SHA `bfc1f66e` (testes e APK).
- Mantido MediaCodec + MediaMuxer + EGL e o mesmo renderizador por tempo de mídia; não introduzido FFmpegKit.
- Codificadores H.264/AVC e HEVC preservados; AV1 em MP4 somente Android API 34+ e se MediaCodec expuser encoder; VP9 em WebM somente vídeo SEM AAC, com seletor SAF MIME apropriado. FPS 24/25/30/48/50/60 quando `areSizeAndRateSupported` permitir.
- Modos de taxa CQ/VBR/CBR e GOP editável por opções suportadas do dispositivo; opções salvas em payload versionado para o serviço.
- Exportação roda em `EternoExportForegroundService` com `foregroundServiceType=mediaProcessing`, notificação/progresso/cancelamento, reidratação da timeline PCM por cache ou análise da música. Cancelamento e erro tentam limpar arquivos incompletos.
- `EternoOutputValidator` lê MediaExtractor e MediaMetadataRetriever após MediaMuxer encerrar; confere faixa de vídeo, codec, dimensão, duração e presença de áudio solicitado antes de informar sucesso.
- **PENDÊNCIAS**: Android 15 FGS ainda precisa ser comprovado no Redmi; AAC transcodificado ainda acumula bytes de amostras na memória, exigindo migração para streaming/disco para faixas longas; falta fila de exportações, estimativa de ETA calibrada, persistência da retomada e suporte experimental a HDR.
- Conteiner VP9 WebM só sem áudio: jamais alegar suporte a AAC no WebM. Codec desconhecido/indisponível é desabilitado.
- Próximo: Fase 6, identidade visual única, acessibilidade, layout de exportação e organização da interface.


## Fase 6 — UI (GitHub Actions #420 verde)
- Branch: `phase-6-v2-studio-interface`, CI #420 (`43338503772`) verde no SHA `19808467b` (testes e APK).
- Novo pacote `ui/theme` com Color, Type, Shape, Spacing e Theme: grafite neutro + único destaque cobre, contraste de texto e Surface/Elevated, Material3 aplicado em MainActivity.
- Navegação, biblioteca, personalização e tela de exportação compartilham tokens em vez de quatro paletas independentes; presets continuam com paletas artísticas próprias.
- Tela de exportação agora ocupa o espaço inteiro do editor, sem Dialog modal; permite voltar ao editor e deixar foreground service continuar. Navegação Android Back respeita estado de exportação.
- Comandos de efeitos e exportação com alvos mínimo 48dp, ícone vetorial `ic_eterno_export`, cinco ícones vetoriais próprios pré-existentes mantidos. Terminologias antigas de Alpha/GPU LAB removidas de UI principal.
- Configurações simples/avançadas e recursos de edição preservados.
- Testes JVM de contrato UI e manifest; ainda faltam testes de acessibilidade TalkBack, landscape real, contraste medido em todos os subcomponentes, limpeza completa de strings literais e split físico do VisualizerEditor grande.
- Próximo: Fase 7: revisão de regressões, correção de streaming de AAC, documentação, matriz de aceitação no Redmi e release candidate de teste (sem merge).


## Fase 7 — preparação de release candidate
- Base: Phase 6 CI verde #420; correção de spool AAC da Fase 7 passou na CI #423, SHA `8dc29ded` (testes unitários, APK e publicação Beta persistente).
- `ExportAudioSpool` grava pacotes AAC codificados em arquivo temporário limitado a 64 MiB; lista na memória contém apenas metadados e leitor reutiliza buffer por pacote. Arquivo removido após exportação, erro e cancelamento. Testes JVM incluem roundtrip e limite de tamanho.
- Validação obrigatória de MediaExtractor continua; MediaMetadataRetriever é opcional caso implementação do OEM não leia WebM.
- Permissão de notificação passa a ser solicitada no início da exportação em Android 13+, sem impedir exportar se recusada.
- Documentação de aceite físico `docs/V2_FINAL_QA_REDMI.md` contém testes de projetos antigos, 22 composições .viz, todos os templates/efeitos, BeatSync, codecs, notificação, cancelamento, desempenho e acessibilidade.
- **NÃO É APROVAÇÃO EM HARDWARE.** Falta executar a matriz no Redmi, revisar vídeo real, termal/GPU, áudio e projetos .viz pretos. Nenhuma medição física foi inventada.
- Sem merges automáticos; preservar stable/5.3.4 e main antiga.
