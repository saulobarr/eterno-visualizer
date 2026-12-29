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
 * Paredão de Som controls (1.65.0, etapa 1/MVP). One holder parameter and a
 * small body, per the VerifyError lesson: no giant composables, no dozens of
 * parameters. Every control writes [ParedaoControls] (or the song title /
 * artist) and is consumed by the same renderer in preview and MP4.
 */
internal class ParedaoPanelArgs(
    val settings: VisualizerSettings,
    val onSettingsChange: (VisualizerSettings) -> Unit,
    val onPickCover: () -> Unit
)

@Composable
internal fun ParedaoStudioControls(args: ParedaoPanelArgs) {
    val settings = args.settings
    val values = settings.paredao.sanitized()
    fun update(next: ParedaoControls) =
        args.onSettingsChange(settings.copy(paredao = next.sanitized()))
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("SÉRIE DE COR", color = EternoColors.Text,
            fontWeight = FontWeight.Bold, fontSize = 12.sp)
        ParedaoSeries.values().toList().chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { series ->
                    EternoChip(series.label, values.series == series,
                        { update(values.copy(series = series)) })
                }
            }
        }
        Text(values.series.subtitle + ".", color = EternoColors.Muted, fontSize = 11.sp)
        Text("CENTRO DO PAREDÃO", color = EternoColors.Text,
            fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ParedaoCenterMode.values().forEach { mode ->
                EternoChip(mode.label, values.centerMode == mode,
                    { update(values.copy(centerMode = mode)) })
            }
        }
        Text(values.centerMode.subtitle + ".", color = EternoColors.Muted, fontSize = 11.sp)
        if (values.centerMode != ParedaoCenterMode.SS) {
            Button(onClick = args.onPickCover) { Text("Escolher a capa") }
            Text("Sem capa escolhida, entra a capa embutida na música.",
                color = EternoColors.Muted, fontSize = 11.sp)
        }
        ParedaoLevel("Empurrão do grave", values.conePush, 0f..2f) {
            update(values.copy(conePush = it))
        }
        ParedaoLevel("Luz de baile (LEDs e feixes)", values.ledIntensity, 0f..2f) {
            update(values.copy(ledIntensity = it))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Abrir no drop", color = EternoColors.Text, fontSize = 12.sp)
                Text("As duas metades do paredão deslizam e soltam a onda de luz.",
                    color = EternoColors.Muted, fontSize = 11.sp)
            }
            Switch(checked = values.dropOpen,
                onCheckedChange = { update(values.copy(dropOpen = it)) })
        }
        if (values.dropOpen) {
            ParedaoLevel("Força da abertura", values.dropOpenStrength, 0f..1.5f) {
                update(values.copy(dropOpenStrength = it))
            }
        }
        Text("COREOGRAFIA E ATMOSFERA", color = EternoColors.Text,
            fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text("O paredão dança por trecho da música: intro calma, build " +
            "apertando, drop abrindo e break respirando. Em 0%, volta ao " +
            "visual da primeira versão.",
            color = EternoColors.Muted, fontSize = 11.sp)
        ParedaoLevel("Coreografia por trecho", values.choreography, 0f..1.5f) {
            update(values.copy(choreography = it))
        }
        ParedaoLevel("Câmera (zoom e balanço)", values.camera, 0f..1.5f) {
            update(values.copy(camera = it))
        }
        ParedaoLevel("Fumaça", values.smoke, 0f..2f) {
            update(values.copy(smoke = it))
        }
        ParedaoLevel("Brasas subindo", values.embers, 0f..2f) {
            update(values.copy(embers = it))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Qualidade máxima na exportação", color = EternoColors.Text,
                    fontSize = 12.sp)
                Text("Desenha maior e reduz (SSAA 1,5×) para bordas limpas. " +
                    "Só na exportação com qualidade Máximo; pode demorar " +
                    "minutos e esquentar o celular. A prévia continua leve.",
                    color = EternoColors.Muted, fontSize = 11.sp)
            }
            Switch(checked = values.maxQualitySsaa,
                onCheckedChange = { update(values.copy(maxQualitySsaa = it)) })
        }
        OutlinedTextField(
            value = settings.songTitle,
            onValueChange = { args.onSettingsChange(settings.copy(songTitle = it.take(40))) },
            label = { Text("Nome da música") }, singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = settings.songArtist,
            onValueChange = { args.onSettingsChange(settings.copy(songArtist = it.take(40))) },
            label = { Text("Artista") }, singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text("Título e artista ficam embaixo do paredão, iguais na prévia e no MP4. " +
            "Sem flash forte: o drop é luz da série e movimento.",
            color = EternoColors.Muted, fontSize = 11.sp)
    }
}

@Composable
private fun ParedaoLevel(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    update: (Float) -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = EternoColors.Text, fontSize = 12.sp)
        Text("${(value * 100f).roundToInt()}%", color = EternoColors.Muted, fontSize = 11.sp)
    }
    Slider(value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = update, valueRange = range, modifier = Modifier.fillMaxWidth())
}
