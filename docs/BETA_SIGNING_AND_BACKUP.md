# Eterno Studio · assinatura persistente e backup (atualizado na 1.66.0)

## Um aplicativo só (1.66.0, bloco 66)

O **Eterno Studio Beta** (`com.eterno.visualizer.beta`) é o único aplicativo oficial e o único publicado. O estável (`com.eterno.visualizer`) e o Alpha (`com.eterno.visualizer.alpha`) estão **aposentados**: seguem definidos e assinados no código só para um eventual APK de resgate, mas nenhum APK deles é publicado. O Beta mantém o nome exibido "Eterno Studio Beta" enquanto os aposentados estiverem no celular, para os ícones não se confundirem (renomear não mudaria pacote/chave/projetos/atualização por cima). Dentro do aplicativo, o rodapé do Início e o topo de Exportações mostram nome/variante/versão do aplicativo aberto, e Exportações tem a migração guiada "Trazer projetos de outro Eterno Studio" (Backup completo no antigo → Restaurar no Beta → conferência visível do que veio → só então, se quiser, remover o antigo; nunca antes).

## Por que isso existe

Cada compilação do GitHub Actions sem uma chave de assinatura fixa recebe uma assinatura de debug diferente. O Android impede uma atualização com assinatura diferente; isso não é um bug do aplicativo. **Nunca desinstale a versão antiga para forçar uma atualização antes de criar um backup confiável.**

A 5.4.2 Beta usa o pacote `com.eterno.visualizer.beta`. Ele instala separado da versão estável (`com.eterno.visualizer`) e da Alpha anterior (`com.eterno.visualizer.alpha`). Os dados desses três pacotes não são compartilhados automaticamente.

## Configurar os segredos no GitHub (ação manual do proprietário)

1. Guarde o kit privado de assinatura Beta em local seguro. Ele inclui um keystore PKCS12 exclusivo de desenvolvimento e os valores de dois secrets.
2. No repositório, abra **Settings > Secrets and variables > Actions > New repository secret**.
3. Adicione `ETERNO_BETA_KEYSTORE_B64` com o conteúdo integral da chave convertida para Base64 (texto de uma linha).
4. Adicione `ETERNO_BETA_STORE_PASSWORD` com a senha do keystore (a senha da chave é a mesma).
5. Solicite uma nova compilação pelo workflow. **Não cole os secrets em issues, comentários, mensagens públicas ou commits.**

A automação verifica a chave `eterno-beta`. Desde a 1.63.0, os **três** pacotes que existem no celular do fundador estão definidos no `app/build.gradle.kts` e assinados com essa mesma chave registrada:

- `Eterno-Studio-Beta.apk` → `com.eterno.visualizer.beta` (Eterno Studio Beta) — **o único publicado**, na release `beta` pelo workflow atual; é o aplicativo oficial e atualiza por cima do Beta instalado.
- `Eterno-Studio.apk` → `com.eterno.visualizer` (Eterno Studio, estável) — variante **aposentada** (1.66.0); assinada no código, **não publicada**.
- `Eterno-Studio-Alpha.apk` → `com.eterno.visualizer.alpha` (Eterno Studio Alpha) — variante **aposentada** (1.66.0); assinada no código, **não publicada**.

**Publicação dos APKs aposentados (opcional, só resgate):** o workflow que compila os três, confere pacote/versionCode/assinatura única antes de publicar (aapt2+apksigner) e sobe os três arquivos na release `beta` está pronto, mas não pôde ser enviado porque o aplicativo GitHub da Muse não tem permissão **Workflows** — o GitHub retorna 403 ao escrever `.github/workflows/build.yml`. Não há caminho alternativo hoje: o CI atual só compila/publica o Beta (nenhum artefato estável/Alpha existe) e o conector GitHub não sobe asset binário de release. O arquivo pronto está guardado com o fundador como `eterno-build-workflow-1.63.yml`. Se um dia ele quiser esses APKs de resgate, entra de um destes dois jeitos: (1) liberar a permissão **Workflows** do aplicativo Muse nas configurações do GitHub (Settings → Applications/GitHub Apps → Muse → permissões) e pedir o envio; ou (2) colar o conteúdo do arquivo em `.github/workflows/build.yml` pela interface web do GitHub. Nada do uso diário depende disso: o caminho dos projetos é o backup completo abaixo, restaurado no Beta pela migração guiada.

Android só atualiza por cima quando pacote **e** assinatura coincidem. As instalações antigas do estável/Alpha provavelmente foram assinadas com chaves debug perdidas (antes dos secrets), então mesmo quando o APK do pacote certo for publicado ele pode ser recusado por assinatura diferente — nesse caso não desinstale: use o backup completo abaixo para levar os projetos. Depois que um pacote estiver instalado com a chave registrada, ele atualiza por cima de si mesmo daí em diante. Sem os secrets, os testes rodam mas nenhum APK é distribuído.

O keystore registrado é a chave de assinatura do projeto; guardá-lo (kit privado) continua sendo obrigatório. Uma futura publicação em loja exigiria avaliar uma chave de produção própria com migração planejada.

## Backup completo (1.63.0) e backup só de configurações

- **Backup completo** (Exportações → Backup completo): um arquivo `.zip` único via seletor de arquivos do Android, com os projetos e as mídias que eles referenciam — música, capa, logo, fundo, vídeo de fundo, imagens de elementos e fonte da letra. Restaurar acrescenta os projetos (nunca apaga os existentes), extrai as mídias para a pasta privada `backup_media/` e já deixa a música vinculada.
- O que não pode ser embutido (arquivo ilegível, mídia grande demais, pasta de cena importada .viz) é listado em avisos na tela ao salvar e ao restaurar — nada some em silêncio.
- **Só configurações**: o JSON leve de antes (formato `eterno-workspace-backup / 1`, até 60 projetos, 4 MB). Não copia músicas; ao restaurar em outra instalação é preciso selecionar as músicas de novo. Backups JSON de versões antigas continuam restaurando.
- Formato do completo: `eterno-workspace-backup / 2` (`backup.json` + `media/NNNN.ext` dentro do ZIP), com limites de tamanho/quantidade e rejeição de caminhos perigosos na restauração.

## Validação manual obrigatória antes de divulgar Beta

- Exportar dois projetos distintos, fechar o app e guardar o JSON em armazenamento fora do app.
- Restaurar o backup sem perder os projetos existentes.
- Conferir que camadas, efeitos, cores e parâmetros são restaurados.
- Revincular as músicas e exportar vídeo.
- Instalar uma segunda compilação **com a mesma chave**, por cima da Beta, sem perder projetos.
- Não remover nem alterar a 5.3 estável ou a Alpha 5.4.1 durante esses testes.

## Verificação de assinatura — 12/11/2026

O proprietário confirmou que cadastrou os dois secrets do GitHub Actions. Este commit dispara uma nova execução do CI para verificar se o APK Beta assinado é publicado. Não registrar os valores dos secrets em logs, commits ou comentários.

## Reteste após correção da senha

O proprietário confirmou atualização do secret de senha. Novo commit apenas para disparar CI e verificar assinatura persistente, sem expor credenciais.
