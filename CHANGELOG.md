# Changelog — Eterno Studio

Mudanças técnicas registradas em ordem cronológica, separando código, CI e teste real no dispositivo.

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
