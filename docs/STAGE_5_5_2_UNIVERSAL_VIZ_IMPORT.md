# Eterno Studio — Etapa 5.5.2: arquivo completo e aba Composições

**Branch experimental:** `feat/5.5.2-viz-universal-import-compositions`.
**Base:** `feat/5.5.1-full-viz-composition-import`. Não mesclar na versão estável sem QA.

## Auditoria real dos 4 projetos enviados em 12/11/2026

| Arquivo | Composições | Elementos | Entradas ZIP | Camadas ocultas |
|---|---:|---:|---:|---:|
| `Template_Aveeplayer.viz` | 22 | 69 | 16 | 9 |
| `visualizer_21(7).viz` | 32 | 61 | 16 | 8 |
| `visualizer_21(8)(1).viz` | 23 | 65 | 16 | 9 |
| `visualizer_22.viz` | 29 | 66 | 15 | 11 |
| **Total** | **106** | **261** | **63** | **37** |

A união dos quatro arquivos usa **14 famílias**: `Image` 135, `Particles` 32,
`AudioProvider` 22, `BlurEffect` 21, `Bars` 18,
`MotionBlurEffect` 13, `MirrorEffect` 5, `RgbSplitEffect` 4,
`Text` 4, `EdgeEffect` 3, `FOV` 1, `ColorCorrection` 1,
`LiquifyEffect` 1, `AppLogo` 1.

Os novos arquivos têm anexos com nomes **não numéricos**:
`TrenTechtamil32.json`, `visualizer_v318.json`,
`scene (7).json` e `21548 (1)null`. O importador anterior descartava
esses anexos e falhava quando não encontrava exatamente as duas artes do
template SAULO SONGS. **Esses dois defeitos foram corrigidos nesta etapa.**

## Implementado nesta etapa

### 1. Arquivo completo sem perda de recursos

`AveeFullVizArchive` grava integralmente os bytes de cada entrada ZIP
(inclusive nomes não padronizados), associando o nome original a um filename
SHA-256 seguro em `eterno_asset_manifest.json`. Mantém scene.json,
configurações suplementares, imagens e demais recursos. Nenhum arquivo de dentro
do ZIP é executado nem pode escolher livremente onde gravar dados no Android.

- Limites de segurança sobre entradas, bytes por recurso e tamanho descompactado;
  um projeto fora dos limites gera erro explícito, não importação silenciosamente parcial.
- `AveeCompositionGraph` mantém a árvore de propriedades não normalizada, com
  visibilidade, blend, transformações, parâmetros aninhados e tipos novos.
- `AveePropertyInspector` consegue listar propriedades escalares dos elementos
  independentemente do nome de cada efeito. Suporta árvores aninhadas.
- Em projetos **v10 com estrutura conhecida**, a árvore completa fica
  imediatamente disponível no inspetor. Se a versão da estrutura for diferente,
  o ZIP e seus anexos ainda são guardados integralmente, com status
  `graphEditable=false`; leitura, renderização e edição dessas versões
  só são liberadas após implementarmos seu schema com segurança.

### 2. Aba Composições

Barra inferior: Criar, Personalizar, Áudio, **Composições**, Projeto.
A tela de camadas clássicas não foi apagada, apenas está acessível no menu
superior de três pontos, para compatibilidade.

Na aba Composições, todas as composições, elementos e seus tipos são listados
na ordem do arquivo. Cada elemento tem alternância de visibilidade, busca e
inspector de parâmetros aninhados que permite editar seus valores. Não existe
um filtro que remova `LiquifyEffect`, `FOV` ou efeitos desconhecidos.

### 3. Edição segura por snapshots

`AveeSceneEditStore` nunca reescreve o arquivo importado. Cada operação cria
uma nova cópia do `scene.json` no armazenamento privado do app. Isso preserva
as outras propriedades, projetos e o arquivo original, mesmo que sejam
importados novamente. O JSON v3 do Eterno passa a referenciar a cópia editada.

As alterações de visibilidade e escala dos elementos `Bars` já alimentam um
`AveeVizRuntimeDescriptor` usado pelo mesmo shader em **prévia e exportação**.
Este é o primeiro elo com o renderer real, **não a implementação de todos os
efeitos**.

## Limites que não devemos esconder

- **Importar != renderizar.** Esta etapa preserva os dados de 261 elementos
  originais e apresenta todos no inspetor, mas o renderizador ainda não tem
  um pass fiel para cada `Image`, `Particles`, `BlurEffect`,
  `LiquifyEffect`, `ColorCorrection`, `FOV` etc.
- O shader `VizReferenceShader` continua uma aproximação da estética SAULO,
  usando curvas de um dos arquivos, e não um executor completo de VIZ.
- Não anunciar compatibilidade visual 100% com todos os projetos.
- Logos especiais SAULO só são extraídas do arquivo SAULO; outros projetos
  importam sem exigir IDs exclusivos do primeiro template.
- Alterações no projeto estão em app-private files; backup JSON externo
  sozinho **não inclui** assets nem cópias de cena. Exportação de projeto
  autocontido será uma etapa separada.
- Suporte a metadados desconhecidos é preservação de dados, não garantia de
  compatibilidade de recursos de uma versão futura do Avee.

## Próximo trabalho: motor de composição, sem substituir por uma imagem

1. Um render pass independente por **Image** + máscaras e transforms,
   incluindo assets reais referenciados pelo manifesto.
2. Motor `Bars` que respeita os sete/cinco `AudioProvider` e cada
   ShapePath, SegmentRenderer, reação e cor.
3. `Particles` determinísticas de acordo com as propriedades originais.
4. `Text` e `AppLogo` nos layouts originais.
5. Passes FBO para `BlurEffect`, `MotionBlurEffect`, `RgbSplitEffect`,
   `EdgeEffect`, `MirrorEffect`, `LiquifyEffect`,
   `ColorCorrection` e `FOV`, mantendo referências de composição.
6. Testes comparativos quadro a quadro com os MP4 de referência, depois
   QA no Redmi, sincronização PCM, estabilização e otimização.
7. Encoder manual/profile selection em trilha independente, sem misturar com
   fidelidade da cena nesta branch.

## QA mínimo antes de qualquer APK público

- Abrir os quatro `.viz` no Redmi; conferir 22/23/29/32 composições e
  69/65/66/61 elementos (atenção à associação do nome).
- Abrir o último elemento, buscar propriedade `intensity` de `LiquifyEffect`,
  modificar, salvar, reabrir e verificar valor persistido e original preservado.
- Ocultar um `Bars` e conferir que a quantidade de anéis muda na prévia e no
  MP4 quando essa composição estiver sendo representada pelo renderer parcial.
- Confirmar que edição de um projeto não altera outro.
- Regredir Aura e versões antigas e não desinstalar a Beta existente.
- Não declarar paridade visual total antes da implementação de render por nó.

**Licenças:** estudar códigos de terceiros somente conforme suas licenças;
o .viz enviado é material de referência do próprio usuário. Código proprietário
de Avee/After Effects/CapCut não pode ser copiado indiscriminadamente.
