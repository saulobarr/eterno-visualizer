# Eterno Studio 5.4.4 Beta — Creative Editor

## Objetivo e limites

Incremento de UI/UX do editor no ramo `feat/5.4.4-creative-editor`, baseado diretamente na **Beta 5.4.3 aprovada pelo usuário no Redmi**. O motor de exportação 2K/30 fps, BeatSync, OpenGL e serialização de projetos **não sofreram alterações**. O PR fica em rascunho até teste no aparelho.

## Alterações

1. **Cabeçalho compacto** com nome do projeto, Voltar, **Salvar** e exportação **MP4** sempre visíveis. O estado “✓ Salvo” é zerado após nova mudança nas configurações.
2. **Playback Dock** abaixo da prévia com nome da música, Trocar, botão Play/Pause, linha de tempo com tempos `mm:ss` e gesto de seek. O seek só acontece **quando o arrasto termina**, evitando múltiplas chamadas ao Media3 e eventuais travamentos.
3. **Foco controlável:** alternância explícita **Prévia / Ferramentas**, proporção 9:16/1:1 e acesso à prévia em tela cheia.
4. **Modo Essencial / Avançado** mais evidente, com preferências de modo, foco e proporção salvas **localmente como preferências de interface**, independentes do JSON de projeto.
5. **Navegação fixa entre Visual, Beat, FX, Estética, Camadas e Projeto** com ícones e estados selecionados; o inspetor volta ao início ao selecionar outra seção.
6. **Sem remoção de controles**: sliders, templates, camadas, keyframes, exportação e cor HEX continuam disponíveis.
7. `versionCode = 17`, `versionName = 0.5.4.4-creative-editor-beta`. A build debug continua usando `com.eterno.visualizer.beta` e a chave persistente do GitHub Actions.
8. Testes de lógica pura para progressão temporal, seek sem valores inválidos e tempo `mm:ss`.

## Teste no Redmi — atualização segura

**Antes de instalar**: na 5.4.3, faça backup no armazenamento do aparelho. **Não desinstale a Beta**.

- Baixe o artefato `Eterno-Studio-Beta-Persistent-Signature` da execução final da 5.4.4 no GitHub Actions, extraia o ZIP e instale o APK **por cima** da 5.4.3.
- Abra a biblioteca: projetos antigos permanecem e abrem com suas cores HEX, configurações e músicas vinculadas?
- Dentro do editor: botão **Salvar** no topo salva e exibe “✓ Salvo”; o MP4 abre o diálogo de exportação?
- Navegue entre as seis ferramentas: ao mudar, cada aba deve abrir no topo, e a barra de ferramentas deve ficar acessível.
- Troque **Essencial / Avançado**; saia e volte ao editor: o modo deve ser preservado. Faça o mesmo com foco **Prévia / Ferramentas** e proporção 9:16/1:1.
- Carregue música, reproduza, pause e arraste o slider até um momento intermediário; a reprodução deve saltar para a posição após soltar.
- Use **Tela cheia** e retorne; a prévia não deve travar.
- Edite um gradiente HEX existente; salve, feche e reabra o projeto.
- Exporte em **2K/30 fps** com som, verifique sincronização do kick e qualidade do MP4.
- Exporte e restaure backup para confirmar preservação.
- Em caso de erro, preserve instalação e dados, compartilhe apenas log/screenshot sem informações privadas.

## Não implementado nesta etapa

- Ainda não há novo conjunto de shaders/templates premium ou um redesenho completo de cada controle; o próximo incremento poderá atacar renderização estética e componentes detalhados após QA.
- As preferências de UI não estão incluídas no backup portátil de projetos.
- As instalações separadas 5.3 e 5.4.1 Alpha permanecem intactas; não há migração automática entre pacotes.

## Histórico

Base funcional: 5.4.3 Beta (versãoCode 16), assinado por `ETERNO_BETA_KEYSTORE_B64` e `ETERNO_BETA_STORE_PASSWORD`. Nunca commitar os valores desses Secrets.
