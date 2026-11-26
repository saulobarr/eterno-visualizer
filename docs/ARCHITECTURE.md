# Mapa da arquitetura real (Etapa 0 do documento "O Futuro do Eterno Studio")

Os seis blocos do documento, comparados com o código que existe hoje (v0.8.8).
Legenda: ✅ existe · 🟡 parcial · ❌ não existe.

| Bloco | Status | Onde está | Observações |
|---|---|---|---|
| **Audio Analysis** | ✅ | `BeatSyncCore.kt` (KickPicker, espectros, intensidade), `BeatSyncRhythmCore.kt` (BPM por DP, snare/hat/drop), `BeatSyncCache.kt` (cache v9) | Análise offline do arquivo inteiro, timestamps em µs, independente do FPS. Testada em 10 phonk + 6 gêneros leves. Não tem confiança por evento visível nem edição manual. |
| **Music Timeline** | 🟡 | `BeatSyncSession.kt` (BeatSyncBridge), `MusicEventBus.kt`, `TimelineOverview.kt` | Tempo da mídia é a fonte única (prévia com offset de latência, exportação sem). Kicks visíveis na linha do tempo. Falta: marcadores manuais, regiões, edição de eventos. |
| **Parameter Engine** | 🟡 | `CompositionModel.kt` (`LayerKeyframe`, `poseAt`, `at(timeMs)`) | Já existem keyframes **de pose por camada** (x, y, escala, rotação, opacidade), sem estado, avaliados por tempo na prévia e na exportação. Só interpolação linear; parâmetros globais (brilho, cores, efeitos) não são animáveis. Não há IDs estáveis de parâmetro. |
| **Composition Graph** | 🟡 | `CompositionModel.kt` (camadas BACKGROUND, SPECTRUM, PARTICLES, TITLE, CAMERA…, efeitos), `AveeCompositionGraph.kt` (.viz) | Camadas com visibilidade, opacidade, rota de áudio, reatividade, pose e keyframes. Ordem fixa por tipo. Sem máscaras/grupos/blend por camada no editor. |
| **Renderer** | ✅ | `EternoGpuPreview.kt` (`EternoGpuRenderer`), `GenerativeWorldShader.kt`, `AudioBandSplitter.kt`, `CinemaEngine.kt`, `CyberReactorShader.kt`, `FelineRebornShader.kt`, `FelineAveeShader.kt`, `Particles2.kt`, `PostCamera.kt`, `LyricsRenderer.kt` | **O mesmo renderer** serve à prévia e à exportação (`EternoExportEngine` cria um `EternoGpuRenderer` com tempo fixo). Inclui 4 mundos generativos SDF/raymarching 4 bandas, Cinema Engine (ACES/flare/sub-shake) e Lyrics Studio com fundos generativos. Shaders checados no CI (glslang). |
| **Export Pipeline** | ✅ | `EternoExportEngine.kt`, `EternoExportForegroundService.kt`, `ExportAudioTrack.kt`, `EternoOutputValidator.kt` | MP4 até 2K/30 em serviço de primeiro plano com wake lock; validador do arquivo. Falta: fila persistente com retomada, render de teste de trecho. |

## Projeto e persistência
- `VisualizerProjectStore.kt`: JSON com `version: 3`; campos novos sempre com valor padrão (projetos antigos abrem).
- `StudioProjectLibrary.kt`: índice de projetos, snapshots, backup JSON sem mídia. `exportedAt` desde 0.8.1.
- `SettingsHistory.kt`: desfazer/refazer do Personalizar.

## Determinismo
- Tudo que anima depende do tempo da mídia (não do relógio): faíscas (semente por kick), flash/impacto (planos fixos), câmera (`PostCamera`, hash inteiro por quadro de 30 fps).
- Exceção conhecida: a deriva lenta (`uTime`) usa o tempo do motor; na exportação ele é o tempo fixo do quadro.

## Conclusão para a Etapa 1 (keyframes)
A base existe: avaliação sem estado por tempo, já usada igual na prévia e no MP4. O MVP proposto pode **estender** o que há em vez de criar um sistema novo:
1. Trilhas de parâmetro global com ID estável (`ParamTrack`: id, lista de (tempo, valor, interpolação)) para 2–3 parâmetros existentes (ex.: brilho, pulso no kick, tamanho).
2. Interpolação linear, constante (hold) e suave (ease in-out), também para os keyframes de pose.
3. Ordem fixa: valor base → keyframes → modulação do BeatSync (dentro do renderer) → limites.
4. Interface: losango ◆ ao lado do controle animável + marcas na linha do tempo; desfazer/refazer e persistência.
