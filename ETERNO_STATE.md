# ETERNO_STATE — registro contínuo do projeto

**Atualizado:** 2026-11-15. **Fase ativa:** Fase 0 do documento-mestre v2.0 (baseline e diagnóstico), com a Fase 1 começando pelos blocos que não mudam o visual.

## Base
- `main` = `0.6.5.1-rain` (versionCode 44), commit `5cdf6e3`.
- Marco congelado: branch `baseline/0.6.5.1` (o proxy do agente não permite criar tags; a branch cumpre o papel).
- Provas no Redmi desta base: dois MP4 1080×1920 a 30 FPS exportados em 14/11 (Feline e Phonk Pulse), 450 quadros exatos em 15 s, cor BT.709.
- Não confirmado no Redmi: renderizador `.viz` experimental, 60 FPS na prévia, 2K e 4K.
- Branch sem mesclar: `feat/ears-layers` (orelhas em camadas e no formato do desenho) — aguarda decisão do fundador.

## Decisões vinculantes
1. Preservar `VisualizerProjectStore`, `active_visual`, backups, Aura, Feline, Phonk Pulse, prévia e MP4.
2. Toda mudança de comportamento atrás de chave, com o caminho antigo como padrão até o aceite no Redmi.
3. Animação sempre por tempo absoluto da mídia; nada por contagem de quadros.
4. Sem alocações por quadro em loops críticos novos.
5. Wrapper Gradle 8.14.2 com SHA-256 verificado; CI usa `./gradlew`.
6. Projetos `.viz` preservados integralmente; o renderizador experimental é de melhor esforço.
7. Código de terceiros somente com licença verificada e atribuição.

## Fase 0 — blocos
- [x] 0.1 Base congelada (`baseline/0.6.5.1`), este arquivo e o README atualizados.
- [ ] 0.2 CI compila todos os shaders GLSL ES do código (`tools/shaders/`); emulador com quadros de referência fica para a próxima etapa.
- [ ] 0.3 Auditoria de sync: faixa de cliques e medidor (`tools/sync_audit/`). Falta o fundador exportar os arquivos de teste.
- [ ] 0.4 Diagnóstico `.viz`: teste da cortina de introdução no Redmi, correção do alpha ao quadrado.
- [ ] 0.5 Linha de base de desempenho: medidor do intervalo real entre quadros no HUD; falta gravar no Redmi.
- [ ] 0.6 Faixas de teste escolhidas pelo fundador.

## Achados da auditoria (14–15/11)
- Áudio do MP4 começa 45–55 ms depois da imagem (atraso inicial do encoder AAC não compensado).
- Blend "Alpha" do `.viz` multiplica o alpha por ele mesmo a cada composição.
- Cortina preta de introdução do template de referência cobre a tela por 7–9% da música.
- Rotação reinicia o editor (estado em `remember`).
- Exportação sem wake lock; validador aceita 10% de erro de duração.

Relatório completo: documento "Eterno Studio — mapa, auditoria e plano das Fases 0 e 1".
