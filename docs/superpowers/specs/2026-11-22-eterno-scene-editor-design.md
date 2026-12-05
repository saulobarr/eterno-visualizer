# Eterno Scene — editor de visualizer por camadas (desenho)

Data: 22/11/2026 · Status: aguardando aprovação do fundador

## Intenção

O fundador quer um app **semelhante ao Avee Player e superior a ele**: o usuário monta o próprio visualizer com camadas que reagem à música. O Eterno para de tentar importar `.viz` (formato de terceiros) e passa a ter **formato e editor próprios**. "Superior" vem do que o Eterno já faz melhor: análise musical offline (BeatSync), prévia igual ao MP4, renderer GPU, keyframes e design system próprio.

## Metas

- Cena com **lista livre de camadas**: adicionar, apagar, duplicar, reordenar, esconder, renomear.
- Tipos de camada: **Espectro** (barras em linha, círculo, onda), **Imagem**, **Partículas**, **Texto**, **Efeito** (aplica sobre o resultado das camadas abaixo: blur, glow, RGB split, espelho, pixel, zoom).
- **Qualquer parâmetro numérico pode reagir à música:** fonte (kick, grave, médios, agudos, energia, posição na faixa, tempo), ganho, base, ataque/retorno. Avaliação determinística pelo tempo de mídia, a partir do cache do BeatSync.
- Keyframes por parâmetro com as curvas que já existem (`Automation`).
- Formato próprio `.eterno` (zip com `scene.json` versionado + imagens), para salvar, compartilhar e fazer backup.
- Feline, Phonk Pulse e Reborn continuam funcionando como hoje; viram templates da cena só quando a versão na cena ficar igual no Redmi.

## Não-metas

- Importar ou converter `.viz`. O código do importador fica como está, sem novos investimentos.
- Copiar nomes, presets, ícones ou textos do Avee. Inspiração de conceito apenas.
- Efeitos com estado entre quadros (histórico de motion blur) na primeira versão: quebram prévia = MP4.

## Anti-metas (falha mesmo funcionando)

- Prévia diferente do MP4.
- Abaixo de 60 fps no Redmi com uma cena padrão (1 espectro + 1 imagem + 1 efeito).
- Controle visível que não muda nada ("nada de teatro").
- Projetos antigos que deixam de abrir.

## Restrições

- Kotlin + Compose, OpenGL ES 3.0, MediaCodec. Renderer único para prévia e exportação.
- Animação só pelo tempo de mídia; sem alocação por quadro nos laços de render.
- Um bloco = um tema = um PR, atrás de flag até o aceite no Redmi; no máximo 3–4 blocos sem teste.
- Design system Nocturne/Iris; sem literais `Color(0x…)` no chrome.

## Abordagens consideradas

| | Abordagem | Troca | Decisão |
|---|---|---|---|
| A | Editor de camadas próprio sobre o motor atual | Maior esforço, mas reaproveita GPU, BeatSync, keyframes | **Escolhida pelo fundador** |
| B | Só templates prontos com poucos controles | Rápido, qualidade garantida, mas não é "semelhante ao Avee" | Rejeitada |
| C | Motor novo do zero | Joga fora o que já foi aprovado no Redmi | Rejeitada |

## Desenho

### Modelo (Kotlin puro, testável)

- `EternoScene(version, layers: List<SceneLayer>, background, camera)`.
- `SceneLayer(id, name, kind, visible, blend, transform, params: Map<String, SceneParam>)`.
- `SceneParam(base, reaction: Reaction?, keyframes)`, `Reaction(source, gain, attackMs, releaseMs, min, max)`.
- `SceneEvaluator.at(scene, timeUs, beatSync) -> FrameScene`: valores finais de cada parâmetro no instante. Função pura, mesma saída na prévia e no MP4.
- Serialização JSON com `version`; leitor sempre migra versões antigas, nunca descarta.

### Render

- `SceneRenderer` percorre as camadas de baixo para cima num FBO. Efeitos leem a textura acumulada e escrevem num FBO alternado (ping-pong; 2 alvos, sem cópia).
- Reaproveita: geometria de barras (`AveeGlesBarsPass` / `AveeVizCircleGeometry`), gaussian (`AveeGlesGaussianPass`), blend modes, partículas sem estado (`Particles2`), atlas de texto do Lyrics.
- Nova cena `StudioScene.SCENE` no `EternoGpuRenderer`, atrás de flag.

### Editor (UI)

- Prévia em cima; painel embaixo com a **lista de camadas** (arrastar para reordenar, olho, menu ⋯) e, ao tocar numa camada, os controles dela.
- Cada controle numérico tem um botão "♪" que abre a reação à música (fonte + intensidade no Simples; ganho/ataque/retorno/limites no Avançado) e o ◇ de keyframe que já existe.
- "Adicionar camada" com os 5 tipos e um preset bom de partida para cada.

### Blocos (ordem)

1. **Modelo + avaliador + formato `.eterno`** (sem UI): JSON, migração, `SceneEvaluator` com reações ligadas ao BeatSync. Testes JVM.
2. **Renderer com Espectro + Imagem + Efeitos básicos** atrás de flag; cena de exemplo fixa para medir fps no Redmi.
3. **Editor de camadas**: lista, adicionar/apagar/reordenar, controles da camada, botão ♪.
4. Partículas e Texto como camadas.
5. Salvar/abrir/compartilhar `.eterno`, templates iniciais, exportação MP4 da cena.
6. Recriar Feline como cena; comparar com o original no Redmi.

## Decidido pelo fundador

- Caminho A. Parar de investir em importação `.viz`. Formato próprio, inspirado no Avee, superior a ele.

## Calls do Claude (corrigíveis)

- Nome do formato `.eterno` e da cena "Eterno Scene".
- Os 5 tipos de camada e a ordem dos blocos acima.
- Efeitos sem estado entre quadros na v1.
- PR #114 (Pixel/RGB split no `.viz`) fica sem merge e é fechado, a menos que o fundador queira manter a correção do GPU LAB (essa parte será reaplicada num PR pequeno à parte).

## Respostas à revisão (calls do Claude)

1. **Onde a cena vive:** campo opcional `scene` dentro do projeto atual (`VisualizerSettings` / `VisualizerProjectStore`), usado só quando `StudioScene.SCENE`. Projetos antigos não mudam e continuam abrindo; o leitor ignora campo ausente.
2. **Fontes musicais:** kick e impactos vêm dos eventos do BeatSync; grave/médios/agudos/energia exigem envelopes por banda no cache. Se o cache não tiver, o bloco 1 acrescenta essa análise offline (nova versão de cache). Ataque/retorno são calculados de forma analítica a partir dos tempos dos eventos (sem estado), então pular no tempo dá o mesmo valor que tocar em ordem.
3. **Meta de 60 fps:** o Redmi do fundador, prévia no tamanho atual do app em Equilibrado/Máximo. A exportação não precisa ser em tempo real; só precisa sair igual.
4. **Keyframe + reação:** valor = limitar(base dos keyframes + reação × ganho, min, max).
5. **Efeitos:** aplicam sobre tudo o que está abaixo. O modelo reserva `children` em camada do tipo grupo para uma versão futura, sem UI na v1.
6. **Câmera e fundo:** câmera 2D (posição, zoom, rotação, tremor), com cada valor podendo reagir à música, reaproveitando `PostCamera`. Fundo: cor, degradê ou imagem.

## Deixado para quem constrói

- Limites de camadas por qualidade (ECO/BALANCED/HIGH), nomes exatos de classes, layout fino do painel dentro do design system.
