package com.eterno.visualizer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.components.EternoChip
import com.eterno.visualizer.ui.theme.EternoColors
import kotlin.math.roundToInt

/**
 * Spectrum Circular controls (1.70.0; deep customization 1.72.0). One
 * holder parameter and small section composables, per the VerifyError
 * lesson. Every control writes [SpectrumRingControls] (or the song
 * title/artist) and is consumed by the same renderer in preview and MP4 —
 * nothing inert on screen. Sections: one-tap presets, size, bars (with
 * the fill that closes them into a solid ring), colour, behaviour, centre
 * and background, title.
 */
internal class SpectrumRingPanelArgs(
    val settings: VisualizerSettings,
    val onSettingsChange: (VisualizerSettings) -> Unit,
    val onPickCover: () -> Unit,
    val onPickLogo: () -> Unit = {}
)

/** Shared section state: current values plus the two writers. */
private class RingSection(
    val args: SpectrumRingPanelArgs,
    val values: SpectrumRingControls
) {
    fun update(next: SpectrumRingControls) = args.onSettingsChange(
        args.settings.copy(spectrumRing = next.sanitized()))
}

@Composable
internal fun SpectrumRingStudioControls(args: SpectrumRingPanelArgs) {
    val section = RingSection(args, args.settings.spectrumRing.sanitized())
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        RingPresetsSection(section)
        RingSizeSection(section)
        RingBarsSection(section)
        RingColorSection(section)
        RingBehaviourSection(section)
        RingCenterSection(section)
        RingTitleSection(section)
        Text("Um sistema de barras só, limpo, igual na prévia e no MP4. Sem flash forte: o grave é soco e brilho controlado.",
            color = EternoColors.Muted, fontSize = 11.sp)
    }
}

@Composable
private fun RingSectionTitle(title: String) {
    Text(title, color = EternoColors.Text,
        fontWeight = FontWeight.Bold, fontSize = 12.sp)
}

@Composable
private fun RingPresetsSection(s: RingSection) {
    RingSectionTitle("VISUAL PRONTO (UM TOQUE)")
    SpectrumRingPreset.values().toList().chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { preset ->
                EternoChip(preset.label, false,
                    { s.update(preset.applyTo(s.values)) })
            }
        }
    }
    Text("Avee Clássico, Anel Sólido, Neon Marca e Saulo Songs montam o visual num toque, sem mexer no tamanho nem na posição que você ajustou. Depois é só afinar nos controles abaixo.",
        color = EternoColors.Muted, fontSize = 11.sp)
}

@Composable
private fun RingSizeSection(s: RingSection) {
    val v = s.values
    RingSectionTitle("TAMANHO")
    SpectrumRingLevel("Tamanho do círculo", v.size.templateScale, 0.4f..1.5f) {
        s.update(v.copy(size = v.size.copy(templateScale = it)))
    }
    SpectrumRingLevel("Tamanho do anel das barras", v.circleSize, 0.4f..1.6f) {
        s.update(v.copy(circleSize = it))
    }
    SpectrumRingLevel("Tamanho do disco central", v.size.centerScale, 0.4f..1.7f) {
        s.update(v.copy(size = v.size.copy(centerScale = it)))
    }
    SpectrumRingLevel("Posição vertical", v.size.centerOffsetY, -0.35f..0.35f) {
        s.update(v.copy(size = v.size.copy(centerOffsetY = it)))
    }
    SpectrumRingLevel("Comprimento das barras", v.barLength, 0.4f..1.8f) {
        s.update(v.copy(barLength = it))
    }
}

@Composable
private fun RingBarsSection(s: RingSection) {
    val v = s.values
    RingSectionTitle("BARRAS")
    SpectrumRingCount("Quantidade de barras", v.barCount) {
        s.update(v.copy(barCount = it))
    }
    SpectrumRingLevel("Preenchimento das barras", v.bars.fill, 0f..1f) {
        s.update(v.copy(bars = v.bars.copy(fill = it)))
    }
    Text("Em 100% as barras se juntam e viram um anel sólido, sem buracos. Com mais barras, o anel fica ainda mais fechado e liso.",
        color = EternoColors.Muted, fontSize = 11.sp)
    SpectrumRingLevel("Espessura das barras", v.barThickness, 0.10f..1f) {
        s.update(v.copy(barThickness = it))
    }
    SpectrumRingLevel("Altura mínima das barras", v.bars.minHeight, 0f..1f) {
        s.update(v.copy(bars = v.bars.copy(minHeight = it)))
    }
    SpectrumRingSwitch("Pontas arredondadas",
        "Desligado, as pontas ficam retas, como um anel cortado.",
        v.bars.roundTips) { s.update(v.copy(bars = v.bars.copy(roundTips = it))) }
    Text("Direção das barras", color = EternoColors.Text, fontSize = 12.sp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SpectrumRingDirection.values().forEach { d ->
            EternoChip(d.label, v.bars.direction == d,
                { s.update(v.copy(bars = v.bars.copy(direction = d))) })
        }
    }
    Text(v.bars.direction.subtitle + ".", color = EternoColors.Muted, fontSize = 11.sp)
    SpectrumRingSwitch("Espelhar esquerda e direita",
        "Os graves se encontram no topo, como no AveePlayer. Desligado, as barras dão a volta inteira.",
        v.mirrored) { s.update(v.copy(mirrored = it)) }
    SpectrumRingSwitch("Pontinhos de pico",
        "Uma marquinha acima de cada barra segura o golpe por um instante.",
        v.peakDots) { s.update(v.copy(peakDots = it)) }
}

