# Eterno Studio Beta 5.5.4 — diagnóstico de prévia preta e feedback entre composições

## Evidências no Redmi — 12 de novembro de 2026

Duas capturas do proprietário:
- O `Template_Aveeplayer.viz` é importado (22 composições, 69 elementos, 10 famílias) mas a prévia do **renderizador .viz experimental** fica completamente preta.
- Outro projeto exibe a prévia do **shader legado Crimson**, com o modo experimental desligado, enquanto o painel informa `Ciclo entre composições envolvendo 10`.

O segundo print **não** demonstra fidelidade do novo renderizador; o modo nativo está desativado. O projeto original foi preservado.

## Fatos confirmados pela inspeção do source

- `Template_Aveeplayer.viz` inclui cadeias `MotionBlurEffect → RgbSplitEffect → MotionBlurEffect → BlurEffect → BlurEffect` com `sourceCompositionIndex`, `TargetImage` e `targetImage`. O caminho nativo é ainda uma aproximação desses efeitos, não um port do motor Avee.
- `AveeRenderPlanner` anterior marcava qualquer aresta circular como `unresolvedReferences`; o executor recusava desenhar **toda** a cena quando havia qualquer referência inválida ou circular.
- A compilação e 120 testes do 5.5.3 passaram; a imagem preta é um defeito observado **no aparelho**. JUnit sem dispositivo GPU não garante shader/FBO nem fidelidade de pixels.
- Há riscos de FBO incompleto/erro GLES que eram mostrados como preto sem uma explicação visível.
- Todos os quatro arquivos .viz anexados anteriormente (22/23/29/32 composições) foram inspecionados. A amostra `Template_Aveeplayer.viz` **não tem ciclo** na subárvore visível, portanto a tela preta do primeiro print exige diagnóstico próprio, não pode ser atribuída automaticamente à referência circular do segundo projeto.

## Correções implementadas nesta branch

1. `AveeRenderPlanner`: ciclo reportado em `feedbackReferences` sem destruir a árvore. Remoção de **apenas** arestas circulares da ordem de execução; referências realmente inválidas ficam num grupo separado. O grafo original editável continua intacto.
2. `AveeGlesCompositionRunner`: renderiza os elementos que ainda têm referências válidas; se uma camada tem arquivo externo ausente, não derruba toda a cena. Acessos a texturas de composição só são permitidos se a dependência for segura e já resolvida, eliminando a possibilidade de sampling do **mesmo framebuffer durante o draw**.
3. `AveeGlesCompositionRunner`: contabiliza nós renderizados e não renderizados, captura erros GLES e FBO; caso nenhuma camada produza output, fornece diagnóstico preciso em vez de uma tela preta sem causa.
4. `EternoGpuPreview`: texto discreto na prévia, com status por quadro, quantidade de camadas ou código GL/erro FBO, exclusivamente com o renderizador experimental ativo. Não aparece no Aura e nos presets estáveis.
5. `AveeCompositionsPanel`: seletor **Prévia da composição**. `Final (1)` mantém a cena principal, e as outras opções permitem inspecionar os componentes em isolamento, inclusive Bars e assets. O padrão permanece Final (1) e a preferência persiste no JSON v3.
6. Testes JUnit atualizados para grafos com ciclos, referências inválidas e preservação de material original.
7. APK Beta `versionCode 24`. A branch não altera o `main`, nem o fluxo normal Aura/Crimson.

## O que esta correção NÃO garante

- **Não garante que a tela preta ficou resolvida**: sem diagnóstico novo do Redmi e capturas/logcat, ainda não sabemos a causa do primeiro print. O objetivo desta atualização é corrigir o bloqueio conhecido por ciclo e tornar causas remanescentes visíveis e isoláveis.
- Efeitos ainda têm pass parcial (Glow/Blur/MotionBlur/RGB), muitas imagens internalres só têm versões básicas, Text/AppLogo não são renderizados integralmente, AudioProviders independentes ainda faltam. PixelEffect, ShapePath não Circle e outros tipos permanecem pendentes.
- Feedback circular está temporariamente transparente **na dependência cíclica**, sem acumulação de quadros anteriores; futuramente é necessário ler uma textura histórica segura se o template exigir comportamento de feedback real.
- Conta de nós desenhados indica chamadas de desenho, não necessariamente visibilidade perceptível/qualidade do frame.
- O app **não** reproduz ainda todas as composições com fidelidade 100%; importar/preservar continua sendo uma garantia distinta de renderizar.

## Protocolo de teste solicitado no Redmi

Após CI verde e assinatura persistente, instalar a Beta 5.5.4 **sem desinstalar e sem apagar os dados**:

1. Abrir template original de 22 composições e ativar `Renderizador .viz experimental`.
2. Em `Composições → Prévia da composição`, deixar em **Final (1)** e capturar imagem com o aviso inferior na tela.
3. Se continuar preto, selecionar **Composição 7** (asset de fundo) e **Composição 8** (seis Bars), e enviar as imagens e status. Numeração é 1-based no seletor: JSON comp6 = Composição 7, JSON comp7 = Composição 8.
4. Se essas duas isoladas renderizarem, mas Final ficar preto, o problema está na cadeia de efeitos/máscaras ou composição final — não no importador nem no motor Bars. Caso ambas falhem, verificar erros de shader/asset/FBO reportados.
5. Importar outro .viz com ciclo; certificar que aviso é **amarelo**, não cancelamento integral da imagem.
6. Desligar o modo experimental; a visualização anterior e a exportação padrão devem continuar intactas.
7. Testar o mesmo trecho em prévia e MP4. Não iniciar trabalho de otimização/4K antes de confirmar que a cadeia básica está correta.

Documentar discrepâncias visuais por composição, não só a tela final.
