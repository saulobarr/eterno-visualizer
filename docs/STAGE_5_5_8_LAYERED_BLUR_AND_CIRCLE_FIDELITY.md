# Eterno Studio 5.5.8 — correção estrutural de fidelidade (BlurEffect e Image Shape)

## Por que mudar de estratégia

O app já importa/preserva os 22 grupos e 69 elementos do `Template_Aveeplayer.viz`, mas ainda produziu imagem quase preta mesmo com várias Betas. O GPU Inspector mostrou:
- C7 e C8 têm pixels válidos;
- C16 vinha ficando preta por ignorar `ColorTo`/Beat (corrigido inicialmente na 5.5.7);
- a cadeia C5 → C4 → C3 → C2 → C1 reduz a visibilidade;
- ao remover vinhetas na 5.5.6, a C1 sobe de ~1% para ~33% de área visível, MAS isso destrói o comportamento original, então não é solução de produção.

A meta não é lançar mais versões apenas para instrumentação, e sim **reconstruir cada passo de composição com base no JSON original** e validar o resultado visual.

## Problema confirmado: o BlurEffect original é COLORIDO

O BlurEffect na composição #4 do .viz contém estes parâmetros **reais**:
- `blurRadius=0`, `blurMultiplier=2.5`
- `showUnblurredContentUnder=1`
- `1layerColor=-1507328` = **ARGB #FFE90000** (vermelho)
- `2layerColor=-7065207` = **ARGB #FF943189** (roxo)
- `3layerColor=-3552823` = #FFC9C9C9 mas `3layerScale=0 0` (pass desabilitado)
- `1layerScale=1 1`, `2layerScale=1 1`.
O `AveeGlesEffectPass` até a versão 5.5.7 usava apenas `blurRadius` e emitia desfoque **cinza/genérico**; ignorava todas as cores, escalas e a preservação do conteúdo original.

O efeito anterior (#5) tem três `layerColor=#FF000000` (pretos), mas **`showUnblurredContentUnder=1`**. Se o renderizador tenta tirar todo o sinal pelas camadas pretas sem preservar o source, o sinal desaparece. A nova regra mantém a textura de origem e trata a tinta preta nas camadas de halo como preta, não como substituição obrigatória do source.

## Implementado em 5.5.8

1. `AveeVizBlurStyle.kt`: parser puro que lê as propriedades originais `1layerColor`, `2layerColor`, `3layerColor` (ARGB), suas três escalas, `blurRadius`, `blurMultiplier`, `showUnblurredContent` e `showUnblurredContentUnder`. Não modifica o JSON.
2. `AveeGlesEffectPass.kt`: desenha **três passes de halo** (omitindo layers escala-zero), usando as cores originais e o kernel simplificado para amostras múltiplas. Mantém a convenção de **RGB premultiplicado** e adiciona a textura de origem quando `showUnblurredContentUnder=1`. O `BYPASS_FX` do inspetor segue disponível e é independente.
3. `AveeGlesImagePass.kt`: aplica `Shape=Circle` como uma máscara geométrica circular. No .viz, a imagem preta no centro dos espectros da composição #13 estava saindo quadrada porque `Shape` era ignorado.
4. `AveeVizBlurFidelityTest.kt`: fixture baseada em campos e valores **reais** do template: verifica o brilho vermelho/roxo, segunda etapa preta preservando source, terceira camada desabilitada, círculo no shape e integridade do JSON importado.

## Lacunas (não maquiar)

Esta primeira passagem **não** é equivalência de pixels:
- O kernel de blur é aproximado e não utiliza FBO multipass/luminance threshold do Avee;
- propriedades `blendModeContent`, `MaskImage`, 3layerScale individual e as múltiplas cores são agora lidas ou parcialmente interpretadas, mas a ordem das múltiplas subpassagens pode diferir;
- MotionBlur temporal, medidores AudioProvider independentes, partículas com máscaras, `ColorTo BeatRandomShake` e texto ainda faltam;
- sem comparação Redmi no mesmo áudio/frame, não se pode afirmar que a versão recuperou imagem final.

## Critérios de aceite (sem testes infinitos)

- Compilação Android e JUnit verdes, Beta assinada sobre v27;
- No Redmi, comparar **Final (1)** e **Composição 4** em 00:58, com a 5.5.7 anterior: verificar se a cadeia conserva mais detalhe visual e se o vermelho/roxo do Glow está presente;
- Comparar o frame real no Avee com o novo frame Eterno **no mesmo tempo e resolução**, inspecionar geometria e colorimetria;
- Não fechar a tarefa só porque a imagem ficou mais clara; precisar ver conteúdo correto e não regredir o importador, Aura, beat sync, MP4 1080p;
- Problemas não resolvidos ficam no backlog por família (AudioProvider → Image/Mask → Blur → MotionBlur → RGBsplit → Particles → Text).

Nenhuma mudança no motor Aura, no app estável, no source .viz ou no CI Node/Ubuntu (deixado para depois como solicitado).
