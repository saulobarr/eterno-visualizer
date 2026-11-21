---
name: bloco-eterno
description: Fecha um bloco de desenvolvimento do Eterno Studio pelo protocolo 0.4 do documento-mestre (versão, ETERNO_STATE, shaders, testes, PR em português). Use ao terminar a implementação de um bloco, antes de abrir o PR.
disable-model-invocation: true
---

# Fechar um bloco (protocolo 0.4 de docs/ETERNO_MASTER_v3.md)

Um bloco = um tema = um PR, numa branch `lyrics/…`, `spectrum/…`, `fix/…`, `ci/…` ou `docs/…`.

1. **Versão:** suba `versionCode` (+1) e `versionName` (`X.Y.Z.W-apelido`) em `app/build.gradle.kts`.
2. **ETERNO_STATE.md:** acrescente uma linha `- [ ] X.Y.Z.W Nome do bloco. O que mudou para o fundador, onde fica na interface, decisões, limitações. Testes: N (NovaClasseTest com K).` antes de `- BACKLOG (fundador 15/11`. Só vira `- [x]` depois que o fundador aprovar no Redmi.
3. **Testes JVM** cobrindo a lógica nova (pura, sem Android, sempre que der). Se mexer em gesto ou tela, verifique com Robolectric só temporariamente (dependências fora do commit).
4. **Antes do PR, rode e mostre o resultado:**
   - `python3 tools/shaders/check_shaders.py app/src/main/java` (precisa de 49+/49+ e todos os pares ligados);
   - `./gradlew --no-daemon -q :app:testDebugUnitTest :app:assembleDebug` e conte testes/falhas nos XML de `app/build/test-results/testDebugUnitTest/`.
5. **Commit** em inglês (`feat(lyrics): …`, `fix(…)`, `ci: …`), com as linhas de atribuição da sessão.
6. **PR em rascunho**, título e corpo em português, com as seções: O que muda para o fundador · Como funciona · Verificação · Limitações/Fica para depois. Use `gh api repos/saulobarr/eterno-visualizer/pulls` (GraphQL não funciona nesta sessão).
7. Gere o APK de teste (`/apk-teste`) e entregue com um checklist de 3 a 5 passos.
8. **Regras:** no máximo 3 ou 4 blocos sem teste no Redmi; merge só com CI verde e quando o fundador disser explicitamente "pode mesclar"; depois do merge confira a release `beta`.
