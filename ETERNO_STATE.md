# ETERNO_STATE — registro contínuo do projeto

**Atualizado:** 2026-11-12. **Fase ativa:** Fase 0 do Prompt Mestre V2.

## Base da fase
- Repositório: `saulobarr/eterno-visualizer`; `main` é antiga (5.3).
- Base de desenvolvimento real: commit `012b4915492d22462a32df52668ab846b0b888c9`, branch `fix/5.6.2-particles-shader-and-viz-parity`, PR #20.
- Base de versão: `0.5.6.2-viz-particles-fix` / versionCode 31.
- CI da base: **sucesso**, GitHub Actions run `43311671424`.
- Teste em Redmi da correção 5.6.2: **não confirmado**. Não declarar quadro final `.viz` corrigido.

## Decisões vinculantes
1. Preservar `VisualizerProjectStore`, `active_visual`, backups, Aura, prévia e MP4.
2. Sem merge automático de fase; exige workflow verde, testes e resumo explícito.
3. Sem alocações por quadro nas próximas alterações de loops críticos.
4. Textos de UI novos em `res/values/strings.xml`, com tradução pt-BR por padrão.
5. Wrapper Gradle 8.9 oficial e SHA-256 verificado; Gradle em CI deve usar `./gradlew`.
6. Projetos `.viz` preservados integralmente; renderizador experimental não é idêntico ao Avee.
7. Código aberto de terceiros somente com licença verificada e atribuição.

## Escopo atual — Fase 0
- Criar README útil, CHANGELOG e este estado.
- Integrar Gradle Wrapper Gradle 8.9 verificado e migrar build CI para `./gradlew`.
- Introduzir recursos Android pt-BR e ícone adaptativo sem alterar o comportamento de edição.
- Planejar migração de pacotes, preservando builds; a movimentação de código funcional é incremental.
- Reavaliar proteção de JUnit; piso conservador só após contagem comprovada no CI.

## Pendências / testes de aceite
- [ ] Wrapper oficial versionado (incluindo JAR binário, scripts e properties).
- [ ] CI executa o Wrapper, produz APK e relatórios JUnit sem falhas.
- [ ] README/CHANGELOG/STATE publicados.
- [ ] Recursos Android e ícone compilam sem regressão.
- [ ] Conferir abertura do projeto 5.3 / 5.6 e assinatura Beta no Redmi.
- [ ] Migração gradual de código em pacotes (sem refatoração massiva).

## Próximo passo
Validar o bootstrap seguro do Wrapper e a compilação do pacote com recursos Android. Depois, modificar o workflow para usar `./gradlew`; remover o bootstrap transitório ao confirmar o JAR versionado. Só declarar a Fase 0 concluída após CI verde e itens de aceite avaliados.

## Riscos conhecidos fora do escopo
- O compositor `.viz` ainda não foi confirmado visualmente após a correção de `uSpriteKind`.
- Alguns efeitos e assets Avee não têm renderização fiel.
- Tempos p50/p95 de GPU, temperatura e sincronização medidos no Redmi permanecem desconhecidos.
