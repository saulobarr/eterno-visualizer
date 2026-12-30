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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.components.EternoChip
import com.eterno.visualizer.ui.theme.EternoColors
import kotlin.math.roundToInt

/**
 * Spectrum Circular controls (1.70.0). One holder parameter and a small
 * body, per the VerifyError lesson. Every control writes
 * [SpectrumRingControls] (or the song title/artist) and is consumed by the
 * same renderer in preview and MP4 — nothing inert on screen.
 */
internal class SpectrumRingPanelArgs(
    val settings: VisualizerSettings,
    val onSettingsChange: (VisualizerSettings) -> Unit,
    val onPickCover: () -> Unit,
    val onPickLogo: () -> Unit = {}
)

@Composable
internal fun SpectrumRingStudioControls(args: SpectrumRingPanelArgs) {
    val settings = args.settings
    val values = settings.spectrumRing.sanitized()
    fun update(next: SpectrumRingControls) =
        args.onSettingsChange(settings.copy(spectrumRing = next.sanitized()))
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("COR DAS BARRAS", color = EternoColors.Text,
            fontWeight = FontWeight.Bold, fontSize = 12.sp)
        SpectrumRingSeries.values().toList().chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { s ->
                    EternoChip(s.label, values.series == s, { update(values.copy(series = s)) })
                }
            }
        }
        Text(values.series.subtitle + ".", color = EternoColors.Muted, fontSize = 11.sp)
        if (values.series == SpectrumRingSeries.CUSTOM) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(value = values.customPrimaryHex,
                    onValueChange = { update(values.copy(customPrimaryHex = it.take(7))) },
                    label = { Text("Cor 1 (#HEX)") }, singleLine = true,
                    modifier = Modifier.weight(1f))
                OutlinedTextField(value = values.customSupportHex,
                    onValueChange = { update(values.copy(customSupportHex = it.take(7))) },
                    label = { Text("Cor 2 (#HEX)") }, singleLine = true,
                    modifier = Modifier.weight(1f))
            }
        }
        Text("CENTRO DO CÍRCULO", color = EternoColors.Text,
            fontWeight = FontWeight.Bold, fontSize = 12.sp)
        SpectrumRingCenter.values().toList().chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { m ->
                    EternoChip(m.label, values.centerMode == m,
                        { update(values.copy(centerMode = m)) })
                }
            }
        }
        Text(values.centerMode.subtitle + ".", color = EternoColors.Muted, fontSize = 11.sp)
        if (values.centerMode == SpectrumRingCenter.CAPA) {
            Button(onClick = args.onPickCover) { Text("Escolher a capa") }
            Text("Sem capa escolhida, entra a capa embutida na música.",
                color = EternoColors.Muted, fontSize = 11.sp)
        } else if (values.centerMode == SpectrumRingCenter.LOGO) {
            Button(onClick = args.onPickLogo) { Text("Escolher logo PNG") }
            Text("Sem logo escolhido, aparece o nome no centro.",
                color = EternoColors.Muted, fontSize = 11.sp)
        }
        SpectrumRingCount("Quantidade de barras", values.barCount) {
            update(values.copy(barCount = it))
        }
        SpectrumRingLevel("Espessura das barras", values.barThickness, 0.15f..0.85f) {
            update(values.copy(barThickness = it))
        }
        SpectrumRingLevel("Comprimento das barras", values.barLength, 0.4f..1.8f) {
            update(values.copy(barLength = it))
        }
        SpectrumRingLevel("Tamanho do círculo", values.circleSize, 0.55f..1.45f) {
            update(values.copy(circleSize = it))
        }
        SpectrumRingLevel("Brilho (glow)", values.glow, 0f..1.6f) {
            update(values.copy(glow = it))
        }
        SpectrumRingLevel("Partículas", values.particles, 0f..1.6f) {
            update(values.copy(particles = it))
        }
        SpectrumRingLevel("Soco do grave", values.bassPunch, 0f..1.8f) {
            update(values.copy(bassPunch = it))
        }
        SpectrumRingSwitch("Espelhar esquerda e direita",
            "Os graves se encontram no topo, como no AveePlayer. Desligado, as barras dão a volta inteira.",
            values.mirrored) { update(values.copy(mirrored = it)) }
        SpectrumRingSwitch("Pontinhos de pico",
            "Uma marquinha acima de cada barra segura o golpe por um instante.",
            values.peakDots) { update(values.copy(peakDots = it)) }
        SpectrumRingSwitch("Mostrar título embaixo",
            "Nome da música e artista embaixo do círculo.",
            values.showTitle) { update(values.copy(showTitle = it)) }
        if (values.showTitle) {
            OutlinedTextField(value = settings.songTitle,
                onValueChange = { args.onSettingsChange(settings.copy(songTitle = it.take(40))) },
                label = { Text("Nome da música") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = settings.songArtist,
                onValueChange = { args.onSettingsChange(settings.copy(songArtist = it.take(40))) },
                label = { Text("Artista") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
        }
        Text("Um sistema de barras só, limpo, igual na prévia e no MP4. Sem flash forte: o grave é soco e brilho controlado.",
            color = EternoColors.Muted, fontSize = 11.sp)
    }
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
        valueRange = 32f..128f, steps = 23, modifier = Modifier.fillMaxWidth())
}