@Composable
private fun RingColorSection(s: RingSection) {
    val v = s.values
    RingSectionTitle("COR DAS BARRAS")
    SpectrumRingSeries.values().toList().chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { series ->
                EternoChip(series.label, v.series == series,
                    { s.update(v.copy(series = series)) })
            }
        }
    }
    Text(v.series.subtitle + ".", color = EternoColors.Muted, fontSize = 11.sp)
    if (v.series == SpectrumRingSeries.CUSTOM) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RingHexField("Cor das barras (#HEX)", v.customPrimaryHex,
                Modifier.weight(1f)) { s.update(v.copy(customPrimaryHex = it)) }
            RingHexField("Cor de apoio (#HEX)", v.customSupportHex,
                Modifier.weight(1f)) { s.update(v.copy(customSupportHex = it)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RingHexField("Cor da ponta (#HEX)", v.colors.customTipHex,
                Modifier.weight(1f)) {
                s.update(v.copy(colors = v.colors.copy(customTipHex = it)))
            }
            RingHexField("Cor do brilho (#HEX)", v.colors.customGlowHex,
                Modifier.weight(1f)) {
                s.update(v.copy(colors = v.colors.copy(customGlowHex = it)))
            }
        }
    }
    SpectrumRingLevel("Gradiente ao redor do círculo",
        v.colors.gradientAmount, 0f..1f) {
        s.update(v.copy(colors = v.colors.copy(gradientAmount = it)))
    }
    RingHexField("Segunda cor do gradiente (#HEX)", v.colors.gradientHex,
        Modifier.fillMaxWidth()) {
        s.update(v.copy(colors = v.colors.copy(gradientHex = it)))
    }
    SpectrumRingLevel("Opacidade das barras", v.bars.opacity, 0.1f..1f) {
        s.update(v.copy(bars = v.bars.copy(opacity = it)))
    }
    SpectrumRingLevel("Brilho (glow)", v.glow, 0f..1.6f) {
        s.update(v.copy(glow = it))
    }
    SpectrumRingLevel("Opacidade do brilho", v.bars.glowOpacity, 0f..1f) {
        s.update(v.copy(bars = v.bars.copy(glowOpacity = it)))
    }
}

@Composable
private fun RingBehaviourSection(s: RingSection) {
    val v = s.values
    RingSectionTitle("COMPORTAMENTO")
    SpectrumRingLevel("Sensibilidade à música", v.bars.sensitivity, 0.3f..2.2f) {
        s.update(v.copy(bars = v.bars.copy(sensitivity = it)))
    }
    SpectrumRingLevel("Ataque (subida das barras)", v.bars.attack, 0f..1f) {
        s.update(v.copy(bars = v.bars.copy(attack = it)))
    }
    SpectrumRingLevel("Queda suave (descida das barras)", v.bars.fall, 0f..1f) {
        s.update(v.copy(bars = v.bars.copy(fall = it)))
    }
    SpectrumRingLevel("Soco do grave", v.bassPunch, 0f..1.8f) {
        s.update(v.copy(bassPunch = it))
    }
    SpectrumRingSwitch("Girar o anel devagar",
        "O anel de barras gira sem parar, no ritmo do tempo da música.",
        v.motion.rotate) {
        s.update(v.copy(motion = v.motion.copy(rotate = it)))
    }
    if (v.motion.rotate) {
        SpectrumRingLevel("Velocidade do giro", v.motion.rotationSpeed, -1f..1f) {
            s.update(v.copy(motion = v.motion.copy(rotationSpeed = it)))
        }
    }
}

