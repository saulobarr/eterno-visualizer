# HANDOFF — `.viz` com a estrutura do Avee (pausa em 23/11)

## Pedido do fundador
App que recebe e reproduz **qualquer** `.viz` igual ao Avee Player, usando a estrutura do AVRX (`AVRX.zip`, Avee Player Remix 1.1.6; uso autorizado pelo fundador). Tudo no PR [saulobarr/eterno-visualizer#116](https://github.com/saulobarr/eterno-visualizer/pull/116), branch `feat/viz-open-with` (rascunho, CI verde em `9826d11`, sem conflito). Merge só quando o fundador disser "pode mesclar".

## Feito (medido)
- Abrir com / Compartilhar `.viz` (`ExternalVizIntake`, manifest).
- `CrashLog`: crash e travamento (>4 s) aparecem na abertura seguinte com "Copiar".
- Modificadores do Avee e `mvarf` (`AveeVizMeasure`), MotionBlur/RgbSplit/partículas/color key portados.
- Executor genérico `DummyElement` (`AveeGlesDummyPass`): 64 efeitos com o shader original (`assets/avee_dummy_effects.json`).
- Blur do Avee (`AveeGlesBlurPass`) atrás da chave "Blur igual ao Avee (teste)" (padrão desligado).
- CI: `tools/dex_guard/check_registers.py` (≤255 registradores; `VisualizerEditor` = 253) e `tools/shaders/check_avee_effects.py` (64/64).
- Build `./gradlew --no-daemon -q :app:testDebugUnitTest :app:assembleDebug`: exit 0, 509 testes, 0 falhas.

## Não verificado no Redmi
Último APK com os efeitos originais (Skyloom sem faixas, FOV), a chave do Blur e o vigia de ANR.

## Suposições / não calibrado
- `AVEE_RMS_GAIN = 0.5` (`AveeVizAudioRouter`) e `NOMINAL_RMS = 0.2` (partículas): precisam de vídeo Avee × Eterno com a mesma música.
- Tremores: ruído determinístico calibrado pelas tabelas `HandheldMotion` (não é a tabela).
- Blur do Avee: pelo código fica com bloom forte (o `visualizer_181` perde o logo); aguardando comparação do fundador.

## Falta
1. Mirror do Avee (não é `DummyElement`; port próprio). Depois Text e partículas com imagem própria.
2. `visualizer_222.viz` chegou truncado (falta a imagem `7241`): pedir reenvio.
3. Dividir `VisualizerEditor` em composables menores (está em 253 de 255).

## Ferramentas fora do repositório
Harness de render (Robolectric + Mesa via JNA) em
`/tmp/claude-0/-home-user/ab1fc05c-7f54-5fc4-8da7-fda74b3940c6/scratchpad/viz-render-harness/` (`harness.sh on|run|off`); some ao reciclar o container. AVRX descompilado: `jadx` em `AVRX.apk`.

## Próximo passo verificável
Fundador testa o APK de `9826d11` no Redmi (Skyloom, 181, amostra_1, exem) e liga/desliga o Blur do Avee; com o resultado, portar o Mirror e calibrar o RMS.
