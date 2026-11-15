# Inventário de controles do editor (fase 0 da especificação do painel)

Controle na tela → campo salvo no projeto → onde o renderer usa → templates em que muda o resultado.
"Feline" = Feline e Phonk Pulse (mesmo pipeline). "Outros" = Classic, Aura, Crimson, Reference etc.

| Controle (aba atual) | Campo | Renderer | Feline | Outros |
|---|---|---|---|---|
| Paleta / sólido / gradiente / HEX (Cores) | colorMode, palette, cores | artPalette() em todos os passes | sim | sim |
| Tamanho da composição (Movimento) | radius | escala do disco (MASK/COMPOSE) e geometria | sim | sim |
| Luminosidade | glowStrength | bloom do passe final (composite) | sim (bloom final) | sim |
| Movimento das ondas | fluidStrength | uFluid (Aura/Crimson/Reference/geometria) | **não** | sim |
| Espessura | thickness | uThickness (Aura/Crimson/Reference/geometria) | **não** | sim |
| Velocidade | sceneSpeed | tempo da cena | sim | sim |
| Zoom nos impactos | zoomStrength | zoom da geometria clássica (drawGeometry) | **não** | sim |
| Resposta aos graves | bassStrength | uBass (Aura/Crimson/Reference/geometria) | **não** | sim |
| Orelhas (reação aos graves) | crimson.ringLevel | altura dos bars (MASK) | sim | Crimson |
| Chuva / Fumaça | crimson.particleLevel / atmosphereLevel | COMPOSE / ATMOS | sim | Crimson |
| Tamanho logo 1 / logo 2 | crimson.logoScale / secondLogoScale | COMPOSE | sim | Crimson |
| Impacto no kick | crimson.kickRippleLevel | `impact`: multiplica câmera POST, faíscas e o split do composite | sim | Crimson |
| Movimento aleatório | crimson.motionLevel | deriva da câmera POST e do fundo | sim | Crimson |
| Impacto do kick (avançado) | beatSyncImpact | `impact` (Feline) e impulso da câmera do composite | sim | sim |
| Movimento da câmera (avançado) | shakeStrength | KickCamera no passe final | sim (2ª câmera, agora obedece preset/pilha) | sim |
| Vinheta (avançado) | vignetteStrength | passe final | sim | sim |
| Flash (avançado) | flashStrength | flash do passe final (rota de áudio da câmera) | sim | sim |
| Partículas | particlesEnabled | chuva (Feline) / partículas (outros) | sim | sim |
| Preset de câmera | cameraPreset | PostCamera (POST) + 2ª câmera do composite | sim | não |
| Faíscas no kick + quantidade | sparkEmitter, sparkDensity | Particles2 | sim | não |
| Flash no beat | beatFlash | COMPOSE uFlash (FlashPlan) | sim | não |
| Quadro de impacto | impactFrames | POST uImpactFrame | sim | não |
| Pilha de efeitos | effectStack | PostCamera, flash, impacto, faíscas, split e câmera do composite | sim | não |
| Fundo inteiro/espelhado | backgroundMirrored | ATMOS/COMPOSE | sim | não |
| Troca logo/nome, transição | logoPeriodSeconds, transição | COMPOSE / camada de identidade | sim | parcial |

## Sobreposições encontradas
1. **Duas câmeras no Feline:** a câmera POST (preset + pilha) e a KickCamera do passe final (`shakeStrength`), mais um RGB split extra no passe final. Antes, desligar o "Tranco" na pilha não parava a segunda câmera. **Corrigido (0.8.4):** a segunda câmera e o split extra também obedecem preset e pilha.
2. **Controles sem efeito no Feline:** Movimento das ondas, Espessura, Zoom nos impactos e Resposta aos graves. → Na reorganização das abas, aparecem só nos templates que os usam.
3. **"Impacto no kick" × "Impacto do kick":** dois multiplicadores do mesmo `impact`. → Renomear para "Pulso no kick" (geral) e manter o outro só no Avançado.

## Organização nova (0.8.5, abas Visual / Ritmo / Efeitos / Conteúdo)

| Aba | Simples | Só no Avançado |
|---|---|---|
| Visual | paletas, "uma cor" / gradiente (cor central), tamanho, brilho, movimento das ondas (fora do Feline) | primeira/última cor do gradiente, espessura (fora do Feline), velocidade, movimento aleatório (Feline), elementos Crimson/Reference |
| Ritmo | Feline: bars (reação aos graves) + pulso no kick; outros: resposta aos graves | força do kick detectado, zoom no kick (fora do Feline) |
| Efeitos | partículas, preset de câmera, chuva, fumaça | faíscas, flash no beat, quadro de impacto, movimento da câmera, vinheta, flash da câmera, pilha de efeitos |
| Conteúdo | nome/logo, contador, nome da música, logo 1, imagem de fundo | logo 2, tamanhos dos logos, formato do fundo, troca logo/nome, transições |

Renomeados: "Impacto no kick" → **Pulso no kick**; "Impacto do kick" → **Força do kick detectado**; "Orelhas" → **Bars**; "Luminosidade" → **Brilho**; "Zoom nos impactos" → **Zoom no kick**; "Flash" (avançado) → **Flash da câmera**.

## Deduplicação (0.8.6)
- **Faíscas:** a "Quantidade" na pilha e a "Quantidade de faíscas" em Câmera e atmosfera são o mesmo valor (`sparkDensity`). A pilha só liga/desliga/solo.
- **Flash no beat:** a intensidade na pilha é o mesmo `beatFlash` de Câmera e atmosfera; ativar pela primeira vez continua passando pelo aviso de fotossensibilidade.
- **Quadro de impacto:** força de 0 a 100% (era 0–200%, mas acima de 100% não mudava nada).
- Desligar na pilha guarda o valor; religar volta ao mesmo ponto.
