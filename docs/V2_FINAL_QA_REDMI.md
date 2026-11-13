# Eterno Studio V2 — roteiro de aceitação no Redmi

**Estado:** testes reais pendentes. Este documento não substitui validação no aparelho.
**Regra:** realizar a sequência somente depois de obter a última Beta assinada; não apagar a versão estável 5.3 nem os backups.

## Preparação
1. Fazer backup dos projetos/arquivos de música e guardar a Beta anterior.
2. Instalar somente o artefato `Eterno-Studio-Beta-Persistent-Signature` da CI da branch `phase-7-v2-release-candidate-qa` (pacote `com.eterno.visualizer.beta`).
3. Anotar modelo Redmi, versão Android, RAM livre, versão instalada, SHA do commit, temperatura inicial e música utilizada.
4. Usar uma música com batidas nítidas e um projeto `.viz` original que já havia apresentado quadro escuro, sem modificar o arquivo original.

## Matriz de testes funcionais (nenhuma linha pré-aprovada)

| ID | Procedimento no Redmi | Critério observável | Resultado |
|---|---|---|---|
| A01 | Abrir Beta com projeto antigo 5.3/5.6 e reabrir após salvar | Nome, cores, camadas, keyframes e áudio preservados; app estável permanece instalado | ⏳ |
| A02 | Backup e restauração de 2 projetos | Itens mantidos, permissões SAF explícitas, nenhum arquivo original sobrescrito | ⏳ |
| V01 | Abrir cinco templates: Nebula Pulse, Neon Grid, Liquid Aura, Kaleido Bloom, Cinematic EQ | Cinco cenários distintos, sem preto indevido, barras/partículas legíveis | ⏳ |
| V02 | Inserir foto horizontal/vertical/EXIF e logo | Enquadramento sem esticar, rotação correta, parallax e cor estáveis | ⏳ |
| V03 | Percorrer 15 transições com logo e nome diferentes | Cada efeito realmente transforma/mascara imagens, sem piscar ou desaparecer | ⏳ |
| V04 | Testar 15 efeitos GLSL, RANDOMDISPLACEMENT, FOV e 3DBOX | Aplicação de parâmetros, salvamento e reabertura sem crash | ⏳ |
| V05 | Importar `.viz` com 22 composições/69 elementos | Todos os dados preservados; usar Frame Inspector para identificar camadas pretas, sem alegar paridade 1:1 | ⏳ |
| V06 | Comparar composição problemática com o Avee no mesmo tempo da música | Registrar capturas lado a lado e componentes ausentes; não aprovar fidelidade sem evidência | ⏳ |
| B01 | Reproduzir kick, caixa e hi-hat em faixa com eventos conhecidos | Resposta ligada ao evento selecionado; anotar erro de sincronia em ms | ⏳ |
| B02 | Ir a 30s, voltar a 5s, repetir e exportar | Mesma composição ao mesmo timestamp, sem fase de animação aleatória | ⏳ |
| B03 | Alternar alto-falante, fone com fio e Bluetooth | Cada perfil mantém seu offset, comparar flash/clique em vídeo gravado | ⏳ |
| E01 | Exportar prévia 5s, AVC/H.264 + AAC, 1080p/30 | Arquivo abre, áudio presente e sincronizado, resolução exata e sem travadas | ⏳ |
| E02 | Exportar 20s em 2K/30, AVC + AAC | MediaExtractor confere codec/duração/dimensões; arquivo reproduzido sem corrupção | ⏳ |
| E03 | Testar HEVC/60, AV1/VP9 somente se UI permitir | Codificador real aceito; VP9 em WebM sem áudio AAC; sem fallback silencioso | ⏳ |
| E04 | Durante exportação sair para editor e Tela Inicial do Android | Serviço foreground continua com notificação, barra de progresso, arquivo final validado | ⏳ |
| E05 | Cancelar pela notificação e pelo aplicativo | Exportação interrompe, arquivo incompleto removido, app pode iniciar outra exportação | ⏳ |
| E06 | Exportar música longa (até 10 min) com conversão AAC | Memória não cresce indefinidamente, spool temporário limpo depois | ⏳ |
| U01 | Navegar no modo Essencial e Avançado, portrait/landscape | Prévia e controles acessíveis, sem sobreposição nem corte | ⏳ |
| U02 | Aumentar texto 130%, usar TalkBack | Botões importantes com rótulos e toque adequado; anotar falhas | ⏳ |
| P01 | Prévia 60s e exportação 2K/30 repetida | Anotar FPS, CPU p50/p95, aquecimento, RAM, throttling e quedas | ⏳ |

## Indicadores para registrar

- **Comparação antes/depois BeatSync:** música, BPM real conhecido, kick/snare/hat ground truth, precisão, recall, maior erro e mediana do erro absoluto (ms). Testes sintéticos da CI não são medição física.
- **CPU:** painel de desempenho apresenta p50/p95/p99 de desenho CPU; NÃO confundir com p95 GPU. Para GPU real, usar profiler compatível se disponível.
- **Exportação:** codec, FPS pedido/real, bitrate, dimensões, duração, tamanho, tempo de exportação, consumo de RAM e temperatura.
- **Imagem:** anexar captura do mesmo timestamp em prévia e MP4 e, quando houver `.viz`, comparativo com o Avee. A ausência de testes visuais impede declarar fidelidade.

## Como relatar um problema

Informar ID da linha, commit SHA, modelo e Android, música/tempo, comportamento esperado e observado, prints do Frame Inspector e trecho do vídeo (se permitido).

**Aprovação final** exige APK assinado funcional, nenhum crash crítico, exportações validadas, compatibilidade de projetos e inspeção visual. Marcar ✅ só após executar no aparelho.