@Composable
private fun RingCenterSection(s: RingSection) {
    val v = s.values
    RingSectionTitle("CENTRO E FUNDO")
    SpectrumRingCenter.values().toList().chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { mode ->
                EternoChip(mode.label, v.centerMode == mode,
                    { s.update(v.copy(centerMode = mode)) })
            }
        }
    }
    Text(v.centerMode.subtitle + ".", color = EternoColors.Muted, fontSize = 11.sp)
    if (v.centerMode == SpectrumRingCenter.CAPA) {
        Button(onClick = s.args.onPickCover) { Text("Escolher a capa") }
        Text("Sem capa escolhida, entra a capa embutida na música.",
            color = EternoColors.Muted, fontSize = 11.sp)
    } else if (v.centerMode == SpectrumRingCenter.LOGO) {
        Button(onClick = s.args.onPickLogo) { Text("Escolher logo PNG") }
        Text("Sem logo escolhido, aparece o nome no centro.",
            color = EternoColors.Muted, fontSize = 11.sp)
    }
    if (v.centerMode != SpectrumRingCenter.NENHUM) {
        SpectrumRingLevel("Opacidade do centro", v.stage.centerOpacity, 0.15f..1f) {
            s.update(v.copy(stage = v.stage.copy(centerOpacity = it)))
        }
    }
    Text("Fundo", color = EternoColors.Text, fontSize = 12.sp)
    SpectrumRingBackground.values().toList().chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { bg ->
                EternoChip(bg.label, v.stage.background == bg,
                    { s.update(v.copy(stage = v.stage.copy(background = bg))) })
            }
        }
    }
    Text(v.stage.background.subtitle + ".", color = EternoColors.Muted, fontSize = 11.sp)
    if (v.stage.background == SpectrumRingBackground.CAPA_DESFOCADA &&
        v.centerMode != SpectrumRingCenter.CAPA) {
        Button(onClick = s.args.onPickCover) { Text("Escolher a capa do fundo") }
    }
    SpectrumRingSwitch("Partículas",
        "Poeirinha subindo atrás das barras.",
        v.stage.particlesOn) {
        s.update(v.copy(stage = v.stage.copy(particlesOn = it)))
    }
    if (v.stage.particlesOn) {
        SpectrumRingLevel("Quantidade de partículas", v.particles, 0f..1.6f) {
            s.update(v.copy(particles = it))
        }
    }
}

@Composable
private fun RingTitleSection(s: RingSection) {
    val v = s.values
    val settings = s.args.settings
    RingSectionTitle("TÍTULO")
    SpectrumRingSwitch("Mostrar título embaixo",
        "Nome da música e artista embaixo do círculo.",
        v.showTitle) { s.update(v.copy(showTitle = it)) }
    if (v.showTitle) {
        SpectrumRingLevel("Tamanho do título", v.stage.titleScale, 0.6f..1.6f) {
            s.update(v.copy(stage = v.stage.copy(titleScale = it)))
        }
        OutlinedTextField(value = settings.songTitle,
            onValueChange = {
                s.args.onSettingsChange(settings.copy(songTitle = it.take(40)))
            },
            label = { Text("Nome da música") }, singleLine = true,
            modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = settings.songArtist,
            onValueChange = {
                s.args.onSettingsChange(settings.copy(songArtist = it.take(40)))
            },
            label = { Text("Artista") }, singleLine = true,
            modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun RingHexField(label: String, value: String, modifier: Modifier,
                         onChange: (String) -> Unit) {
    // Local text while typing: only a complete #RRGGBB reaches the settings,
    // so deleting a character never snaps the field back to a default.
    var text by remember(value) { mutableStateOf(value) }
    OutlinedTextField(value = text,
        onValueChange = { raw ->
            text = raw.take(7)
            StudioHex.normalize(text)?.let(onChange)
        },
        label = { Text(label) }, singleLine = true, modifier = modifier)
}

@Composable
private fun SpectrumRingSwitch(title: String, subtitle: String, checked: Boolean,
                               onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
            Text(title, color = EternoColors.Text, fontSize = 12.sp)
            Text(subtitle, color = EternoColors.Muted, fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SpectrumRingLevel(label: String, value: Float,
                              range: ClosedFloatingPointRange<Float>,
                              update: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = EternoColors.Text, fontSize = 12.sp)
        Text("${(value * 100f).roundToInt()}%", color = EternoColors.Muted, fontSize = 11.sp)
    }
    Slider(value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = update, valueRange = range, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun SpectrumRingCount(label: String, value: Int, update: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = EternoColors.Text, fontSize = 12.sp)
        Text("$value", color = EternoColors.Muted, fontSize = 11.sp)
    }
    Slider(value = value.toFloat(), onValueChange = { update(it.roundToInt()) },
        valueRange = 32f..256f, steps = 55, modifier = Modifier.fillMaxWidth())
}
