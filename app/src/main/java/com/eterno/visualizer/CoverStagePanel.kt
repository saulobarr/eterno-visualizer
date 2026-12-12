package com.eterno.visualizer

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.components.EternoChip
import com.eterno.visualizer.ui.theme.EternoColors
import kotlin.math.roundToInt

/**
 * Every Cover Stage control, grouped the way a creator thinks about the picture:
 * the cover, the blurred background, the beat, the drift, the distortions and the
 * extras. Each value is read by the same shader in the preview and in the MP4.
 */
@Composable
internal fun CoverStagePanel(
    settings: VisualizerSettings,
    onSettingsChange: (VisualizerSettings) -> Unit,
    onPickImage: () -> Unit,
    musicName: String = "",
    onPickLogo: () -> Unit = {},
    safeZone: SafeZones.Platform = SafeZones.Platform.NONE,
    onSafeZone: (SafeZones.Platform) -> Unit = {},
    portrait: Boolean = false
) {
    val context = LocalContext.current
    var hasKit by remember { mutableStateOf(CoverChannelKit.load(context) != null) }
    val c = settings.cover
    // Double-tap / ↺ restores the value of the current style, not a global default.
    val d = if (c.layout == CoverLayout.VITRINE) CoverStageControls.vitrine() else CoverStageControls.spotlight()
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    // Sliders are range-bound; the renderer and the project store sanitize the rest.
    fun set(next: CoverStageControls) = onSettingsChange(settings.copy(cover = next))
    val muted = EternoColors.Muted

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (portrait) {
            PersonalizationGroup("▣", "Área segura dos Shorts",
                "Mostra na prévia onde ficam os botões e a legenda do app (não sai no vídeo)", true) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SafeZones.Platform.values().forEach { pl ->
                        EternoChip(label = pl.label, selected = safeZone == pl, onClick = {
                            haptics.tick(); onSafeZone(pl)
                        })
                    }
                }
                if (safeZone != SafeZones.Platform.NONE) {
                    val aspect = CoverSafeZones.aspectOf(portrait = true)
                    val hits = CoverSafeZones.check(c, safeZone, aspect)
                    if (hits.isEmpty()) {
                        Text("Tudo livre: nada importante fica sob a interface do ${safeZone.label}.",
                            color = muted, fontSize = 11.sp)
                    } else {
                        hits.forEach { h ->
                            Text("⚠ " + CoverSafeZones.describe(h), color = EternoColors.Error, fontSize = 12.sp)
                        }
                        val moved = CoverSafeZones.fix(c, safeZone, aspect)
                        if (CoverSafeZones.check(moved, safeZone, aspect).isEmpty()) {
                            TextButton(onClick = { haptics.tick(); set(moved) }) {
                                Text("Mover para a área segura", fontSize = 12.sp)
                            }
                        } else {
                            Text("Só mover não basta: a capa e o nome são mais altos que a faixa livre.",
                                color = muted, fontSize = 11.sp)
                            TextButton(onClick = { haptics.tick(); set(CoverSafeZones.fitByShrinking(c, safeZone, aspect)) }) {
                                Text("Diminuir até caber", fontSize = 12.sp)
                            }
                        }
                        Text("Os botões da lateral não entram no aviso: o que fica no centro passa livre por eles. " +
                            "A largura dos textos é estimada; confira na prévia.", color = muted, fontSize = 11.sp)
                    }
                }
            }
        }
        PersonalizationGroup("★", "Looks prontos e kit do canal",
            "Um toque troca todos os efeitos; a capa, o fundo, os textos e o logo ficam", true) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverLook.values().forEach { look ->
                    EternoChip(label = look.label, selected = false, onClick = {
                        haptics.tick(); set(CoverLooks.apply(look, c))
                    })
                }
            }
            Text(CoverLook.values().joinToString("\n") { "${it.label}: ${it.subtitle}" },
                color = muted, fontSize = 11.sp)
            Text("Kit do canal", color = EternoColors.Text, fontSize = 12.sp)
            Text("Salve o seu visual (efeitos, assinatura, logo e textos) uma vez: todo projeto novo da Capa " +
                "já começa com ele.", color = muted, fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = {
                    haptics.tick(); CoverChannelKit.save(context, settings); hasKit = true
                }) { Text(if (hasKit) "Atualizar kit" else "Salvar como kit", fontSize = 12.sp) }
                if (hasKit) {
                    TextButton(onClick = {
                        haptics.tick()
                        CoverChannelKit.load(context)?.let { onSettingsChange(CoverChannelKit.applyTo(it, settings)) }
                    }) { Text("Aplicar kit", fontSize = 12.sp) }
                    TextButton(onClick = {
                        haptics.tick(); CoverChannelKit.clear(context); hasKit = false
                    }) { Text("Apagar kit", fontSize = 12.sp) }
                }
            }
        }

        CoverPlayerGroup(c, ::set)

        PersonalizationGroup("01", "Capa", "O quadrado nítido no centro", true) {
            Text("Estilo", color = EternoColors.Text, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverLayout.values().forEach { layout ->
                    EternoChip(label = layout.label, selected = c.layout == layout, onClick = {
                        haptics.tick(); set(c.copy(layout = layout))
                    })
                }
            }
            Text(c.layout.subtitle, color = muted, fontSize = 11.sp)
            TextButton(onClick = {
                haptics.tick()
                set(if (c.layout == CoverLayout.VITRINE) CoverStageControls.vitrine()
                    else CoverStageControls.spotlight())
            }) { Text("Restaurar todos os ajustes deste estilo", fontSize = 12.sp) }
            FelineImageRow("Imagem da capa", settings.backgroundImageUri, onPickImage) {
                onSettingsChange(settings.copy(backgroundImageUri = ""))
            }
            Text(if (settings.backgroundImageUri.isBlank())
                "Sem imagem escolhida: usa a capa embutida na música (ou um cartão com o nome dela)."
                else "A imagem escolhida vale para o quadrado e para o fundo.",
                color = muted, fontSize = 11.sp)
            if (c.playerOn) {
                Text("Com o player dos Shorts ligado, a capa fica no cartão: posição e \"Mostrar a capa\" valem quando o player está desligado.",
                    color = muted, fontSize = 11.sp)
            } else CompactToggle("Mostrar a capa", c.coverVisible) { set(c.copy(coverVisible = it)) }
            if (!c.coverVisible && !c.playerOn) {
                Text("Sem o quadrado: o fundo, os efeitos e o nome ocupam a tela. A imagem ainda colore o fundo e os efeitos.",
                    color = muted, fontSize = 11.sp)
            }
            Text("Tamanho", color = EternoColors.Text, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // Quick sizes; the sliders below fine-tune them.
                listOf("Mini" to (.22f to .80f), "Pequena" to (.40f to .80f), "Média" to (.62f to .80f),
                    "Grande" to (.84f to .80f), "Enorme" to (1f to .92f), "Tela toda" to (1.25f to 1f)).forEach { (name, v) ->
                    EternoChip(label = name, selected = c.coverSize == v.first && c.coverFit == v.second, onClick = {
                        haptics.tick(); set(c.copy(coverSize = v.first, coverFit = v.second))
                    })
                }
            }
            CompactLevel("Tamanho", c.coverSize, CoverStageControls.MIN_COVER..CoverStageControls.MAX_COVER,
                display = "${(c.coverSize * 100).toInt()}% da altura", default = d.coverSize) { set(c.copy(coverSize = it)) }
            CompactLevel("Largura máxima", c.coverFit, CoverStageControls.MIN_FIT..1f,
                display = "${(c.coverFit * 100).toInt()}% da largura", default = d.coverFit) { set(c.copy(coverFit = it)) }
            Text("A capa usa o menor dos dois: em tela deitada manda o tamanho; nos Shorts (em pé), a largura máxima.",
                color = muted, fontSize = 11.sp)
            if (!c.playerOn) {
                CompactLevel("Posição horizontal", c.coverX, -1f..1f, display = CoverStageMath.offsetLabel(c.coverX),
                    default = 0f) { set(c.copy(coverX = it)) }
                CompactLevel("Posição vertical", c.coverY, -1f..1f, display = CoverStageMath.offsetLabel(c.coverY),
                    default = 0f) { set(c.copy(coverY = it)) }
            }
            if (!c.playerOn) {
                Text("Formato", color = EternoColors.Text, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverShape.values().forEach { shape ->
                        EternoChip(label = shape.label, selected = c.coverShape == shape, onClick = {
                            haptics.tick(); set(c.copy(coverShape = shape))
                        })
                    }
                }
            }
            if (c.coverShape.spins && !c.playerOn) {
                Text(when (c.coverShape) {
                    CoverShape.CD -> "A capa vira um CD impresso que gira, com o brilho de arco-íris e o centro transparente."
                    CoverShape.CASSETTE -> "A capa vira a etiqueta de uma fita cassete. Os carretéis giram e a fita passa " +
                        "de um lado para o outro conforme a música avança."
                    else -> "A capa vira o selo de um disco de vinil que gira com a música."
                }, color = muted, fontSize = 11.sp)
                CompactLevel(if (c.coverShape == CoverShape.CASSETTE) "Velocidade dos carretéis" else "Velocidade do disco",
                    c.vinylSpeed, 0f..1f, display = "${CoverVinyl.rpm(c).roundToInt()} rpm", default = d.vinylSpeed) {
                    set(c.copy(vinylSpeed = it))
                }
                if (c.coverShape == CoverShape.VINYL) {
                    CompactLevel("Tamanho do selo", c.vinylLabel, 0f..1f, default = d.vinylLabel) {
                        set(c.copy(vinylLabel = it))
                    }
                }
                CompactToggle(if (c.coverShape == CoverShape.CASSETTE) "Rebobinar no drop" else "Scratch no drop",
                    c.vinylScratch) { set(c.copy(vinylScratch = it)) }
                Text("Antes de cada drop " + (if (c.coverShape == CoverShape.CASSETTE) "os carretéis voltam" else "o disco é puxado para trás") +
                    " e solta na batida. Precisa da análise da música." +
                    (if (c.coverShape != CoverShape.CASSETTE) " Os visualizadores em círculo (Círculo de barras, Órbita, " +
                        "Ondas sonoras) combinam melhor com o disco." else ""),
                    color = muted, fontSize = 11.sp)
            } else {
                CompactLevel("Cantos arredondados", c.coverRadius, 0f..1f, default = d.coverRadius) {
                    set(c.copy(coverRadius = it))
                }
            }
            if (CoverShatter.applies(c)) {
                CompactToggle("Quebrar no drop", c.shatterEnabled) { set(c.copy(shatterEnabled = it)) }
                if (c.shatterEnabled) {
                    Text("Em cada drop a capa se quebra em cacos de vidro que voam em 3D e voltam ao lugar. " +
                        "Precisa da análise da música.", color = muted, fontSize = 11.sp)
                    CompactLevel("Cacos", c.shatterPieces, 0f..1f,
                        display = "${CoverShatter.grid(c) * CoverShatter.grid(c) * 2}", default = d.shatterPieces) {
                        set(c.copy(shatterPieces = it))
                    }
                    CompactLevel("Força da explosão", c.shatterForce, 0f..1f, default = d.shatterForce) {
                        set(c.copy(shatterForce = it))
                    }
                    CompactLevel("Duração", c.shatterTime, 0f..1f,
                        display = "%.1f s".format(CoverShatter.lengthSec(c)), default = d.shatterTime) {
                        set(c.copy(shatterTime = it))
                    }
                }
            }
            CompactLevel("Sombra", c.coverShadow, 0f..1f, default = d.coverShadow) { set(c.copy(coverShadow = it)) }
            CompactLevel("Halo na cor da capa", c.coverGlow, 0f..1f, default = d.coverGlow) {
                set(c.copy(coverGlow = it))
            }
            CompactLevel("Ângulo 3D", c.coverTilt, 0f..1f, default = d.coverTilt) { set(c.copy(coverTilt = it)) }
            CompactLevel("Borda", c.coverBorder, 0f..1f, default = d.coverBorder) { set(c.copy(coverBorder = it)) }
            if (c.coverBorder > 0f) {
                HexSetting("Cor da borda (#RRGGBB)", c.coverBorderColor) {
                    // Keep typing free; the saved value is validated by sanitized().
                    onSettingsChange(settings.copy(cover = c.copy(coverBorderColor = it)))
                }
            }
        }

        PersonalizationGroup("02", "Fundo", "A capa desfocada, preto ou uma cor profunda", true) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverBgMode.values().forEach { mode ->
                    EternoChip(label = mode.label, selected = c.bgMode == mode, onClick = {
                        haptics.tick(); set(c.copy(bgMode = mode))
                    })
                }
            }
            Text(c.bgMode.subtitle, color = muted, fontSize = 11.sp)
            if (c.bgMode == CoverBgMode.DEEP) {
                Text("A cor vem de \"Cor, velocidade e reação\" nos Efeitos 2.0.", color = muted, fontSize = 11.sp)
            }
            if (c.bgMode == CoverBgMode.PHOTO) {
            CompactLevel("Desfoque", c.bgBlur, 0f..1f, default = d.bgBlur) { set(c.copy(bgBlur = it)) }
            CompactLevel("Ampliação", c.bgZoom, 1f..2.5f, display = "×" + "%.2f".format(c.bgZoom),
                default = d.bgZoom) { set(c.copy(bgZoom = it)) }
            CompactLevel("Brilho", c.bgBrightness, .1f..1.2f, default = d.bgBrightness) {
                set(c.copy(bgBrightness = it))
            }
            CompactLevel("Saturação", c.bgSaturation, 0f..1.6f, default = d.bgSaturation) {
                set(c.copy(bgSaturation = it))
            }
            }
            CompactLevel("Vinheta", c.bgVignette, 0f..1f, default = d.bgVignette) { set(c.copy(bgVignette = it)) }
        }

        CoverMediaGroup(c, d, ::set)

        PersonalizationGroup("03", "Reação ao beat", "Quem pulsa no kick: o fundo, a capa ou os dois", true) {
            Text("O que a imagem segue", color = EternoColors.Text, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverReactMode.values().forEach { mode ->
                    EternoChip(label = mode.label, selected = c.reactMode == mode, onClick = {
                        haptics.tick(); set(c.copy(reactMode = mode))
                    })
                }
            }
            Text(c.reactMode.subtitle, color = muted, fontSize = 11.sp)
            if (c.reactMode != CoverReactMode.EVENTS) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PunchBand.values().forEach { band ->
                        EternoChip(label = band.label, selected = c.reactBand == band, onClick = {
                            haptics.tick(); set(c.copy(reactBand = band))
                        })
                    }
                }
                Text(c.reactBand.subtitle, color = muted, fontSize = 11.sp)
                CompactLevel("Golpe × nível", c.reactHit, 0f..1f, default = d.reactHit) { set(c.copy(reactHit = it)) }
                Text("Alto: pulsa a cada golpe, até em cima do 808. Baixo: segue o volume da faixa, como " +
                    "as barras do espectro.", color = muted, fontSize = 11.sp)
                CompactLevel("Soltura", c.reactRelease, 0f..1f, default = d.reactRelease) {
                    set(c.copy(reactRelease = it))
                }
                CompactLevel("Ganho", c.reactGain, 0f..1f, default = d.reactGain) { set(c.copy(reactGain = it)) }
                Text("Vale para o pulso, o fundo, a cor e o VHS no beat, os textos, o logo e o anel. A tremida " +
                    "e as partículas continuam nos kicks detectados, porque precisam de um instante exato.",
                    color = muted, fontSize = 11.sp)
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverBeatTarget.values().forEach { target ->
                    EternoChip(label = target.label, selected = c.beatTarget == target, onClick = {
                        haptics.tick(); set(c.copy(beatTarget = target))
                    })
                }
            }
            if (c.beatTarget != CoverBeatTarget.NONE) {
                CompactLevel("Força geral", c.beatAmount, 0f..1.5f, default = d.beatAmount) {
                    set(c.copy(beatAmount = it))
                }
            }
            if (c.beatTarget.cover) {
                CompactLevel("Pulso da capa", c.coverPulse, 0f..1f, default = d.coverPulse) {
                    set(c.copy(coverPulse = it))
                }
            }
            if (c.beatTarget.background) {
                CompactToggle("Efeitos do fundo no beat", c.bgBeatFx) { set(c.copy(bgBeatFx = it)) }
                if (c.bgBeatFx) {
                    CompactLevel("Zoom no kick", c.bgBeatZoom, 0f..1f, default = d.bgBeatZoom) {
                        set(c.copy(bgBeatZoom = it))
                    }
                    CompactLevel("Clarão", c.bgBeatFlash, 0f..1f, default = d.bgBeatFlash) {
                        set(c.copy(bgBeatFlash = it))
                    }
                    CompactLevel("Foco (o desfoque abre no kick)", c.bgBeatFocus, 0f..1f, default = d.bgBeatFocus) {
                        set(c.copy(bgBeatFocus = it))
                    }
                    CompactLevel("Onda de choque", c.bgBeatShock, 0f..1f, default = d.bgBeatShock) {
                        set(c.copy(bgBeatShock = it))
                    }
                    CompactLevel("Separação RGB", c.bgBeatSplit, 0f..1f, default = d.bgBeatSplit) {
                        set(c.copy(bgBeatSplit = it))
                    }
                } else {
                    Text("Efeitos desligados: os valores ficam guardados para quando ligar de novo.",
                        color = muted, fontSize = 11.sp)
                }
            }
        }

        PersonalizationGroup("04", "Tremida no beat",
            "Treme só nas batidas que você escolher, nunca aleatório", true) {
            Text("Quando treme", color = EternoColors.Text, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverShakeTrigger.values().forEach { trigger ->
                    EternoChip(label = trigger.label, selected = c.shakeTrigger == trigger, onClick = {
                        haptics.tick(); set(c.copy(shakeTrigger = trigger))
                    })
                }
            }
            if (c.shakeTrigger != CoverShakeTrigger.OFF) {
                Text("Estilo", color = EternoColors.Text, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverShakeStyle.values().forEach { style ->
                        EternoChip(label = style.label, selected = c.shakeStyle == style, onClick = {
                            haptics.tick()
                            // A 3D style starts with some depth, so it shows what it does.
                            set(c.copy(shakeStyle = style,
                                shakeDepth = if (style.depth3d && c.shakeDepth == 0f) .60f else c.shakeDepth))
                        })
                    }
                }
                Text(c.shakeStyle.subtitle, color = muted, fontSize = 11.sp)
                Text("O que treme", color = EternoColors.Text, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverShakeTarget.values().forEach { target ->
                        EternoChip(label = target.label, selected = c.shakeTarget == target, onClick = {
                            haptics.tick(); set(c.copy(shakeTarget = target))
                        })
                    }
                }
                Text("A cada", color = EternoColors.Text, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverStageControls.SHAKE_EVERY.forEach { n ->
                        EternoChip(label = if (n == 1) "Toda batida" else "$n batidas",
                            selected = c.shakeEvery == n, onClick = {
                                haptics.tick(); set(c.copy(shakeEvery = n))
                            })
                    }
                }
                if (c.shakeTrigger == CoverShakeTrigger.STRONG_KICK) {
                    CompactLevel("Só kicks acima de", c.shakeThreshold, 0f..1f, default = d.shakeThreshold) {
                        set(c.copy(shakeThreshold = it))
                    }
                }
                CompactLevel("Força", c.shakeStrength, 0f..1f, default = d.shakeStrength) {
                    set(c.copy(shakeStrength = it))
                }
                CompactLevel("Frequência", c.shakeFrequency, 0f..1f,
                    display = "%.0f Hz".format(CoverShake.frequencyHz(c)), default = d.shakeFrequency) {
                    set(c.copy(shakeFrequency = it))
                }
                CompactLevel("Duração", c.shakeDecay, 0f..1f,
                    display = "%.0f ms".format(CoverShake.decaySec(c) * 1000f), default = d.shakeDecay) {
                    set(c.copy(shakeDecay = it))
                }
                CompactLevel("Rotação", c.shakeRotation, 0f..1f, default = d.shakeRotation) {
                    set(c.copy(shakeRotation = it))
                }
                CompactLevel("Profundidade 3D", c.shakeDepth, 0f..CoverStageControls.MAX_SHAKE_DEPTH, default = d.shakeDepth) {
                    set(c.copy(shakeDepth = it))
                }
                Text("Inclina a capa em 3D e separa fundo e capa em camadas. Em 0% o tremor fica plano, como antes; " +
                    "acima de 100% a profundidade fica exagerada, de cinema.",
                    color = muted, fontSize = 11.sp)
                Text(if (c.shakeTrigger == CoverShakeTrigger.KICK || c.shakeTrigger == CoverShakeTrigger.STRONG_KICK ||
                        c.shakeTrigger == CoverShakeTrigger.SNARE)
                    "Usa os golpes analisados da música (inclusive as suas correções no editor de kicks)."
                    else "Usa a grade de tempos da música; compasso em 4/4 contado a partir do primeiro tempo.",
                    color = muted, fontSize = 11.sp)
            }
        }

        PersonalizationGroup("05", "Vinheta e cor no beat",
            "Sobem quando a batida fica forte e somem devagar quando ela vai embora", true) {
            CompactLevel("Vinheta no beat (fundo)", c.beatVignette, 0f..1f, default = d.beatVignette) {
                set(c.copy(beatVignette = it))
            }
            if (c.beatVignette > 0f) {
                CompactLevel("Saída da vinheta (suavidade)", c.beatVignetteSmooth, 0f..1f,
                    display = "%.1f s".format(.35f + 1.25f * c.beatVignetteSmooth),
                    default = d.beatVignetteSmooth) { set(c.copy(beatVignetteSmooth = it)) }
            }
            CompactLevel("Cor no beat", c.beatColor, 0f..1f, default = d.beatColor) { set(c.copy(beatColor = it)) }
            if (c.beatColor > 0f) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverBeatColorMode.values().forEach { mode ->
                        EternoChip(label = mode.label, selected = c.beatColorMode == mode, onClick = {
                            haptics.tick(); set(c.copy(beatColorMode = mode))
                        })
                    }
                }
                if (c.beatColorMode == CoverBeatColorMode.CUSTOM) {
                    HexSetting("Cor (#RRGGBB)", c.beatColorHex) {
                        onSettingsChange(settings.copy(cover = c.copy(beatColorHex = it)))
                    }
                }
                CompactLevel("Duração da cor", c.beatColorSmooth, 0f..1f,
                    display = "%.0f ms".format(140f + 560f * c.beatColorSmooth), default = d.beatColorSmooth) {
                    set(c.copy(beatColorSmooth = it))
                }
                Text(if (c.fxLayer == CoverFxLayer.ALL) "A cor aparece no fundo e na capa (troque em \"VHS e tela\")."
                    else "A cor aparece só no fundo (troque em \"VHS e tela\").", color = muted, fontSize = 11.sp)
            }
            CompactLevel("Sensibilidade", c.beatSensitivity, 0f..1f, default = d.beatSensitivity) {
                set(c.copy(beatSensitivity = it))
            }
            Text("Sensibilidade alta: qualquer kick conta. Baixa: só os mais fortes. Vale para vinheta, cor, " +
                "VHS no beat e mosaico.", color = muted, fontSize = 11.sp)
        }

        PersonalizationGroup("06", "Trechos da música",
            "Calmo no começo, explode no drop: o app acha os trechos sozinho", true) {
            CompactToggle("Visual muda com o trecho", c.sectionsEnabled) { set(c.copy(sectionsEnabled = it)) }
            if (c.sectionsEnabled) {
                CompactLevel("Efeitos no trecho calmo", c.sectionCalm, 0f..1f, default = d.sectionCalm) {
                    set(c.copy(sectionCalm = it))
                }
                Text("Tremida, reação ao beat, vinheta, cor e VHS ficam nessa fração nos trechos calmos " +
                    "e voltam inteiros no drop. Ao sair do drop, acalmam em 1,2 s. Numa música sem contraste " +
                    "(mesmo volume do início ao fim) não há trechos: tudo fica inteiro.", color = muted, fontSize = 11.sp)
                Text("Transição", color = EternoColors.Text, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverTransitionStyle.values().forEach { style ->
                        EternoChip(label = style.label, selected = c.transitionStyle == style, onClick = {
                            haptics.tick(); set(c.copy(transitionStyle = style))
                        })
                    }
                }
                Text(c.transitionStyle.subtitle, color = muted, fontSize = 11.sp)
                if (c.transitionStyle != CoverTransitionStyle.OFF) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CoverTransitionWhen.values().forEach { w ->
                            EternoChip(label = w.label, selected = c.transitionWhen == w, onClick = {
                                haptics.tick(); set(c.copy(transitionWhen = w))
                            })
                        }
                    }
                    CompactLevel("Força da transição", c.transitionStrength, 0f..1f, default = d.transitionStrength) {
                        set(c.copy(transitionStrength = it))
                    }
                }
            }
        }

        PersonalizationGroup("07", "Partículas e anel",
            "Faíscas, confete, estrelas, fogos, neve e mais no kick, e um visualizador em volta da capa", true) {
            Text("Partículas", color = EternoColors.Text, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverParticleStyle.values().forEach { style ->
                    EternoChip(label = style.label, selected = c.particleStyle == style, onClick = {
                        haptics.tick(); set(c.copy(particleStyle = style))
                    })
                }
            }
            Text(c.particleStyle.subtitle, color = muted, fontSize = 11.sp)
            if (c.particleStyle != CoverParticleStyle.OFF) {
                CompactLevel("Quantidade", c.particleAmount, 0f..1f, default = d.particleAmount) {
                    set(c.copy(particleAmount = it))
                }
                CompactLevel("Tamanho", c.particleSize, 0f..1f, default = d.particleSize) {
                    set(c.copy(particleSize = it))
                }
                CompactLevel("Velocidade", c.particleSpeed, 0f..1f, default = d.particleSpeed) {
                    set(c.copy(particleSpeed = it))
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverFxColor.values().forEach { mode ->
                        EternoChip(label = mode.label, selected = c.particleColor == mode, onClick = {
                            haptics.tick(); set(c.copy(particleColor = mode))
                        })
                    }
                }
                if (c.particleColor == CoverFxColor.CUSTOM) {
                    HexSetting("Cor das partículas (#RRGGBB)", c.particleColorHex) {
                        onSettingsChange(settings.copy(cover = c.copy(particleColorHex = it)))
                    }
                }
                Text("Kicks mais fortes soltam mais partículas. Os raios só aparecem nos kicks mais fortes.",
                    color = muted, fontSize = 11.sp)
            }
            Text("Visualizador em volta da capa", color = EternoColors.Text, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverRingStyle.values().forEach { style ->
                    EternoChip(label = style.label, selected = c.ringStyle == style, onClick = {
                        haptics.tick(); set(c.copy(ringStyle = style))
                    })
                }
            }
            Text(c.ringStyle.subtitle, color = muted, fontSize = 11.sp)
            if (c.playerOn && c.ringStyle != CoverRingStyle.OFF) {
                Text("Com o player dos Shorts ligado, o visualizador roda em volta do card.",
                    color = muted, fontSize = 11.sp)
            }
            if (c.ringStyle != CoverRingStyle.OFF) {
                CompactLevel("Altura", c.ringAmount, 0f..1f, default = d.ringAmount) {
                    set(c.copy(ringAmount = it))
                }
                CompactLevel("Distância da capa", c.ringGap, 0f..1f, default = d.ringGap) {
                    set(c.copy(ringGap = it))
                }
                CompactLevel("Espessura", c.ringThickness, 0f..1f, default = d.ringThickness) {
                    set(c.copy(ringThickness = it))
                }
                if (c.ringStyle.circular) {
                    CompactLevel(if (c.ringStyle == CoverRingStyle.SOUND_WAVES) "Velocidade das ondas" else "Giro",
                        c.ringSpin, -1f..1f, display = CoverStageMath.offsetLabel(c.ringSpin), default = d.ringSpin) {
                        set(c.copy(ringSpin = it))
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverFxColor.values().forEach { mode ->
                        EternoChip(label = mode.label, selected = !c.ringRainbow && c.ringColor == mode, onClick = {
                            haptics.tick(); set(c.copy(ringColor = mode, ringRainbow = false))
                        })
                    }
                    EternoChip(label = "🌈 Arco-íris", selected = c.ringRainbow, onClick = {
                        haptics.tick(); set(c.copy(ringRainbow = !c.ringRainbow))
                    })
                }
                if (!c.ringRainbow && c.ringColor == CoverFxColor.CUSTOM) {
                    HexSetting("Cor do visualizador (#RRGGBB)", c.ringColorHex) {
                        onSettingsChange(settings.copy(cover = c.copy(ringColorHex = it)))
                    }
                }
            }
        }

        PersonalizationGroup("🎨", "Cor da imagem",
            if (c.tintTarget == CoverTintTarget.ORIGINAL) "Original, sem mudança" else c.tintTarget.label,
            c.tintTarget != CoverTintTarget.ORIGINAL) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverTintTarget.values().forEach { t ->
                    EternoChip(label = t.label, selected = c.tintTarget == t, onClick = {
                        haptics.tick(); set(c.copy(tintTarget = t))
                    })
                }
            }
            Text(c.tintTarget.subtitle, color = muted, fontSize = 11.sp)
            if (c.tintTarget != CoverTintTarget.ORIGINAL) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Rosa" to "#FF4F8B", "Vermelho" to "#FF3B30", "Laranja" to "#FF8A2B", "Dourado" to "#FFC94A",
                        "Verde" to "#38E08C", "Ciano" to "#38D6FF", "Azul" to "#3B6CFF", "Roxo" to "#9B5CFF").forEach { (name, hex) ->
                        EternoChip(label = name, selected = c.tintHex.equals(hex, ignoreCase = true), onClick = {
                            haptics.tick(); set(c.copy(tintHex = hex))
                        })
                    }
                }
                HexSetting("Cor (#RRGGBB)", c.tintHex) { onSettingsChange(settings.copy(cover = c.copy(tintHex = it))) }
                CompactLevel("Força da cor", c.tintAmount, 0f..1f, default = d.tintAmount) { set(c.copy(tintAmount = it)) }
            }
        }

        PersonalizationGroup("✦", "Efeitos 2.0 · fundo, capa e frente",
            "Grade neon, poeira, aurora, hiperespaço, túnel, lasers, linha de onda, contorno líquido, raios e bokeh; também nos Shorts", true) {
            Text("Fundo", color = EternoColors.Text, fontSize = 12.sp)
            CompactLevel("Grade neon", c.fxGrid, 0f..1f, default = 0f) { set(c.copy(fxGrid = it)) }
            CompactLevel("Poeira flutuante", c.fxFloaters, 0f..1f, default = 0f) { set(c.copy(fxFloaters = it)) }
            if (c.fxFloaters > 0f) {
                CompactLevel("Tamanho da poeira", c.fxFloaterSize, 0f..1f, default = d.fxFloaterSize) {
                    set(c.copy(fxFloaterSize = it))
                }
            }
            CompactLevel("Aurora", c.fxAurora, 0f..1f, default = 0f) { set(c.copy(fxAurora = it)) }
            // 1.48.0 travel backgrounds.
            val sfx = c.stageFx
            CompactLevel("Hiperespaço", sfx.hyperspace, 0f..1f, default = 0f) {
                set(c.copy(stageFx = sfx.copy(hyperspace = it)))
            }
            CompactLevel("Túnel neon", sfx.tunnel, 0f..1f, default = 0f) { set(c.copy(stageFx = sfx.copy(tunnel = it))) }
            CompactLevel("Show de lasers", sfx.lasers, 0f..1f, default = 0f) { set(c.copy(stageFx = sfx.copy(lasers = it))) }
            if (sfx.hyperspace > 0f || sfx.tunnel > 0f) {
                CompactLevel("Velocidade da viagem", sfx.warpSpeed, 0f..1f, default = CoverStageFx().warpSpeed) {
                    set(c.copy(stageFx = sfx.copy(warpSpeed = it)))
                }
                CompactLevel("Arrancada no kick", sfx.warpKick, 0f..1f, default = CoverStageFx().warpKick) {
                    set(c.copy(stageFx = sfx.copy(warpKick = it)))
                }
            }
            if (sfx.on) {
                Text("A viagem acelera a cada kick e dá um salto no drop. Sai da capa (ou do card nos Shorts).",
                    color = muted, fontSize = 11.sp)
            }
            CompactLevel("Linha de onda", c.waveLine, 0f..1f, default = 0f) { set(c.copy(waveLine = it)) }
            if (c.waveLine > 0f) {
                CompactLevel("Altura na tela", c.waveLineY, -1f..1f, display = CoverStageMath.offsetLabel(c.waveLineY),
                    default = 0f) { set(c.copy(waveLineY = it)) }
                CompactLevel("Largura", c.waveLineWidth, 0f..1f, default = d.waveLineWidth) {
                    set(c.copy(waveLineWidth = it))
                }
                CompactLevel("Força das ondas", c.waveLineHeight, 0f..1f, default = d.waveLineHeight) {
                    set(c.copy(waveLineHeight = it))
                }
                Text("O espectro da música vira duas linhas espelhadas: graves no meio, agudos nas pontas.",
                    color = muted, fontSize = 11.sp)
            }
            Text("Capa", color = EternoColors.Text, fontSize = 12.sp)
            CompactLevel("Contorno líquido", c.fxOutline, 0f..1f, default = 0f) { set(c.copy(fxOutline = it)) }
            if (c.fxOutline > 0f) {
                CompactLevel("Tamanho das ondas", c.fxOutlineWave, 0f..1f, default = d.fxOutlineWave) {
                    set(c.copy(fxOutlineWave = it))
                }
                Text("Nos Shorts, o contorno fica em volta da capa do player.", color = muted, fontSize = 11.sp)
            }
            Text("Frente", color = EternoColors.Text, fontSize = 12.sp)
            CompactLevel("Raios de luz", c.fxRays, 0f..1f, default = 0f) { set(c.copy(fxRays = it)) }
            CompactLevel("Bokeh", c.fxBokeh, 0f..1f, default = 0f) { set(c.copy(fxBokeh = it)) }
            if (CoverExtras.backgroundOn(c) || CoverExtras.frontOn(c) || c.fxOutline > 0f) {
                Text("Cor, velocidade e reação", color = EternoColors.Text, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverFxColor.values().forEach { mode ->
                        EternoChip(label = mode.label, selected = c.extrasColor == mode, onClick = {
                            haptics.tick(); set(c.copy(extrasColor = mode))
                        })
                    }
                }
                if (c.extrasColor == CoverFxColor.CUSTOM) {
                    HexSetting("Cor dos efeitos (#RRGGBB)", c.extrasColorHex) {
                        onSettingsChange(settings.copy(cover = c.copy(extrasColorHex = it)))
                    }
                }
                CompactLevel("Velocidade", c.extrasSpeed, 0f..1f, default = d.extrasSpeed) {
                    set(c.copy(extrasSpeed = it))
                }
                CompactLevel("Reação ao som", c.extrasReact, 0f..1f, default = d.extrasReact) {
                    set(c.copy(extrasReact = it))
                }
            }
            Text("Em 0% cada efeito fica desligado. Tudo segue o tempo da música: a prévia e o MP4 ficam iguais.",
                color = muted, fontSize = 11.sp)
        }

        PersonalizationGroup("🎥", "Câmera de cinema",
            if (c.cameraMove == CoverCameraMove.OFF) "Movimentos lentos em 3D, com o fundo mais longe que a capa"
            else c.cameraMove.label, c.cameraMove != CoverCameraMove.OFF) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverCameraMove.values().forEach { m ->
                    EternoChip(label = m.label, selected = c.cameraMove == m, onClick = {
                        haptics.tick(); set(c.copy(cameraMove = m))
                    })
                }
            }
            Text(c.cameraMove.subtitle, color = muted, fontSize = 11.sp)
            if (c.cameraMove != CoverCameraMove.OFF) {
                CompactLevel("Intensidade", c.cameraAmount, 0f..1f, default = d.cameraAmount) { set(c.copy(cameraAmount = it)) }
                if (c.cameraMove != CoverCameraMove.CUTS) {
                    CompactLevel("Velocidade", c.cameraSpeed, 0f..1f,
                        display = if (c.cameraMove == CoverCameraMove.PUSH)
                            "até %.0f s por plano".format(CoverCamera.MAX_PUSH_SEC - 8f * c.cameraSpeed)
                            else "%.0f s por volta".format(CoverCamera.cycleSec(c.cameraSpeed)),
                        default = d.cameraSpeed) { set(c.copy(cameraSpeed = it)) }
                }
                CompactLevel("Profundidade", c.cameraDepth, 0f..1f, default = d.cameraDepth) { set(c.copy(cameraDepth = it)) }
                if (c.cameraMove == CoverCameraMove.CUTS) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CoverCameraCuts.BAR_CHOICES.forEach { n ->
                            EternoChip(label = if (n == 1) "Todo compasso" else "A cada $n", selected = c.cameraCutBars == n,
                                onClick = { haptics.tick(); set(c.copy(cameraCutBars = n)) })
                        }
                    }
                    Text("Os cortes caem no 1º tempo do compasso analisado; começam quando a análise termina.",
                        color = muted, fontSize = 11.sp)
                }
                if (c.cameraMove == CoverCameraMove.PUSH) {
                    Text("Cada trecho da música vira um plano; trechos longos são divididos. Começa quando a análise termina.",
                        color = muted, fontSize = 11.sp)
                }
                Text("Soma com o Movimento aleatório e com a Tremida no beat.", color = muted, fontSize = 11.sp)
            }
        }

        PersonalizationGroup("💥", "Diretor do drop",
            if (c.dropFx.on) "${c.dropFx.style.label} · subida de ${"%.1f".format(c.dropFx.buildSec)} s"
            else "Tensão antes de cada drop e uma explosão quando ele cai", c.dropFx.on) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverDropStyle.values().forEach { st ->
                    EternoChip(label = st.label, selected = c.dropFx.style == st, onClick = {
                        haptics.tick(); set(c.copy(dropFx = c.dropFx.copy(style = st)))
                    })
                }
            }
            Text(c.dropFx.style.subtitle, color = EternoColors.Muted, fontSize = 11.sp)
            if (c.dropFx.style != CoverDropStyle.OFF) {
                CompactLevel("Força", c.dropFx.amount, 0f..1f, default = .75f) {
                    set(c.copy(dropFx = c.dropFx.copy(amount = it)))
                }
                CompactLevel("Subida antes do drop", c.dropFx.buildSec, CoverDrop.MIN_BUILD..CoverDrop.MAX_BUILD,
                    display = "%.1f s".format(c.dropFx.buildSec), default = 4f) {
                    set(c.copy(dropFx = c.dropFx.copy(buildSec = kotlin.math.round(it * 2f) / 2f)))
                }
                CompactToggle("Cor do estilo no trecho pesado", c.dropFx.keepColor) {
                    set(c.copy(dropFx = c.dropFx.copy(keepColor = it)))
                }
                Text("Na subida o fundo desfoca, a imagem perde cor, treme e a luz pulsa cada vez mais rápido. " +
                    "No drop: clarão, onda de choque, cores separadas, soco de câmera e uma rajada de partículas " +
                    "(se as partículas estiverem desligadas, usa as do estilo). Segue os drops da análise: " +
                    "começa quando a análise termina e só aparece em músicas com drop (um trecho calmo seguido " +
                    "de um pesado).", color = EternoColors.Muted, fontSize = 11.sp)
            }
        }

        PersonalizationGroup("✂️", "Edição automática",
            if (c.editFx.on) "${c.editFx.style.label} · ${CoverEdit.every(c.editFx.density).let {
                if (it == 1) "todo kick" else "1 corte a cada $it kicks" }}"
            else "Cortes de editor no beat: zoom-soco, chicote, rampa, flash, espelho", c.editFx.on) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverEditStyle.values().forEach { st ->
                    EternoChip(label = st.label, selected = c.editFx.style == st, onClick = {
                        haptics.tick(); set(c.copy(editFx = c.editFx.copy(style = st)))
                    })
                }
            }
            Text(c.editFx.style.subtitle, color = EternoColors.Muted, fontSize = 11.sp)
            if (c.editFx.style != CoverEditStyle.OFF) {
                CompactLevel("Força", c.editFx.amount, 0f..1f, default = .7f) {
                    set(c.copy(editFx = c.editFx.copy(amount = it)))
                }
                CompactLevel("Quantidade de cortes", c.editFx.density, 0f..1f,
                    display = CoverEdit.every(c.editFx.density).let { if (it == 1) "todo kick" else "1 a cada $it" },
                    default = .6f) {
                    set(c.copy(editFx = c.editFx.copy(density = it)))
                }
                CompactToggle("Cortar só no trecho pesado", c.editFx.onlyDrops) {
                    set(c.copy(editFx = c.editFx.copy(onlyDrops = it)))
                }
                Text("Cada corte é diferente do anterior e cai num kick da análise. No trecho calmo corta " +
                    "a metade. Com nome da música, assinatura ou logo no vídeo, o corte espelhado fica de fora." +
                    " Vale para o vídeo longo e para os Shorts (o cartão acompanha a câmera). " +
                    "Começa quando a análise termina.", color = EternoColors.Muted, fontSize = 11.sp)
            }
        }

        PersonalizationGroup("🧊", "Player 3D",
            if (c.player3d.on) "Capa e cartão dos Shorts em profundidade"
            else "Inclina e respira com o beat; vidro, piso espelhado e borda", c.player3d.on) {
            CompactLevel("Inclinação 3D", c.player3d.tilt, 0f..1f, default = 0f) {
                set(c.copy(player3d = c.player3d.copy(tilt = it)))
            }
            CompactLevel("Respira no kick", c.player3d.breathe, 0f..1f, default = 0f) {
                set(c.copy(player3d = c.player3d.copy(breathe = it)))
            }
            CompactLevel("Piso espelhado", c.player3d.floor, 0f..1f, default = 0f) {
                set(c.copy(player3d = c.player3d.copy(floor = it)))
            }
            Text("Inclinação, respiração e piso valem para a capa do palco (sem player) e para o cartão do Player. " +
                "Na capa, o piso usa o maior valor entre ele e o Reflexo.",
                color = EternoColors.Muted, fontSize = 11.sp)
            CompactLevel("Vidro que entorta o fundo · cartão", c.player3d.refract, 0f..1f, default = 0f) {
                set(c.copy(player3d = c.player3d.copy(refract = it)))
            }
            CompactLevel("Espectro na borda · cartão", c.player3d.edge, 0f..1f, default = 0f) {
                set(c.copy(player3d = c.player3d.copy(edge = it)))
            }
            CompactToggle("Rastro de movimento · cartão", c.player3d.trail) {
                set(c.copy(player3d = c.player3d.copy(trail = it)))
            }
            Text("Os três últimos aparecem quando o Player · Shorts está ligado. O balanço segue o tempo de " +
                "mídia; o aceno no kick aparece depois que a análise termina. Igual na exportação.", color = EternoColors.Muted, fontSize = 11.sp)
        }

        PersonalizationGroup("🪝", "Gancho e loop",
            if (c.hookFx.on) listOfNotNull(c.hookFx.style.takeIf { it != CoverHookStyle.OFF }?.label,
                "contagem".takeIf { c.hookFx.count != CoverCountStyle.OFF }, "loop".takeIf { c.hookFx.loop })
                .joinToString(" · ")
            else "Prende no 1º segundo, conta até o drop e fecha em loop", c.hookFx.on) {
            Text("Gancho no começo", color = EternoColors.Muted, fontSize = 11.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverHookStyle.values().forEach { st ->
                    EternoChip(label = st.label, selected = c.hookFx.style == st, onClick = {
                        haptics.tick(); set(c.copy(hookFx = c.hookFx.copy(style = st)))
                    })
                }
            }
            Text(c.hookFx.style.subtitle, color = EternoColors.Muted, fontSize = 11.sp)
            if (c.hookFx.style != CoverHookStyle.OFF || c.hookFx.loop) {
                CompactLevel("Duração do gancho", c.hookFx.seconds, CoverHook.MIN_SEC..CoverHook.MAX_SEC,
                    display = "%.1f s".format(c.hookFx.seconds), default = .9f) {
                    set(c.copy(hookFx = c.hookFx.copy(seconds = kotlin.math.round(it * 10f) / 10f)))
                }
            }
            Text("Contagem 3, 2, 1 até o drop", color = EternoColors.Muted, fontSize = 11.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverCountStyle.values().forEach { st ->
                    EternoChip(label = st.label, selected = c.hookFx.count == st, onClick = {
                        haptics.tick(); set(c.copy(hookFx = c.hookFx.copy(count = st)))
                    })
                }
            }
            CompactToggle("Loop perfeito (Shorts)", c.hookFx.loop) {
                set(c.copy(hookFx = c.hookFx.copy(loop = it)))
            }
            Text("No vídeo exportado, o gancho começa no primeiro quadro e o loop fecha no último, mesmo " +
                "num recorte. Na prévia eles aparecem no começo e no fim da música. A contagem cai nos 3 beats " +
                "antes do drop: só aparece em músicas com drop e depois que a análise termina. O loop repete o " +
                "gancho ao contrário no fim (sem gancho, usa o clarão). Para o encaixe ficar exato, deixe a " +
                "\"Entrada e saída\" sem esmaecer.", color = EternoColors.Muted, fontSize = 11.sp)
        }

        PersonalizationGroup("🎬", "Efeitos de cinema",
            "Grade de filme, faixas pretas, risco anamórfico e rampa de velocidade", CoverCinemaFx.active(c)) {
            Text("Grade de cor", color = EternoColors.Text, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverGrade.values().forEach { g ->
                    EternoChip(label = g.label, selected = c.cineGrade == g, onClick = {
                        haptics.tick(); set(c.copy(cineGrade = g))
                    })
                }
            }
            Text(c.cineGrade.subtitle, color = muted, fontSize = 11.sp)
            if (c.cineGrade != CoverGrade.OFF) {
                CompactLevel("Força da grade", c.cineGradeAmount, 0f..1f, default = d.cineGradeAmount) {
                    set(c.copy(cineGradeAmount = it))
                }
            }
            CompactLevel("Faixas pretas (2.39:1)", c.cineBars, 0f..1f, default = 0f) { set(c.copy(cineBars = it)) }
            if (c.cineBars > 0f) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EternoChip(label = "Sempre", selected = !c.cineBarsOpen, onClick = {
                        haptics.tick(); set(c.copy(cineBarsOpen = false))
                    })
                    EternoChip(label = "Abrem no drop", selected = c.cineBarsOpen, onClick = {
                        haptics.tick(); set(c.copy(cineBarsOpen = true))
                    })
                }
            }
            CompactLevel("Risco anamórfico no kick", c.cineStreak, 0f..1f, default = 0f) { set(c.copy(cineStreak = it)) }
            CompactLevel("Rampa de velocidade", c.cineRamp, 0f..1f, default = 0f) { set(c.copy(cineRamp = it)) }
            Text("A rampa avança rápido no começo de cada trecho e assenta devagar. Faixas e rampa seguem a análise da música.",
                color = muted, fontSize = 11.sp)
        }

        PersonalizationGroup("08", "Movimento aleatório", "Movimento lento e suave, sempre igual na exportação") {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverMotionTarget.values().forEach { target ->
                    EternoChip(label = target.label, selected = c.motionTarget == target, onClick = {
                        haptics.tick(); set(c.copy(motionTarget = target))
                    })
                }
            }
            if (c.motionTarget != CoverMotionTarget.OFF) {
                Text("Tipo", color = EternoColors.Text, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverMotionStyle.values().forEach { style ->
                        EternoChip(label = style.label, selected = c.motionStyle == style, onClick = {
                            haptics.tick(); set(c.copy(motionStyle = style))
                        })
                    }
                }
                Text(c.motionStyle.subtitle, color = muted, fontSize = 11.sp)
                CompactLevel("Quantidade", c.motionAmount, 0f..1f, default = d.motionAmount) {
                    set(c.copy(motionAmount = it))
                }
                CompactLevel("Velocidade", c.motionSpeed, 0f..1f, default = d.motionSpeed) {
                    set(c.copy(motionSpeed = it))
                }
                CompactLevel("Rotação", c.motionRotation, 0f..1f, default = d.motionRotation) {
                    set(c.copy(motionRotation = it))
                }
            }
        }

        PersonalizationGroup("09", "Distorção do fundo", "Onda, líquido, água, caleidoscópio, lente, fatias e espelho; em 0% cada uma desliga") {
            CompactLevel("Onda", c.distortWave, 0f..1f, default = d.distortWave) { set(c.copy(distortWave = it)) }
            CompactLevel("Líquido", c.distortLiquid, 0f..1f, default = d.distortLiquid) {
                set(c.copy(distortLiquid = it))
            }
            CompactLevel("Redemoinho", c.distortSwirl, 0f..1f, default = d.distortSwirl) {
                set(c.copy(distortSwirl = it))
            }
            CompactLevel("Calor (miragem)", c.distortHeat, 0f..1f, default = d.distortHeat) {
                set(c.copy(distortHeat = it))
            }
            CompactLevel("Ondulação (água)", c.distortFx.ripple, 0f..1f, default = d.distortFx.ripple) {
                set(c.copy(distortFx = c.distortFx.copy(ripple = it)))
            }
            CompactLevel("Caleidoscópio", c.distortFx.kaleido, 0f..1f, default = d.distortFx.kaleido) {
                set(c.copy(distortFx = c.distortFx.copy(kaleido = it)))
            }
            Text("Mais força = mais fatias no caleidoscópio (3 a 12).", color = muted, fontSize = 11.sp)
            CompactLevel("Lente (olho de peixe)", c.distortFx.lens, 0f..1f, default = d.distortFx.lens) {
                set(c.copy(distortFx = c.distortFx.copy(lens = it)))
            }
            CompactLevel("Fatias no kick", c.distortFx.slices, 0f..1f, default = d.distortFx.slices) {
                set(c.copy(distortFx = c.distortFx.copy(slices = it)))
            }
            Text("Espelho", color = EternoColors.Text, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverMirror.values().forEach { m ->
                    EternoChip(label = m.label, selected = c.distortFx.mirror == m, onClick = {
                        haptics.tick(); set(c.copy(distortFx = c.distortFx.copy(mirror = m)))
                    })
                }
            }
            Text(c.distortFx.mirror.subtitle, color = muted, fontSize = 11.sp)
            CompactLevel("Reage ao kick", c.distortFx.kick, 0f..1f, default = d.distortFx.kick) {
                set(c.copy(distortFx = c.distortFx.copy(kick = it)))
            }
            Text("As distorções crescem a cada kick. Fatias e kick começam quando a análise termina.",
                color = muted, fontSize = 11.sp)
            CompactLevel("Velocidade", c.distortSpeed, 0f..1f, default = d.distortSpeed) {
                set(c.copy(distortSpeed = it))
            }
        }

        PersonalizationGroup("10", "VHS e tela", "Fita antiga, lente e tela de tubo; em 0% cada um desliga") {
            Text("Onde aparecem", color = EternoColors.Text, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverFxLayer.values().forEach { layer ->
                    EternoChip(label = layer.label, selected = c.fxLayer == layer, onClick = {
                        haptics.tick(); set(c.copy(fxLayer = layer))
                    })
                }
            }
            Text("O nome da música e a assinatura ficam sempre limpos.", color = muted, fontSize = 11.sp)
            CompactLevel("Faixa de tracking", c.vhsTracking, 0f..1f, default = d.vhsTracking) {
                set(c.copy(vhsTracking = it))
            }
            CompactLevel("Linhas tremendo", c.vhsJitter, 0f..1f, default = d.vhsJitter) { set(c.copy(vhsJitter = it)) }
            CompactLevel("Cor vazando", c.vhsChroma, 0f..1f, default = d.vhsChroma) { set(c.copy(vhsChroma = it)) }
            CompactLevel("Linhas de varredura", c.vhsScanlines, 0f..1f, default = d.vhsScanlines) {
                set(c.copy(vhsScanlines = it))
            }
            CompactLevel("Chuvisco e falhas da fita", c.vhsNoise, 0f..1f, default = d.vhsNoise) {
                set(c.copy(vhsNoise = it))
            }
            CompactLevel("Cor de fita", c.vhsTape, 0f..1f, default = d.vhsTape) { set(c.copy(vhsTape = it)) }
            if (c.vhsTracking > 0f || c.vhsJitter > 0f || c.vhsChroma > 0f) {
                CompactLevel("VHS reage ao kick", c.vhsBeat, 0f..1f, default = d.vhsBeat) { set(c.copy(vhsBeat = it)) }
            }
            CompactLevel("Aberração de lente", c.fxLens, 0f..1f, default = d.fxLens) { set(c.copy(fxLens = it)) }
            CompactLevel("Tela de tubo (CRT)", c.fxCrt, 0f..1f, default = d.fxCrt) { set(c.copy(fxCrt = it)) }
            CompactLevel("Mosaico no kick", c.fxMosaic, 0f..1f, default = d.fxMosaic) { set(c.copy(fxMosaic = it)) }
            Text("Mais VHS", color = EternoColors.Text, fontSize = 12.sp)
            CompactLevel("Fita ondulando", c.vhsWarp, 0f..1f, default = d.vhsWarp) { set(c.copy(vhsWarp = it)) }
            CompactLevel("Barra de interferência", c.vhsBars, 0f..1f, default = d.vhsBars) { set(c.copy(vhsBars = it)) }
            Text("Visual", color = EternoColors.Text, fontSize = 12.sp)
            CompactLevel("Profundidade de campo", c.fxDof, 0f..1f, default = d.fxDof) { set(c.copy(fxDof = it)) }
            Text("O fundo longe da capa sai de foco e escurece: a capa salta para a frente.",
                color = muted, fontSize = 11.sp)
            CompactLevel("Brilho estourado", c.fxBloom, 0f..1f, default = d.fxBloom) { set(c.copy(fxBloom = it)) }
            CompactLevel("Duotone", c.fxDuotone, 0f..1f, default = d.fxDuotone) { set(c.copy(fxDuotone = it)) }
            CompactLevel("Retícula (pontos de impressão)", c.fxHalftone, 0f..1f, default = d.fxHalftone) {
                set(c.copy(fxHalftone = it))
            }
        }

        PersonalizationGroup("11", "Nome da música", "Música e artista num canto da tela", true) {
            CompactToggle("Mostrar", c.songTextEnabled) { set(c.copy(songTextEnabled = it)) }
            if (c.songTextEnabled) {
                OutlinedTextField(value = settings.songTitle,
                    onValueChange = { onSettingsChange(settings.copy(songTitle = it.take(40))) },
                    label = { Text("Música") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = settings.songArtist,
                    onValueChange = { onSettingsChange(settings.copy(songArtist = it.take(40))) },
                    label = { Text("Artista") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                val fromFile = musicName.substringBeforeLast('.').trim()
                if (settings.songTitle.isBlank() && fromFile.isNotEmpty()) {
                    TextButton(onClick = { onSettingsChange(settings.copy(songTitle = fromFile.take(40))) }) {
                        Text("Usar o nome do arquivo: $fromFile", fontSize = 12.sp)
                    }
                }
                Text("Lugar", color = EternoColors.Text, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverTextPlace.values().forEach { place ->
                        EternoChip(label = place.label, selected = c.songPlace == place, onClick = {
                            // A new place starts from its own default position.
                            haptics.tick()
                            if (place != c.songPlace) set(c.copy(songPlace = place, songOffsetX = 0f, songOffsetY = 0f))
                        })
                    }
                }
                Text(c.songPlace.subtitle, color = muted, fontSize = 11.sp)
                if (!c.coverVisible && (c.songPlace == CoverTextPlace.BESIDE || c.songPlace == CoverTextPlace.BELOW)) {
                    Text("Com a capa escondida, o nome fica no centro.", color = muted, fontSize = 11.sp)
                }
                if (c.songPlace == CoverTextPlace.CORNER) {
                    CornerChips(c.songCorner) {
                        // A new corner starts from that corner again.
                        if (it != c.songCorner) set(c.copy(songCorner = it, songOffsetX = 0f, songOffsetY = 0f))
                    }
                }
                CompactLevel("Tamanho", c.songSize, 0f..1f, default = d.songSize) { set(c.copy(songSize = it)) }
                CompactLevel("Distância da borda", c.songMargin, 0f..1f, default = d.songMargin) {
                    set(c.copy(songMargin = it))
                }
                if (c.songPlace == CoverTextPlace.CORNER) {
                    PositionLevels(c.songCorner, c.songOffsetX, c.songOffsetY) { x, y -> set(c.copy(songOffsetX = x, songOffsetY = y)) }
                } else {
                    if (c.songPlace != CoverTextPlace.BESIDE) {
                        CompactLevel("Posição X", c.songOffsetX, -1f..1f, display = CoverStageMath.offsetLabel(c.songOffsetX),
                            default = 0f) { set(c.copy(songOffsetX = it)) }
                    }
                    if (c.songPlace != CoverTextPlace.BELOW) {
                        CompactLevel("Posição Y", c.songOffsetY, -1f..1f, display = CoverStageMath.offsetLabel(c.songOffsetY),
                            default = 0f) { set(c.copy(songOffsetY = it)) }
                    }
                }
                CompactLevel("Opacidade", c.songOpacity, 0f..1f, default = d.songOpacity) {
                    set(c.copy(songOpacity = it))
                }
                FxChips(c.songFx, CoverTextFx.values().toList()) { set(c.copy(songFx = it)) }
                TimingChips(c.songTiming) { set(c.copy(songTiming = it)) }
                if (c.songTiming != CoverTextTiming.ALWAYS) {
                    CompactLevel("Tempo na tela", c.songShowSeconds, 2f..30f,
                        display = "%.0f s".format(c.songShowSeconds), default = d.songShowSeconds) {
                        set(c.copy(songShowSeconds = it))
                    }
                }
                if (c.songTiming == CoverTextTiming.REPEAT) {
                    CompactLevel("Repetir a cada", c.songRepeatSeconds, 20f..600f,
                        display = clock(c.songRepeatSeconds), default = d.songRepeatSeconds) {
                        set(c.copy(songRepeatSeconds = it))
                    }
                }
                if (c.songTiming == CoverTextTiming.AT_TIME) {
                    CompactLevel("Momento", c.songAtSeconds, 0f..1800f,
                        display = clock(c.songAtSeconds), default = d.songAtSeconds) {
                        set(c.copy(songAtSeconds = it))
                    }
                }
            }
        }

        PersonalizationGroup("12", "Assinatura", "O seu nome, pequeno, num canto") {
            CompactToggle("Mostrar", c.authorEnabled) { set(c.copy(authorEnabled = it)) }
            if (c.authorEnabled) {
                OutlinedTextField(value = c.authorText,
                    onValueChange = { onSettingsChange(settings.copy(cover = c.copy(
                        authorText = it.replace('\n', ' ').take(CoverStageControls.MAX_AUTHOR)))) },
                    label = { Text("Texto") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                CornerChips(c.authorCorner) {
                    // A new corner starts from that corner again.
                    if (it != c.authorCorner) set(c.copy(authorCorner = it, authorOffsetX = 0f, authorOffsetY = 0f))
                }
                CompactLevel("Tamanho", c.authorSize, 0f..1f, default = d.authorSize) { set(c.copy(authorSize = it)) }
                CompactLevel("Distância da borda", c.authorMargin, 0f..1f, default = d.authorMargin) {
                    set(c.copy(authorMargin = it))
                }
                PositionLevels(c.authorCorner, c.authorOffsetX, c.authorOffsetY) { x, y -> set(c.copy(authorOffsetX = x, authorOffsetY = y)) }
                CompactLevel("Opacidade", c.authorOpacity, 0f..1f, default = d.authorOpacity) {
                    set(c.copy(authorOpacity = it))
                }
                // Revelar is drawn for the song name only.
                FxChips(c.authorFx, CoverTextFx.values().filter { it != CoverTextFx.REVEAL }) {
                    set(c.copy(authorFx = it))
                }
            }
        }

        PersonalizationGroup("13", "Logo do canal", "A sua imagem num canto, animada com a música") {
            CompactToggle("Mostrar", c.logoEnabled) { set(c.copy(logoEnabled = it)) }
            if (c.logoEnabled) {
                FelineImageRow("Imagem do logo", settings.centerLogoUri, onPickLogo) {
                    onSettingsChange(settings.copy(centerLogoUri = ""))
                }
                Text(if (settings.centerLogoUri.isBlank()) "Escolha uma imagem; PNG com fundo transparente fica melhor."
                    else "A mesma imagem do logo usada nas outras cenas.", color = muted, fontSize = 11.sp)
                CornerChips(c.logoCorner) {
                    // A new corner starts from that corner again.
                    if (it != c.logoCorner) set(c.copy(logoCorner = it, logoOffsetX = 0f, logoOffsetY = 0f))
                }
                CompactLevel("Tamanho", c.logoSize, 0f..1f, default = d.logoSize) { set(c.copy(logoSize = it)) }
                CompactLevel("Distância da borda", c.logoMargin, 0f..1f, default = d.logoMargin) {
                    set(c.copy(logoMargin = it))
                }
                PositionLevels(c.logoCorner, c.logoOffsetX, c.logoOffsetY) { x, y -> set(c.copy(logoOffsetX = x, logoOffsetY = y)) }
                CompactLevel("Opacidade", c.logoOpacity, 0f..1f, default = d.logoOpacity) {
                    set(c.copy(logoOpacity = it))
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverLogoAnim.values().forEach { anim ->
                        EternoChip(label = anim.label, selected = c.logoAnim == anim, onClick = {
                            haptics.tick(); set(c.copy(logoAnim = anim))
                        })
                    }
                }
                Text(c.logoAnim.subtitle, color = muted, fontSize = 11.sp)
                if (c.logoAnim != CoverLogoAnim.STATIC) {
                    CompactLevel("Força da animação", c.logoAnimAmount, 0f..1f, default = d.logoAnimAmount) {
                        set(c.copy(logoAnimAmount = it))
                    }
                }
                if (c.logoCorner == c.authorCorner && c.authorEnabled &&
                    kotlin.math.abs(c.logoOffsetX - c.authorOffsetX) < .15f &&
                    kotlin.math.abs(c.logoOffsetY - c.authorOffsetY) < .10f) {
                    Text("A assinatura está no mesmo lugar: mude o canto ou a posição para não sobrepor.",
                        color = EternoColors.Warning, fontSize = 11.sp)
                }
            }
        }

        PersonalizationGroup("14", "Entrada e saída", "A capa surge no início e some no fim") {
            CompactToggle("Ativar", c.introOutro) { set(c.copy(introOutro = it)) }
            if (c.introOutro) {
                CompactLevel("Duração da entrada", c.introSeconds, .5f..6f,
                    display = "%.1f s".format(c.introSeconds), default = d.introSeconds) {
                    set(c.copy(introSeconds = it))
                }
                CompactLevel("Duração da saída", c.outroSeconds, .5f..8f,
                    display = "%.1f s".format(c.outroSeconds), default = d.outroSeconds) {
                    set(c.copy(outroSeconds = it))
                }
            }
            CompactToggle("Barra de progresso", c.progressBar) { set(c.copy(progressBar = it)) }
            if (c.progressBar) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverProgressStyle.values().forEach { st ->
                        EternoChip(label = st.label, selected = c.progressStyle == st, onClick = {
                            haptics.tick(); set(c.copy(progressStyle = st))
                        })
                    }
                }
                Text(c.progressStyle.subtitle, color = EternoColors.Muted, fontSize = 11.sp)
                CompactToggle("Tempo (passado e total)", c.progressTimer) { set(c.copy(progressTimer = it)) }
            }
        }

        PersonalizationGroup("♪", "Etiqueta de BPM e tom",
            if (c.tagEnabled) listOfNotNull("BPM".takeIf { c.tagBpm }, "tom".takeIf { c.tagKey })
                .joinToString(" e ").ifEmpty { "nada escolhido" } + " · " + c.tagCorner.label
            else "Mostra o andamento e o tom da música, achados na análise", c.tagEnabled) {
            CompactToggle("Ativar", c.tagEnabled) { set(c.copy(tagEnabled = it)) }
            if (c.tagEnabled) {
                Text("Os valores vêm da análise da música: aparecem quando ela termina. O tom é uma " +
                    "estimativa; se a música não deixar claro, a etiqueta mostra só o BPM.",
                    color = EternoColors.Muted, fontSize = 11.sp)
                CompactToggle("BPM", c.tagBpm) { set(c.copy(tagBpm = it)) }
                CompactToggle("Tom", c.tagKey) { set(c.copy(tagKey = it)) }
                if (c.tagKey) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        KeyNotation.values().forEach { k ->
                            EternoChip(label = k.label, selected = c.tagNotation == k, onClick = {
                                haptics.tick(); set(c.copy(tagNotation = k))
                            })
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverCorner.values().forEach { k ->
                        EternoChip(label = k.label, selected = c.tagCorner == k, onClick = {
                            haptics.tick(); set(c.copy(tagCorner = k))
                        })
                    }
                }
                CompactLevel("Tamanho", c.tagSize, 0f..1f, default = d.tagSize) { set(c.copy(tagSize = it)) }
                CompactLevel("Afastar da borda", c.tagOffsetY, 0f..1f, default = 0f) { set(c.copy(tagOffsetY = it)) }
                HexSetting("Cor (#RRGGBB)", c.tagColorHex) { set(c.copy(tagColorHex = it)) }
            }
        }

        PersonalizationGroup("▣", "Tela final · YouTube",
            if (c.endEnabled) "${c.endLayout.label} · ${c.endSeconds.toInt()} s"
            else "Os últimos segundos com espaço para vídeos e inscrição", c.endEnabled) {
            CompactToggle("Ativar", c.endEnabled) { set(c.copy(endEnabled = it)) }
            if (c.endEnabled) {
                Text("Aparece nos últimos segundos e fica parada (sem tremer), para você encaixar " +
                    "os elementos da tela final no YouTube Studio. No YouTube ela só funciona em vídeos " +
                    "normais, não em Shorts.", color = EternoColors.Muted, fontSize = 11.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverEndLayout.values().forEach { layout ->
                        EternoChip(label = layout.label, selected = c.endLayout == layout, onClick = {
                            haptics.tick(); set(c.copy(endLayout = layout))
                        })
                    }
                }
                Text(c.endLayout.subtitle, color = EternoColors.Muted, fontSize = 11.sp)
                CompactLevel("Duração", c.endSeconds, CoverEndScreen.MIN_SECONDS..CoverEndScreen.MAX_SECONDS,
                    display = "${c.endSeconds.toInt()} s", default = 12f) {
                    set(c.copy(endSeconds = kotlin.math.round(it)))
                }
                OutlinedTextField(value = c.endText,
                    onValueChange = { onSettingsChange(settings.copy(cover = c.copy(
                        endText = it.replace('\n', ' ').take(CoverEndScreen.MAX_TEXT)))) },
                    label = { Text("Texto principal") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = c.endSubText,
                    onValueChange = { onSettingsChange(settings.copy(cover = c.copy(
                        endSubText = it.replace('\n', ' ').take(CoverEndScreen.MAX_TEXT)))) },
                    label = { Text("Texto menor") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                CompactToggle("Molduras-guia dos vídeos e da inscrição", c.endGuides) { set(c.copy(endGuides = it)) }
                CompactLevel("Escurecer o fundo", c.endDim, 0f..1f, default = .65f) { set(c.copy(endDim = it)) }
                HexSetting("Cor das molduras (#RRGGBB)", c.endAccentHex) { set(c.copy(endAccentHex = it)) }
                if (c.introOutro && c.outroSeconds > 1f) {
                    Text("A saída (grupo Entrada e saída) escurece o palco no fim; a tela final continua por cima.",
                        color = EternoColors.Muted, fontSize = 11.sp)
                }
            }
        }

        PersonalizationGroup("☰", "Lista de faixas · mix",
            if (c.trackEnabled || c.stageFx.nowPlaying) "${CoverTrackList.parse(c.trackList).size} faixas · " +
                listOfNotNull(c.trackCorner.label.takeIf { c.trackEnabled }, "agora tocando".takeIf { c.stageFx.nowPlaying }).joinToString(" · ")
            else "Para mixes: a lista no canto e o aviso \"Agora tocando\"", c.trackEnabled || c.stageFx.nowPlaying) {
            val np = c.stageFx
            CompactToggle("Lista no canto", c.trackEnabled) { set(c.copy(trackEnabled = it)) }
            CompactToggle("Aviso \"Agora tocando / A seguir\"", np.nowPlaying) { set(c.copy(stageFx = np.copy(nowPlaying = it))) }
            if (np.nowPlaying) {
                Text("Um cartão entra pela esquerda quando cada faixa começa e, se quiser, avisa a próxima " +
                    "uns segundos antes. Escreva \"Artista - Música\" na linha para mostrar o artista embaixo. " +
                    "Usa a cor de destaque da lista.", color = EternoColors.Muted, fontSize = 11.sp)
                CompactToggle("Avisar a próxima (A seguir)", np.nowNext) { set(c.copy(stageFx = np.copy(nowNext = it))) }
                CompactLevel("Fica na tela", np.nowSec, CoverNowPlaying.MIN_SEC..CoverNowPlaying.MAX_SEC,
                    display = "%.1f s".format(np.nowSec), default = 5f) {
                    set(c.copy(stageFx = np.copy(nowSec = kotlin.math.round(it * 2f) / 2f)))
                }
                CompactLevel("Posição vertical", np.nowY, .10f..0.92f, default = .80f) { set(c.copy(stageFx = np.copy(nowY = it))) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Português" to ("AGORA TOCANDO" to "A SEGUIR"), "English" to ("NOW PLAYING" to "UP NEXT")).forEach { (name, l) ->
                        EternoChip(label = name, selected = np.nowLabel == l.first && np.nextLabel == l.second, onClick = {
                            haptics.tick(); set(c.copy(stageFx = np.copy(nowLabel = l.first, nextLabel = l.second)))
                        })
                    }
                }
                if (c.trackEnabled && !c.trackCorner.top && c.trackCorner.left && np.nowY > .6f) {
                    Text("A lista também está embaixo à esquerda: suba o aviso ou mude o canto da lista.",
                        color = EternoColors.Text, fontSize = 11.sp)
                }
            }
            if (c.trackEnabled || np.nowPlaying) {
                val tracks = remember(c.trackList) { CoverTrackList.parse(c.trackList) }
                Text("Uma faixa por linha, com o tempo em que ela começa no áudio: \"0:00 Abertura\", " +
                    "\"3:25 Segunda faixa\", \"1:02:10 Final\". A lista fica parada no canto e destaca a que está tocando.",
                    color = EternoColors.Muted, fontSize = 11.sp)
                OutlinedTextField(value = c.trackList,
                    onValueChange = { onSettingsChange(settings.copy(cover = c.copy(
                        trackList = it.take(CoverTrackList.MAX_TEXT)))) },
                    label = { Text("Faixas") }, minLines = 4, maxLines = 10, modifier = Modifier.fillMaxWidth())
                Text(if (tracks.isEmpty()) "Nenhuma linha com tempo reconhecida ainda."
                    else "${tracks.size} faixas reconhecidas" + (if (tracks.size == CoverTrackList.MAX_TRACKS) " (máximo)" else "") + ".",
                    color = EternoColors.Muted, fontSize = 11.sp)
                if (tracks.isNotEmpty()) {
                    val issues = CoverTrackList.chapterIssues(tracks, 0f)
                    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                    var copied by remember(c.trackList) { mutableStateOf(false) }
                    Text(if (issues.isEmpty()) "Pronta para virar capítulos na descrição do YouTube."
                        else "Para virar capítulos no YouTube: " + issues.joinToString(" "),
                        color = if (issues.isEmpty()) EternoColors.Muted else EternoColors.Text, fontSize = 11.sp)
                    TextButton(onClick = {
                        haptics.tick()
                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(CoverTrackList.chapters(tracks)))
                        copied = true
                    }) { Text(if (copied) "Capítulos copiados" else "Copiar capítulos para a descrição") }
                }
                if (c.trackEnabled) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CoverCorner.values().forEach { k ->
                            EternoChip(label = k.label, selected = c.trackCorner == k, onClick = {
                                haptics.tick(); set(c.copy(trackCorner = k))
                            })
                        }
                    }
                    val sameCorner = listOfNotNull(
                        "a etiqueta de BPM e tom".takeIf { c.tagEnabled && c.tagCorner == c.trackCorner },
                        "a assinatura".takeIf { c.authorEnabled && c.authorCorner == c.trackCorner },
                        "o logo".takeIf { c.logoEnabled && c.logoCorner == c.trackCorner })
                    if (sameCorner.isNotEmpty()) {
                        Text("No mesmo canto: ${sameCorner.joinToString(", ")}. Escolha outro canto para a lista ou para eles.",
                            color = EternoColors.Text, fontSize = 11.sp)
                    }
                    CompactLevel("Linhas visíveis", c.trackRows.toFloat(),
                        CoverTrackList.MIN_ROWS.toFloat()..CoverTrackList.MAX_ROWS.toFloat(),
                        display = "${c.trackRows}", default = 5f) { set(c.copy(trackRows = it.roundToInt())) }
                    CompactLevel("Tamanho", c.trackSize, 0f..1f, default = d.trackSize) { set(c.copy(trackSize = it)) }
                    CompactLevel("Fundo do painel", c.trackPanel, 0f..1f, default = d.trackPanel) { set(c.copy(trackPanel = it)) }
                    CompactLevel("Afastar da borda", c.trackOffsetY, 0f..1f, default = 0f) { set(c.copy(trackOffsetY = it)) }
                }
                HexSetting("Cor de destaque (#RRGGBB)", c.trackColorHex) { set(c.copy(trackColorHex = it)) }
            }
        }

        PersonalizationGroup("▶", "Texto para o YouTube",
            "Título, descrição com capítulos e hashtags prontos para copiar", false) {
            val yt = remember { mutableStateOf(YouTubeDescription.loadFooter(context) to YouTubeDescription.loadTags(context)) }
            var lang by remember { mutableStateOf(YouTubeDescription.Language.PT) }
            val (footer, channelTags) = yt.value
            fun keep(f: String, t: String) {
                yt.value = f to t
                YouTubeDescription.save(context, f, t)
            }
            val tracks = remember(c.trackList) { CoverTrackList.parse(c.trackList) }
            val tags = YouTubeDescription.hashtags(settings.songTitle, settings.songArtist, channelTags, portrait)
            val title = YouTubeDescription.title(settings.songTitle, settings.songArtist, musicName, portrait)
            val text = YouTubeDescription.description(settings.songTitle, settings.songArtist, tracks, footer, tags, lang, musicName)
            Text("Usa o nome da música e o artista do projeto, os capítulos da lista de faixas (quando houver) e " +
                "o rodapé do canal, que fica salvo para os próximos vídeos." +
                (if (portrait) " Vídeo vertical: entra #Shorts." else ""), color = muted, fontSize = 11.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                YouTubeDescription.Language.values().forEach { l ->
                    EternoChip(label = l.label, selected = lang == l, onClick = { haptics.tick(); lang = l })
                }
            }
            OutlinedTextField(value = footer,
                onValueChange = { keep(it.take(YouTubeDescription.MAX_FOOTER), channelTags) },
                label = { Text("Rodapé do canal (links, créditos)") }, minLines = 2, maxLines = 6, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = channelTags,
                onValueChange = { keep(footer, it.take(YouTubeDescription.MAX_FOOTER)) },
                label = { Text("Hashtags do canal (ex.: funk phonk remix)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text(title.ifEmpty { "(sem título)" }, color = EternoColors.Text, fontSize = 12.sp)
            Text(text.take(600) + if (text.length > 600) "…" else "", color = muted, fontSize = 11.sp)
            Text("As ${YouTubeDescription.SHOWN_HASHTAGS} primeiras hashtags aparecem acima do título no YouTube.",
                color = muted, fontSize = 11.sp)
            val issues = YouTubeDescription.issues(title, text, tags, tracks)
            if (issues.isNotEmpty()) Text(issues.joinToString(" "), color = EternoColors.Text, fontSize = 11.sp)
            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            var copied by remember { mutableStateOf("") }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = {
                    haptics.tick(); clipboard.setText(androidx.compose.ui.text.AnnotatedString(title)); copied = "title"
                }) { Text(if (copied == "title") "Título copiado" else "Copiar título") }
                TextButton(onClick = {
                    haptics.tick(); clipboard.setText(androidx.compose.ui.text.AnnotatedString(text)); copied = "text"
                }) { Text(if (copied == "text") "Descrição copiada" else "Copiar descrição") }
            }
        }

        PersonalizationGroup("🎬", "Cartão de abertura",
            if (c.openEnabled) "${c.openStyle.label} · ${"%.1f".format(c.openSeconds)} s"
            else "Título, artista e uma chamada nos primeiros segundos", c.openEnabled) {
            CompactToggle("Ativar", c.openEnabled) { set(c.copy(openEnabled = it)) }
            if (c.openEnabled) {
                Text("Aparece no começo do vídeo, parado (sem tremer), e depois abre para o palco. " +
                    "Título e artista vazios usam os da música, quando preenchidos no projeto. A entrada do palco, " +
                    "o nome da música e o player esperam o cartão abrir; o botão Inscreva-se espera ele terminar.", color = EternoColors.Muted, fontSize = 11.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverOpenStyle.values().forEach { style ->
                        EternoChip(label = style.label, selected = c.openStyle == style, onClick = {
                            haptics.tick(); set(c.copy(openFx = c.openFx.copy(style = style)))
                        })
                    }
                }
                Text(c.openStyle.subtitle, color = EternoColors.Muted, fontSize = 11.sp)
                CompactLevel("Duração", c.openSeconds, CoverOpening.MIN_SECONDS..CoverOpening.MAX_SECONDS,
                    display = "%.1f s".format(c.openSeconds), default = 3.5f) {
                    set(c.copy(openFx = c.openFx.copy(seconds = kotlin.math.round(it * 2f) / 2f)))
                }
                OutlinedTextField(value = c.openKicker,
                    onValueChange = { onSettingsChange(settings.copy(cover = c.copy(openFx = c.openFx.copy(
                        kicker = it.replace('\n', ' ').take(CoverOpening.MAX_KICKER))))) },
                    label = { Text("Chamada (em cima)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = c.openTitle,
                    onValueChange = { onSettingsChange(settings.copy(cover = c.copy(openFx = c.openFx.copy(
                        title = it.replace('\n', ' ').take(CoverOpening.MAX_TEXT))))) },
                    label = { Text("Título (vazio = nome da música)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = c.openSubtitle,
                    onValueChange = { onSettingsChange(settings.copy(cover = c.copy(openFx = c.openFx.copy(
                        subtitle = it.replace('\n', ' ').take(CoverOpening.MAX_TEXT))))) },
                    label = { Text("Linha de baixo (vazio = artista)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                HexSetting("Cor de destaque (#RRGGBB)", c.openAccentHex) { set(c.copy(openFx = c.openFx.copy(accentHex = it))) }
                Text("Fundo do cartão", color = EternoColors.Text, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverOpenBackdrop.values().forEach { v ->
                        EternoChip(label = v.label, selected = c.openFx.backdrop == v, onClick = {
                            haptics.tick(); set(c.copy(openFx = c.openFx.copy(backdrop = v)))
                        })
                    }
                }
                Text("Saída", color = EternoColors.Text, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverOpenExit.values().forEach { v ->
                        EternoChip(label = v.label, selected = c.openFx.exit == v, onClick = {
                            haptics.tick(); set(c.copy(openFx = c.openFx.copy(exit = v)))
                        })
                    }
                }
                Text("Posição dos textos", color = EternoColors.Text, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoverOpenPlace.values().forEach { v ->
                        EternoChip(label = v.label, selected = c.openFx.place == v, onClick = {
                            haptics.tick(); set(c.copy(openFx = c.openFx.copy(place = v)))
                        })
                    }
                }
                CompactLevel("Tamanho dos textos", c.openFx.size, CoverOpenFx.MIN_SIZE..CoverOpenFx.MAX_SIZE,
                    display = "${(c.openFx.size * 100).toInt()}%", default = 1f) {
                    set(c.copy(openFx = c.openFx.copy(size = it)))
                }
                CompactToggle("Linha de destaque", c.openFx.line) { set(c.copy(openFx = c.openFx.copy(line = it))) }
                Text("\"Do estilo\" usa o fundo e a saída próprios de cada estilo. Sem fundo, o cartão fica só com os textos por cima do palco.",
                    color = EternoColors.Muted, fontSize = 11.sp)
            }
        }

        PersonalizationGroup("🔔", "Botão Inscreva-se",
            if (c.subEnabled) "Aos ${formatSubTime(c.subAt)}" + (if (c.subEvery > 0f) " · a cada ${c.subEvery.toInt()} s" else "")
            else "Um botão animado que aparece, é clicado e toca o sino", c.subEnabled) {
            CompactToggle("Ativar", c.subEnabled) { set(c.copy(subEnabled = it)) }
            if (c.subEnabled) {
                Text("Desenhado do zero, sem marca de nenhuma plataforma. Uma seta entra, clica, " +
                    "o botão vira \"inscrito\" e o sino balança.", color = EternoColors.Muted, fontSize = 11.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val current = CoverSubscribe.languageOf(c)
                    CoverSubscribe.Language.values().forEach { lang ->
                        EternoChip(label = lang.label, selected = current == lang, onClick = {
                            haptics.tick(); set(c.copy(subText = lang.text, subDoneText = lang.done))
                        })
                    }
                }
                CompactLevel("Aparece em", c.subAt, 0f..300f, display = formatSubTime(c.subAt), default = d.subAt) {
                    set(c.copy(subAt = kotlin.math.round(it)))
                }
                CompactLevel("Repetir", c.subEvery, 0f..CoverSubscribe.MAX_EVERY,
                    display = if (c.subEvery <= 0f) "Só uma vez" else "a cada ${c.subEvery.toInt()} s", default = 0f) {
                    val v = kotlin.math.round(it / 5f) * 5f
                    set(c.copy(subEvery = if (v < CoverSubscribe.MIN_EVERY) 0f else v))
                }
                CompactLevel("Tamanho", c.subSize, 0f..1f, default = d.subSize) { set(c.copy(subSize = it)) }
                CompactLevel("Posição horizontal", c.subX, 0f..1f, default = d.subX) { set(c.copy(subX = it)) }
                CompactLevel("Posição vertical", c.subY, 0f..1f, default = d.subY) { set(c.copy(subY = it)) }
                OutlinedTextField(value = c.subText,
                    onValueChange = { onSettingsChange(settings.copy(cover = c.copy(
                        subText = it.replace('\n', ' ').take(CoverSubscribe.MAX_TEXT)))) },
                    label = { Text("Texto do botão") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = c.subDoneText,
                    onValueChange = { onSettingsChange(settings.copy(cover = c.copy(
                        subDoneText = it.replace('\n', ' ').take(CoverSubscribe.MAX_TEXT)))) },
                    label = { Text("Texto depois do clique") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                CompactToggle("Sino", c.subBell) { set(c.copy(subBell = it)) }
                CompactToggle("Seta clicando", c.subCursor) { set(c.copy(subCursor = it)) }
                HexSetting("Cor do botão (#RRGGBB)", c.subColorHex) { set(c.copy(subColorHex = it)) }
            }
        }

        val stk = c.stageFx
        PersonalizationGroup("💬", "Engajamento · Shorts",
            if (stk.stickersOn) listOfNotNull("som".takeIf { stk.soundBadge }, "pergunta".takeIf { stk.askEnabled })
                .joinToString(" · ") else "\"Ative o som\" no começo e uma pergunta pedindo comentário", stk.stickersOn) {
            Text("Adesivos desenhados do zero, que seguram quem chega com o som desligado e chamam " +
                "comentários (o que ajuda o vídeo a ser mostrado). Pulam junto com o kick.",
                color = EternoColors.Muted, fontSize = 11.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverStickers.Language.values().forEach { lang ->
                    EternoChip(label = lang.label, selected = stk.soundText == lang.sound && stk.askText == lang.ask, onClick = {
                        haptics.tick(); set(c.copy(stageFx = stk.copy(soundText = lang.sound, askText = lang.ask)))
                    })
                }
            }
            CompactToggle("\"Ative o som\" no começo", stk.soundBadge) { set(c.copy(stageFx = stk.copy(soundBadge = it))) }
            if (stk.soundBadge) {
                CompactLevel("Fica na tela", stk.soundSec, CoverStickers.MIN_SOUND_SEC..CoverStickers.MAX_SOUND_SEC,
                    display = "%.1f s".format(stk.soundSec), default = 3.5f) {
                    set(c.copy(stageFx = stk.copy(soundSec = kotlin.math.round(it * 2f) / 2f)))
                }
                OutlinedTextField(value = stk.soundText,
                    onValueChange = { set(c.copy(stageFx = stk.copy(soundText = it.replace('\n', ' ').take(CoverStickers.MAX_TEXT)))) },
                    label = { Text("Texto do aviso de som") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            CompactToggle("Pergunta para comentar", stk.askEnabled) { set(c.copy(stageFx = stk.copy(askEnabled = it))) }
            if (stk.askEnabled) {
                CompactLevel("Aparece em", stk.askAt, 0f..120f, display = formatSubTime(stk.askAt), default = 4f) {
                    set(c.copy(stageFx = stk.copy(askAt = kotlin.math.round(it))))
                }
                CompactLevel("Repetir", stk.askEvery, 0f..CoverStickers.MAX_EVERY,
                    display = if (stk.askEvery <= 0f) "Só uma vez" else "a cada ${stk.askEvery.toInt()} s", default = 0f) {
                    val v = kotlin.math.round(it / 5f) * 5f
                    set(c.copy(stageFx = stk.copy(askEvery = if (v < CoverStickers.MIN_EVERY) 0f else v)))
                }
                CompactLevel("Posição vertical", stk.askY, .08f..0.92f, default = .70f) {
                    set(c.copy(stageFx = stk.copy(askY = it)))
                }
                OutlinedTextField(value = stk.askText,
                    onValueChange = { set(c.copy(stageFx = stk.copy(askText = it.replace('\n', ' ').take(CoverStickers.MAX_TEXT)))) },
                    label = { Text("Pergunta") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Ideias: \"Nota de 0 a 10?\", \"Qual parte você mais curtiu?\", \"Marca quem precisa ouvir isso\".",
                    color = EternoColors.Muted, fontSize = 11.sp)
            }
            if (stk.stickersOn) HexSetting("Cor de destaque (#RRGGBB)", stk.stickerColorHex) {
                set(c.copy(stageFx = stk.copy(stickerColorHex = it)))
            }
        }

        PersonalizationGroup("15", "Efeitos extras", "Adicione o que quiser; em 0% fica desligado") {
            CompactLevel("Poeira de luz", c.fxDust, 0f..1f, default = d.fxDust) { set(c.copy(fxDust = it)) }
            CompactLevel("Luz vazada", c.fxLightLeak, 0f..1f, default = d.fxLightLeak) {
                set(c.copy(fxLightLeak = it))
            }
            CompactLevel("Brilho passando na capa", c.fxSheen, 0f..1f, default = d.fxSheen) {
                set(c.copy(fxSheen = it))
            }
            if (c.fxSheen > 0f) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EternoChip(label = "Reage ao beat", selected = c.fxSheenBeat, onClick = {
                        haptics.tick(); set(c.copy(fxSheenBeat = true))
                    })
                    EternoChip(label = "Passa sem reagir", selected = !c.fxSheenBeat, onClick = {
                        haptics.tick(); set(c.copy(fxSheenBeat = false))
                    })
                }
                Text(if (c.fxSheenBeat) "No kick a luz acelera e anda mais rápido, sempre para a frente. Começa quando a análise termina."
                    else "A luz passa sempre na mesma velocidade.", color = muted, fontSize = 11.sp)
            }
            CompactLevel("Ecos da capa no kick", c.fxEcho, 0f..1f, default = d.fxEcho) { set(c.copy(fxEcho = it)) }
            CompactLevel("Reflexo no piso", c.fxReflection, 0f..1f, default = d.fxReflection) {
                set(c.copy(fxReflection = it))
            }
            CompactLevel("Espectro ao lado da capa", c.fxSpectrum, 0f..1f, default = d.fxSpectrum) {
                set(c.copy(fxSpectrum = it))
            }
            CompactLevel("Granulado", c.fxGrain, 0f..1f, default = d.fxGrain) { set(c.copy(fxGrain = it)) }
            if (c.fxEcho > 0f && !c.beatTarget.cover)
                Text("Os ecos só aparecem quando a capa reage ao beat.", color = muted, fontSize = 11.sp)
            Text("${(c.fxGrain * 100).roundToInt()}% de granulado ajuda o YouTube a não criar faixas no desfoque.",
                color = muted, fontSize = 11.sp)
        }
    }
}

/**
 * Free position from the chosen corner: two sliders that only move away from it
 * (0% = the corner, 100% = the far side of the frame). The item never leaves the frame.
 */
@Composable
private fun PositionLevels(corner: CoverCorner, x: Float, y: Float, onChange: (Float, Float) -> Unit) {
    fun shown(v: Float) = CoverStageMath.offsetLabel(v)
    CompactLevel("Posição horizontal (← →)", x, CoverStageMath.offsetRangeX(corner), display = shown(x), default = 0f) {
        onChange(it, y)
    }
    CompactLevel("Posição vertical (↓ ↑)", y, CoverStageMath.offsetRangeY(corner), display = shown(y), default = 0f) {
        onChange(x, it)
    }
    if (x != 0f || y != 0f) {
        TextButton(onClick = { onChange(0f, 0f) }) { Text("Voltar ao canto", fontSize = 12.sp) }
    }
}

@Composable
private fun CornerChips(selected: CoverCorner, onPick: (CoverCorner) -> Unit) {
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    Text("Canto", color = EternoColors.Text, fontSize = 12.sp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CoverCorner.values().forEach { corner ->
            EternoChip(label = corner.label, selected = selected == corner,
                onClick = { haptics.tick(); onPick(corner) })
        }
    }
}

@Composable
private fun FxChips(selected: CoverTextFx, options: List<CoverTextFx>, onPick: (CoverTextFx) -> Unit) {
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    Text("Efeito", color = EternoColors.Text, fontSize = 12.sp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { fx ->
            EternoChip(label = fx.label, selected = selected == fx,
                onClick = { haptics.tick(); onPick(fx) })
        }
    }
}

@Composable
private fun TimingChips(selected: CoverTextTiming, onPick: (CoverTextTiming) -> Unit) {
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    Text("Quando aparece", color = EternoColors.Text, fontSize = 12.sp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CoverTextTiming.values().forEach { timing ->
            EternoChip(label = timing.label, selected = selected == timing,
                onClick = { haptics.tick(); onPick(timing) })
        }
    }
}

/** 95 -> "1:35". */
private fun clock(seconds: Float): String {
    val s = seconds.toInt().coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

/**
 * Block 9: Personalizar of the Cover Stage holds two editors, the cover itself and
 * its lyrics (the Lyrics Studio panel without its background).
 */
@Composable
internal fun CoverEditorSwitch(lyrics: Boolean, lyricsOn: Boolean, onChange: (Boolean) -> Unit) {
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(false to "Capa e efeitos", true to if (lyricsOn) "Letra · ligada" else "Letra").forEach { (mode, label) ->
            EternoChip(label = label, selected = lyrics == mode, onClick = { haptics.tick(); onChange(mode) })
        }
    }
}


/** Shorts player (1.13.0): the song as a player card over the stage. */
@Composable
private fun CoverMediaGroup(c: CoverStageControls, d: CoverStageControls, set: (CoverStageControls) -> Unit) {
    val context = LocalContext.current
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    val muted = EternoColors.Muted
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val video = CoverBgMedia.isVideo(context.contentResolver.getType(uri))
            set(c.copy(bgMediaEnabled = true, bgMediaUri = uri.toString(), bgMediaVideo = video))
        }
    }
    val has = c.bgMediaUri.isNotBlank()
    PersonalizationGroup("🎞", "Vídeo ou imagem no fundo",
        if (c.bgMediaEnabled && has) (if (c.bgMediaVideo) "Vídeo em loop" else "Imagem") + " · " + c.bgMediaWhen.label
        else "O seu clipe em loop ou uma foto, com tamanho, cor e desfoque", c.bgMediaEnabled && has) {
        Text("Escolha um vídeo curto (ele repete em loop, no ritmo do tempo da música) ou uma imagem. " +
            "Os efeitos do fundo (zoom na batida, tremida, distorções, profundidade) também agem sobre ele.",
            color = muted, fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = { haptics.tick(); picker.launch(arrayOf("video/*", "image/*")) }) {
                Text(if (has) "Trocar vídeo ou imagem" else "Escolher vídeo ou imagem")
            }
            if (has) TextButton(onClick = {
                haptics.tick(); set(c.copy(bgMediaEnabled = false, bgMediaUri = "", bgMediaVideo = false))
            }) { Text("Tirar do fundo") }
        }
        if (has) {
            CompactToggle("Mostrar no fundo", c.bgMediaEnabled) { set(c.copy(bgMediaEnabled = it)) }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverMediaWhen.values().forEach { w ->
                    EternoChip(label = w.label, selected = c.bgMediaWhen == w, onClick = {
                        haptics.tick(); set(c.copy(bgMediaWhen = w))
                    })
                }
            }
            Text(c.bgMediaWhen.subtitle, color = muted, fontSize = 11.sp)
            CompactLevel("Cobertura", c.bgMediaOpacity, 0f..1f, default = d.bgMediaOpacity) {
                set(c.copy(bgMediaOpacity = it))
            }
            CompactLevel("Tamanho", c.bgMediaZoom, CoverBgMedia.MIN_ZOOM..CoverBgMedia.MAX_ZOOM,
                display = "×" + "%.2f".format(c.bgMediaZoom), default = d.bgMediaZoom) { set(c.copy(bgMediaZoom = it)) }
            CompactLevel("Enquadrar (horizontal)", c.bgMediaX, -1f..1f,
                display = "${(c.bgMediaX * 100f).roundToInt()}", default = 0f) { set(c.copy(bgMediaX = it)) }
            CompactLevel("Enquadrar (vertical)", c.bgMediaY, -1f..1f,
                display = "${(c.bgMediaY * 100f).roundToInt()}", default = 0f) { set(c.copy(bgMediaY = it)) }
            CompactLevel("Desfoque", c.bgMediaBlur, 0f..1f, default = d.bgMediaBlur) { set(c.copy(bgMediaBlur = it)) }
            CompactLevel("Brilho", c.bgMediaBright, 0f..1.5f, default = d.bgMediaBright) { set(c.copy(bgMediaBright = it)) }
            CompactLevel("Contraste", c.bgMediaContrast, 0f..2f, default = d.bgMediaContrast) {
                set(c.copy(bgMediaContrast = it))
            }
            CompactLevel("Saturação", c.bgMediaSat, 0f..2f, default = d.bgMediaSat) { set(c.copy(bgMediaSat = it)) }
            if (c.bgMediaVideo) {
                CompactLevel("Velocidade do loop", c.bgMediaSpeed, CoverBgMedia.MIN_SPEED..CoverBgMedia.MAX_SPEED,
                    display = "×" + "%.2f".format(c.bgMediaSpeed), default = d.bgMediaSpeed) {
                    set(c.copy(bgMediaSpeed = it))
                }
            }
            CompactToggle("Espelhar", c.bgMediaMirror) { set(c.copy(bgMediaMirror = it)) }
            Text("Enquadrar só muda algo quando o vídeo ou a imagem passa da tela (formato diferente ou tamanho maior).",
                color = muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun CoverPlayerGroup(c: CoverStageControls, set: (CoverStageControls) -> Unit) {
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    val muted = EternoColors.Muted
    val d = when (c.playerStyle) {
        CoverPlayerStyle.GLASS -> CoverStageControls.shortGlass()
        CoverPlayerStyle.CAPSULE -> CoverStageControls.shortCapsule()
        else -> CoverStageControls.shortPreview()
    }
    PersonalizationGroup("▶", "Player · Shorts",
        if (c.playerOn) c.playerStyle.label else "Mostra a música como um player de celular", c.playerOn) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CoverPlayerStyle.values().forEach { style ->
                EternoChip(label = style.label, selected = c.playerStyle == style, onClick = {
                    haptics.tick()
                    // A new style starts with its own backdrop and accent; sizes stay.
                    val base = when (style) {
                        CoverPlayerStyle.GLASS -> CoverStageControls.shortGlass()
                        CoverPlayerStyle.CAPSULE -> CoverStageControls.shortCapsule()
                        else -> CoverStageControls.shortPreview()
                    }
                    set(if (style == CoverPlayerStyle.OFF) c.copy(playerStyle = style)
                        else c.copy(playerStyle = style, playerBackdrop = base.playerBackdrop,
                            playerAccentHex = style.defaultAccent()))
                })
            }
        }
        Text(c.playerStyle.subtitle, color = muted, fontSize = 11.sp)
        if (c.playerOn) {
            Text("O player usa a capa, o nome da música, o artista e a assinatura do canal. " +
                "Para Shorts, exporte em 9:16 e escolha o trecho na exportação.", color = muted, fontSize = 11.sp)
            CompactToggle("Fundo preto", c.playerBackdrop) { set(c.copy(playerBackdrop = it)) }
            Text(if (c.playerBackdrop) "Com o fundo preto, a capa desfocada some. Os efeitos de fundo do grupo " +
                    "Efeitos 2.0, a poeira, a luz vazada, o grão, o logo e as partículas aparecem sobre o preto."
                else "Sem o fundo preto, o fundo é a capa desfocada (ajuste no grupo Fundo).",
                color = muted, fontSize = 11.sp)
            CompactToggle("Botões, progresso e tempo", c.playerControls) { set(c.copy(playerControls = it)) }
            CompactToggle("Abrir e fechar animado", c.playerIntro) { set(c.copy(playerIntro = it)) }
            if (c.playerStyle == CoverPlayerStyle.PREVIEW) {
                CompactToggle("Barras da música", c.playerBars) { set(c.copy(playerBars = it)) }
                if (!c.playerBars) Text("Sem as barras, fica só o quadro enchendo com o progresso.",
                    color = muted, fontSize = 11.sp)
            }
            CompactLevel("Tamanho", c.playerSize, -.5f..1f,
                display = "${(CoverPlayerMath.sizeFactor(c.playerSize) * 100).toInt()}%", default = d.playerSize) {
                set(c.copy(playerSize = it))
            }
            CompactLevel("Altura na tela", c.playerY, -1f..1f, default = d.playerY,
                display = when {
                    c.playerY > .02f -> "↑ ${(c.playerY * 100).toInt()}%"
                    c.playerY < -.02f -> "↓ ${(-c.playerY * 100).toInt()}%"
                    else -> "Centro"
                }) { set(c.copy(playerY = it)) }
            CompactLevel("Movimento das ondas", c.playerMotion, 0f..1f, default = d.playerMotion) {
                set(c.copy(playerMotion = it))
            }
            if (c.playerStyle == CoverPlayerStyle.GLASS) {
                CompactLevel("Glitch no kick", c.playerGlitch, 0f..1f, default = d.playerGlitch) {
                    set(c.copy(playerGlitch = it))
                }
            }
            HexSetting("Cor de destaque (#RRGGBB)", c.playerAccentHex) { set(c.copy(playerAccentHex = it)) }
        }
    }
}

/** "0:08" style time for the subscribe button sliders. */
private fun formatSubTime(sec: Float): String {
    val t = sec.coerceAtLeast(0f).toInt()
    return "%d:%02d".format(t / 60, t % 60)
}
