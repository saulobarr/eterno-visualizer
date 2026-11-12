# Eterno Studio 5.4.5 Beta — Visual Polish

## Origem do incremento

Feedback real via capturas do **Redmi** após a 5.4.4: todos os fluxos principais operando, mas a prévia em modo **Ferramentas** aparecia estreita com `LIVE PREVIEW`, informações de GPU e rodapé sobrepostos ao visualizer. O diálogo MP4 ainda dizia **"Limite Alpha"** e o Creative Workspace mostrava **"1 salvos"**.

## Melhorias implementadas

- **Prévia responsiva:** novos critérios leves `StudioPreviewPresentation` decidem quando exibir status e atalho de tela cheia dentro da arte. Em foco **Ferramentas**, o visualizer fica completamente livre de overlays; o botão **Tela cheia** permanece disponível na barra de edição.
- **Mais espaço de visualização** mesmo com as ferramentas abertas: proporção vertical 9:16 ou quadrada 1:1 continua respeitada; a área da prévia em foco Ferramentas recebe peso levemente superior. O inspetor continua rolável.
- **Status enxuto no modo Prévia**, com pequeno marcador `LIVE` e identificação `GPU 3.0` ou `CANVAS` em vez de duas linhas longas. Removido rodapé sobreposto à arte.
- **Contorno discreto** na borda da prévia para separar o vídeo do fundo sem mudar pixels exportados.
- **Exportação com linguagem atualizada:** cabeçalho `ETERNO / MOTOR DE EXPORTAÇÃO`, duração da música `mm:ss`, limite objetivo **10 min por vídeo**, texto técnico de desempenho corrigido. Formatos, bitrates, tempo, FPS, áudio e fluxo de exportação seguem idênticos.
- **Workspace:** contagem gramatical correta `0 salvos`, `1 salvo`, `2 salvos`.
- **10 testes JUnit** para política de preview responsiva e contagem de projetos, além dos testes anteriores.
- **versionCode 18** e mesmo pacote `com.eterno.visualizer.beta`, assinado com a mesma chave persistente configurada em GitHub Actions. A atualização deve ocorrer por cima da Beta 5.4.4 **sem desinstalação**.

## Arquivos alterados

- `StudioPreviewPresentation.kt` (novo, regras puras)
- `StudioPreviewPresentationTest.kt` (novo)
- `VisualizerEditor.kt` (responsividade, painel)
- `EternoExportDialog.kt` (apenas strings de interface)
- `StudioWorkspace.kt` (singular/plural)
- `app/build.gradle.kts` (versão 18)

## QA obrigatório no Redmi

1. Antes de instalar: na 5.4.4, **exportar backup JSON** e guardar em local seguro. Não desinstalar Beta, 5.3 nem Alpha.
2. Instalar o APK assinado da 5.4.5 **por cima da 5.4.4**; confirmar que a lista de projetos e as músicas vinculadas permanecem.
3. Abrir projeto com música e GPU ativa; comparar **Prévia** normal e **Ferramentas**. No segundo modo, não devem aparecer textos nem ícone sobrepostos à arte; o visual deve ser legível.
4. Alternar 9:16/1:1, mudar para **Essencial/Avançado**, entrar em **Tela cheia**, voltar, navegar por todas as abas.
5. Pausar/continuar música, arrastar timeline e verificar Beatsync; o motor não mudou.
6. Abrir diálogo MP4: verificar `MOTOR DE EXPORTAÇÃO` e `Máximo por vídeo: 10 min`; testar exportação de **1080p** e **2K/30 FPS** com áudio. Se possível, usar o mesmo trecho/visualizador da 5.4.4 para comparar.
7. Salvar um projeto, fechar/reabrir e restaurar backup. Nenhum projeto existente pode desaparecer.
8. Verificar `1 salvo` caso só haja um projeto.
9. Se ocorrer erro, não limpar dados; manter backup e enviar prints/logs sem segredos.

## Fora de escopo

Nenhum shader, sincronização PCM, motor de exportação, persistência do JSON ou assinatura foi alterado nesta etapa. A biblioteca de **Signature Visualizers** (dark, orgânicos, com kicks e materiais elaborados) virá após a estabilização final da interface. PR permanece em rascunho até CI e QA Redmi.
