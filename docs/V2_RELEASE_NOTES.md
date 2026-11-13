# Eterno Studio V2 — release candidate técnica

## O que o código já oferece

- Fase 0: wrapper Gradle 8.9, CI com testes, recursos e documentação.
- Fase 1: buffer de geometria com crescimento limitado, diagnóstico de omissões e alvos EGL nativos preservados.
- Fase 2: 15 efeitos pós-processados GLSL, RANDOMDISPLACEMENT determinístico e 11 famílias de elementos editáveis; 3DBOX ainda é wireframe.
- Fase 3: cinco templates premium, miniaturas próprias, imagens EXIF e 15 transições de logo/nome configuráveis.
- Fase 4: ritmo PCM multibanda, kick/caixa/chimbal, BPM, grade e drops, perfis de latência e cache versionado.
- Fase 5: H.264/HEVC/AV1 MP4 quando permitido, VP9 WebM sem AAC, modos CQ/VBR/CBR, service foreground, verificação de arquivo e spool AAC em disco (aperfeiçoado na Fase 7).
- Fase 6: design system Material3 grafite/cobre, tela própria de exportação e elementos com toque ampliado.
- Fase 7: regressões de stream/arquivo, verificação CI, roteiro de aceitação Redmi e changelog de entrega.

## Segurança, compatibilidade e limites

- Nenhuma fase é integrada automaticamente à `main` antiga. Todos os PRs estão em branches encadeados e rascunhos.
- Versão 5.3 permanece estável; app debug usa `applicationIdSuffix = .beta` com assinatura persistente configurada no CI.
- O modelo de projeto v3 e a chave `active_visual` permanecem. Projeto `.viz` original é preservado mesmo quando a renderização experimental não alcança paridade Avee.
- Kotlin, Compose, Android GLES/MediaCodec e códigos GLSL escritos no projeto; sem dependência de FFmpegKit arquivada nem novos shaders copiados sem licença.
- Testes JUnit e compilação NÃO substituem teste GPU real, aquecimento ou comprovação da fidelidade dos templates.
- Exportação longa é limitada pelas regras existentes (até 10 minutos). AAC convertido usa spool app-private com limite de 64 MiB e limpa na conclusão/cancelamento.
- VP9 WebM exporta apenas vídeo. AV1 MP4 depende de Android API 34+ e encoder compatível; não escolher codec automaticamente sem informar.
- Android 13+ solicita permissão de notificação ao exportar, mas o usuário pode negar e o sistema ainda pode limitar a visibilidade.

## Aceitação

Rodar o roteiro [V2_FINAL_QA_REDMI.md](V2_FINAL_QA_REDMI.md). Se algum teste falhar, abrir issue com passos e diagnóstico. Só promover à distribuição pública após o resultado físico e nova rodada verde de CI.