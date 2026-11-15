# Eterno Studio / Eterno Visualizer

Editor e visualizador musical nativo para Android, em Kotlin, Jetpack Compose, OpenGL ES 3.0 e MediaCodec. Destinado a composições em camadas, espectros reativos, templates, edição de projetos e exportação MP4.

> **Estado:** desenvolvimento experimental, uso pessoal. A `main` está na 0.6.5.1 (versionCode 44), com os templates Feline e Phonk Pulse, exportação TikTok e fila de músicas. O marco congelado da Fase 0 é a branch `baseline/0.6.5.1`. O renderizador `.viz` continua experimental e não é idêntico ao Avee.

## Base técnica verificada

- `minSdk 26`, `compileSdk 36`, `targetSdk 35`, Java 17, Gradle **8.14.2**, AGP 8.13.0, Kotlin 2.3.20, Compose BOM 2026.04.01 e Media3 1.10.1.
- Player com Media3; análise de áudio BeatSync por PCM/FFT; tempo de mídia determinístico.
- Renderização GPU em OpenGL ES 3.0; exportação por EGL/MediaCodec e MediaMuxer.
- Projetos locais e backups; importação/editoração de grafos Avee `.viz` na linha experimental.
- Versão atual: `0.6.5.1-rain` (versionCode 44). Estado detalhado em `ETERNO_STATE.md`.

## Compilação

Pré-requisitos: JDK 17 e Android SDK com API 36. O Gradle Wrapper 8.14.2 é o mecanismo preferido para builds reprodutíveis.

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

No Windows: `gradlew.bat :app:testDebugUnitTest :app:assembleDebug`.

A configuração de desenvolvimento instala o app como `com.eterno.visualizer.beta`, separado do pacote estável. Os APKs Beta distribuídos para atualização sobre instalações anteriores **precisam da assinatura persistente** configurada em GitHub Secrets; um APK debug local não tem essa garantia.

### GitHub Actions

O workflow `.github/workflows/build.yml` executa testes unitários, exige relatórios JUnit e compila o APK. O artefato Beta só é publicado quando os Secrets de assinatura persistente estão configurados. Veja `docs/BETA_SIGNING_AND_BACKUP.md`. Nunca suba keystores ou senhas ao Git.

## Organização atual

- `app/src/main/java/com/eterno/visualizer/BeatSync*`, `SpectrumEngine`: análise e sincronização.
- `EternoGpuPreview`, `AveeGles*`, `Aura*`: renderizadores e efeitos GPU.
- `CompositionModel`, `AveeCompositionGraph`, `AveeRenderPlan`: grafos e camadas.
- `EternoExport*`, `ExportAudioTrack`: exportação de áudio e vídeo.
- `StudioWorkspace`, `VisualizerEditor`, `AveeCompositionsPanel`: interface e edição.
- `VisualizerProjectStore`, `StudioProjectLibrary`, `AveeSceneEditStore`: projetos e compatibilidade.

A migração já iniciou com `render/AveeVizCircleGeometry.kt`; a maior parte dos arquivos ainda está em `com.eterno.visualizer`. A migração gradual aos pacotes `audio/`, `render/`, `effects/`, `templates/`, `export/`, `project/` e `ui/` é controlada por testes — não será feita como mudança massiva de comportamento.

## Como desenvolver

**Novo efeito:** criar implementação de passe GPU em classe própria; definir parâmetros com limites e valores padrão; suportar a ordem do grafo; usar tempo de mídia e saída RGBA premultiplicada; testar composição, persistência e exportação. Não marcar suporte `.viz` como fiel sem comparação de quadro.

**Novo template:** compor camadas e efeitos declarados (não apenas trocar cores), com propriedades editáveis; serializar de maneira versionada; testar prévia, exportação e abertura de projetos antigos.

**Novo codec:** consultar as capacidades de `MediaCodecList` no dispositivo; habilitar apenas combinações realmente suportadas; manter H.264/MP4 como fallback testado; validar o arquivo após a exportação.

## Compatibilidade e limites

- Não apagar `VisualizerProjectStore` nem a chave `active_visual`; exigir teste de migração antes de trocar schema.
- Não alterar assinatura Beta, perder projetos ou mesclar experiências experimentais no ramo estável sem testes no Android.
- Compatibilidade visual com Avee não é equivalência ao Avee moderno. A prévia experimental e a reconstrução aproximada devem ser identificadas como tal.
- Não executar dependências não verificadas e respeitar licenças de terceiros. Consulte `THIRD_PARTY_NOTICES.md`.

## Plano de desenvolvimento

O **Prompt Mestre V2** é a referência para as fases, com status mantido em `ETERNO_STATE.md` e mudanças em `CHANGELOG.md`.

0. Infraestrutura e organização sem regressões.
1. Nitidez real da exportação, geometria, pipeline de passes.
2. Biblioteca editável de efeitos e RANDOMDISPLACEMENT.
3. Imagem/logo/transições e 5 templates avançados.
4. Sincronização de áudio medida.
5. Exportação profissional adaptada ao dispositivo.
6. Identidade visual e interface.
7. Verificação final.

Cada fase usa branch própria, testes e CI; validação visual no Redmi não pode ser substituída por CI.


## Eterno Studio V2 — versão candidata de teste

Desenvolvimento incremental em PRs encadeados, sem mesclar à versão estável. A documentação de engenharia está em `ETERNO_STATE.md` e `CHANGELOG.md`. Para ver a evolução e limitações, consulte [Notas da V2](docs/V2_RELEASE_NOTES.md); para a última rodada no Redmi, consulte [Matriz de QA V2](docs/V2_FINAL_QA_REDMI.md).

**Importante:** Build/JUnit aprovado não comprova fidelidade visual do Avee nem estabilidade de renderização 2K no aparelho. Faça o teste da Beta assinada antes de aprovar a release.
