# Eterno Studio · Beta 5.4.2 — assinatura persistente

## Por que isso existe

Cada compilação do GitHub Actions sem uma chave de assinatura fixa recebe uma assinatura de debug diferente. O Android impede uma atualização com assinatura diferente; isso não é um bug do aplicativo. **Nunca desinstale a versão antiga para forçar uma atualização antes de criar um backup confiável.**

A 5.4.2 Beta usa o pacote `com.eterno.visualizer.beta`. Ele instala separado da versão estável (`com.eterno.visualizer`) e da Alpha anterior (`com.eterno.visualizer.alpha`). Os dados desses três pacotes não são compartilhados automaticamente.

## Configurar os segredos no GitHub (ação manual do proprietário)

1. Guarde o kit privado de assinatura Beta em local seguro. Ele inclui um keystore PKCS12 exclusivo de desenvolvimento e os valores de dois secrets.
2. No repositório, abra **Settings > Secrets and variables > Actions > New repository secret**.
3. Adicione `ETERNO_BETA_KEYSTORE_B64` com o conteúdo integral da chave convertida para Base64 (texto de uma linha).
4. Adicione `ETERNO_BETA_STORE_PASSWORD` com a senha do keystore (a senha da chave é a mesma).
5. Solicite uma nova compilação pelo workflow. **Não cole os secrets em issues, comentários, mensagens públicas ou commits.**

A automação verifica a chave `eterno-beta`, usa-a apenas para APKs Beta e publica o artefato **Eterno-Studio-Beta-Persistent-Signature** somente quando ambos os secrets estiverem presentes. Caso contrário, os testes continuam sendo executados mas o APK não é distribuído.

O keystore Beta não serve para assinar a versão pública definitiva. O processo de release de produção deve usar uma chave nova e privada, estratégia de backups e migração testada antes de uma atualização pelo mesmo package ID.

## Backup portátil em JSON

- A biblioteca permite **Exportar backup** para um arquivo JSON fora do app.
- **Restaurar** acrescenta projetos, não substitui os existentes.
- O arquivo guarda os nomes e configurações visuais completas de cada projeto, não os arquivos de música.
- É preciso selecionar a música novamente ao restaurar em outra instalação; URIs SAF privadas nunca são exportadas.
- Versão do formato: `eterno-workspace-backup / 1`.
- Limites: até 60 projetos, arquivo de até 4 MB e snapshots de até 180.000 caracteres.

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
