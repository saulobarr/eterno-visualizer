# Eterno Studio 5.4.7 — Crimson · Avee Flow (Beta experimental)

**Branch:** `feat/5.4.7-crimson-aveestyle`; base `feat/5.4.6-aura-foundation`.
**Android:** versionCode 20, Beta com mesmo applicationIdSuffix `.beta` e assinatura persistente do Actions.

## Origem e escopo

A referência enviada pelo criador contém o projeto `Template_Aveeplayer.viz` e duas capturas 9:16 do template SAULO SONGS. O arquivo .viz é um ZIP com `scene.json`, `visualizer_1.json` e imagens incorporadas. O scene.json v10 possui **22 composições** e **6 camadas Bars/Segments** (com ShapePath Circle), além de AudioProvider, Image, Text {TimeCurrent}, Particles, MotionBlur, Blur, RGB Split, Edge e Mirror.

Esta versão **não converte .viz nem executa shaders/assets do Avee**. A implementação nativa reproduz os elementos-chave pedidos e utiliza o motor original e legalmente independente do Eterno: 64 bandas FFT PCM e eventos de kick cronometrados do Aura.

## Implementado
- Novo preset `Crimson · Avee Flow` e cena `CRIMSON`, preservando `AURA` original.
- Shader GLES 3.0 isolado `CrimsonAveeShader.kt`, compilado sob demanda; ring central orgânico reativo, arcos acima do anel, **dois fluxos laterais** dependentes de FFT, partículas e blur via FBO/bloom.
- Cores e gradiente HEX editáveis, tamanho `radius`, espessura `thickness` e pose da camada SPECTRUM; sem quadrados/guias brancos.
- Logo PNG/JPEG/WebP importado com seletor Android `OpenDocument`, URI de leitura persistida. Se inacessível, faz fallback para o texto.
- Nome/texto central editável, alternância periódica logo/nome com crossfade baseado **apenas no tempo da mídia**, não no relógio de frames.
- Cronômetro opcional abaixo do círculo, usando a mesma mídia/reprodução do exportador.
- Editor e exportador compartilham `EternoGpuRenderer` e o mesmo contexto de leitura do logo; snapshots JSON permanecem versão 3, compatíveis com backups anteriores.
- Correção localizada do Aura: os controles já existentes de tamanho, espessura e posição passam a alimentar seus uniforms GLSL, **sem mudar os valores padrão**.
- Os FBOs de Aura e Crimson usam ajuste de aspecto preservado para 9:16 e 1:1; as cenas legadas não são alteradas.

## Limitações honestas
- Não é possível afirmar 99% de fidelidade sem rodar renderizações lado a lado: nem a sincronização perceptiva nem os efeitos de fluxo 3D/motion blur do Avee foram medidos no Redmi.
- Os seis Bars circulares proprietários do .viz foram reinterpretados como ring e dois fluxos orgânicos, não mapeados parâmetro por parâmetro. Image masks/RGB Split/Mirror do Avee não são implementações binariamente idênticas.
- O logo usa a URI do documento selecionado, não embute os bytes no backup JSON. Se o arquivo desaparecer ou o backup migrar de celular, reimportar manualmente. Nunca desinstalar o app Beta sem backup.
- O cronômetro e logo usam texturas RGBA 512x256 que só são atualizadas quando o conteúdo muda. Para textos longos, há limite de 24 caracteres e duas linhas.
- GLSL compila no **driver do aparelho** em tempo de uso. CI Kotlin não prova compatibilidade OpenGL em Redmi nem estabilidade térmica.
- Personalização do número/estilo de segmentos do Aura e do Crimson não existe nesta versão: o editor oculta controles sem efeito para esses templates.
- Caso o novo shader não compile, retorna fundo escuro, sem afetar as cenas antigas.

## QA no Redmi — obrigatório antes de chamar estável

1. Salvar backup JSON fora do aparelho. Instalar v20 assinada **por cima** da v19 (nunca desinstalar).
2. Criar um projeto com `Crimson · Avee Flow`, anexar música e esperar BeatSync READY.
3. Confirmar anel orgânico, dois espectros externos visíveis e reativos, arcos superiores e fundo vermelho sem quadrados brancos. Comparar com o vídeo/capturas enviados e anotar diferenças.
4. Em Visual, alterar tamanho do núcleo. Em Avançado > Camadas, editar tamanho e posição da camada ESPECTRO; em Estética, testar HEX. Verificar reação **na prévia**.
5. Em Projeto, editar SAULO SONGS; importar PNG com transparência. Observar alternância 6 s logo/6 s texto e crossfade; variar duração e desativar cronômetro.
6. Exportar MP4 1080p 30 FPS de 15 s; comparar mesmos timestamps com a prévia. Depois testar 2K/30 FPS e procurar cortes na borda, bloom exagerado, falhas no logo/timecode, travamentos.
7. Salvar, reabrir projeto e verificar tamanho, título, URI e período. Migrar backup é operação separada: a logo pode exigir reimportação.
8. Testar Aura original (incluindo controle de tamanho), Prism Orb e Chrome Pulse como regressão. Anotar CPU p50/p95/p99, FPS, aquecimento e custo de export.
9. Se tudo ficar preto em Crimson, enviar Logcat `EternoCrimson`; em Aura, `EternoAura`; em FBO, `EternoGPU`.
10. Só promover a PR após passar Android CI e QA real no Redmi.

Não instalar APK sem assinatura persistente e nunca alterar os dados da versão 5.3 estável.
