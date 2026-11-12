# Eterno Studio — auditoria integral do Template_Aveeplayer.viz

Fonte: arquivo `Template_Aveeplayer.viz` enviado pelo proprietário do projeto. ZIP com `scene.json` v10 e `visualizer_1.json`, além dos recursos incorporados. Este documento descreve os dados **como o projeto os declara**. Elementos invisíveis são mantidos; composição vazia também.

**Total verificado:** 22 composições, 69 elementos, 10 tipos distintos.

| Composição | Elementos | Tipo / conteúdo |
|---:|---:|---|
| 0 | 11 | 7 AudioProvider + 3 Image + 1 MotionBlurEffect |
| 1 | 1 | 1 RgbSplitEffect |
| 2 | 1 | 1 MotionBlurEffect |
| 3 | 1 | 1 BlurEffect |
| 4 | 1 | 1 BlurEffect |
| 5 | 10 | 7 Image + 3 Particles |
| 6 | 4 | 2 Image + 2 Particles (background/wallpaper) |
| 7 | 6 | 6 Bars (ShapePath Circle / Segment Line) |
| 8 | 2 | 2 Image |
| 9 | 1 | 1 Particles |
| 10 | 4 | 1 Text + 3 Image (timer/logo/nome/spin) |
| 11 | 7 | 3 BlurEffect + 1 MotionBlurEffect + 3 Image |
| 12 | 6 | 4 Image + 1 EdgeEffect + 1 Particles (incl. Bars visuais) |
| 13 | 1 | 1 Particles |
| 14 | 1 | 1 Particles |
| 15 | 6 | 6 Image |
| 16 | 1 | 1 Image |
| 17 | 1 | 1 Image |
| 18 | 2 | 2 Image |
| 19 | 1 | 1 MirrorEffect |
| 20 | 1 | 1 Particles |
| 21 | 0 | Composição vazia: preservar sem inventar componentes |

## Quantidade de cada tipo (deve coincidir com o importador)

- Image: **34**
- Particles: **10**
- AudioProvider: **7**
- Bars: **6**
- BlurEffect: **5**
- MotionBlurEffect: **3**
- RgbSplitEffect: **1**
- Text: **1**
- EdgeEffect: **1**
- MirrorEffect: **1**

## O que o novo importador da branch 5.5.1 faz

- Lê o ZIP como **dados** e guarda o `scene.json` **integral**, `visualizer_1.json` e todos os arquivos numéricos embutidos, sem descartar composições com tipos de efeito não implementados ou `visible=0`.
- Guarda ordem original das 22 composições e de seus 69 elementos, propriedades aninhadas completas, IDs, máscaras, blend modes, medidas de áudio, transformações, efeitos e parâmetros sem compactar ou simplificar.
- Verifica tamanho, quantidade e nomes de entradas, sem extrair ZIP paths arbitrários nem executar código.
- Associa o caminho da cena completa ao projeto Eterno no JSON v3. A versão do projeto antigo não muda; o código das cenas anteriores continua disponível.
- Possibilita reconstrução por elemento com `AveeCompositionGraph`.

## O que NÃO está pronto

**Nenhuma afirmação de paridade 1:1:** guardar 69 elementos não equivale a renderizá-los. O shader `VizReferenceShader` existente ainda faz uma aproximação, não um pass-through do Avee. Para fidelidade é obrigatório conectar um renderizador de cena por camadas que interprete, nesta ordem, áudio, imagens, Bars, partículas, texto e passes pós-FX. É necessário cumprir blend modes, medidas reativas e visibilidade.

Não descartar efeitos que parecem invisíveis: blur, mirror, RGB split e partículas podem operar no resultado de composições anteriores.

**Gate do próximo APK:** não apresentar nova Beta como "igual" até haver testes quadro a quadro com mesmo áudio/tempo, uma lista de compatibilidade por tipo, suporte aos componentes realmente usados e validação no Redmi. Não misturar essa etapa com redesenho do editor ou novas opções de codec.

## Referências e permissões

O `.viz` foi fornecido pelo usuário, para este projeto. A reutilização de material visual de terceiros fora do uso autorizado deve ser confirmada pelo proprietário. Uma versão antiga de código aberto do Avee está publicada em `https://github.com/jhedev96/AveeOpenPlayer` sob Apache 2.0; reaproveitar código exige manter avisos de licença e atribuição aplicáveis. Não copiar partes proprietárias que não sejam disponibilizadas sob uma licença adequada.
