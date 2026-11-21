---
name: apk-teste
description: Gera o APK "Eterno Teste" da branch atual, que instala ao lado do Eterno Studio Beta no Redmi (pacote .teste, nome próprio), e entrega ao fundador. Use quando o fundador pedir o app para testar ou depois de abrir um PR de bloco.
disable-model-invocation: true
---

# APK de teste lado a lado

O APK oficial só sai pela release `beta` depois do merge na `main` (a cota de artefatos do GitHub é GB-hora mensal e não volta). Para o fundador testar um PR antes do merge, gere o APK de teste:

1. Garanta a árvore limpa (`git status`), testes e shaders verdes.
2. Rode `bash .claude/skills/apk-teste/build-test-apk.sh <pasta-de-saída>`, com a pasta de rascunho da sessão como saída. O script troca o pacote para `com.eterno.visualizer.teste` e o nome para "Eterno Teste X.Y.Z", compila e **sempre** restaura os dois arquivos (mesmo se falhar).
3. Confira com `aapt2 dump badging <apk> | grep -E "^package|application-label"` que o pacote termina em `.teste`.
4. Confirme `git status` limpo e envie o arquivo ao fundador (SendUserFile, display attach).
5. Diga em português simples: instala ao lado do Beta sem substituir; projetos não vêm junto (usar Exportações → Fazer backup no Beta e Restaurar no teste); e um checklist de 3 a 5 passos do que testar.

Nunca publique esse APK numa release: ele é assinado com a chave de debug da sessão, não com a chave persistente do Beta.
