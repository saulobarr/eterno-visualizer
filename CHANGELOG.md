# Changelog — Eterno Studio

Mudanças técnicas registradas em ordem cronológica, separando código, CI e teste real no dispositivo.

## [Em desenvolvimento] — Fase 0 / Prompt Mestre V2 — 2026-11-12

- Documentação do projeto, arquitetura, limites de compatibilidade e roteiro para efeitos, templates e codecs.
- Registro operacional `ETERNO_STATE.md`.
- Gradle Wrapper 8.9 **oficial** versionado (JAR SHA-256 confirmado pelo workflow de bootstrap); CI passa a usar `./gradlew`.
- Recursos Android em pt-BR com identidade adaptativa, sem alterar o motor de renderização.
- Migração incremental de `AveeVizCircleGeometry` para `render/`, com importadores e testes adaptados.
- Migração inicial de rótulos do painel Avee para `strings.xml` em pt-BR.
- **Status:** implementar e validar em CI; a Fase 0 não está aprovada sem pipeline verde.

## [0.5.6.2-viz-particles-fix] — base anterior

- Corrigido `uSpriteKind` ausente no fragment shader de partículas GLES 3.0; teste de contrato incluído.
- GitHub Actions: execução da base aprovada.
- Reprodução fiel do `.viz` completo no Redmi: **não confirmada**.

## [0.5.6.1-viz-source-port] — base experimental

- Referência técnica em Avee Open Player (Apache-2.0) para geometria e blend.
- Gaussian Blur em GLES baseado em GPUImage (Apache-2.0).
- Opção separada para recriação aproximada usando camadas originais do `.viz`.

## Linha 5.3–5.6

Consultar `docs/STAGE_*.md`, PRs e GitHub Actions para histórico detalhado. A versão estável e o motor Aura devem continuar preservados.
