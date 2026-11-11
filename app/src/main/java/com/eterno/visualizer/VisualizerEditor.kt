package com.eterno.visualizer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val StudioBackground = Color(0xFF0B0B11)
private val StudioCard = Color(0xFF181821)
private val StudioAccent = Color(0xFF9B6DFF)

@Composable
fun VisualizerEditor(
    levels: List<Float>,
    settings: VisualizerSettings,
    musicName: String,
    onSettingsChange: (VisualizerSettings) -> Unit,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    Column(modifier = Modifier.fillMaxSize().background(StudioBackground).padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = onBack) { Text("← Player", color = StudioAccent) }
            Text("ETERNO STUDIO", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("3.0", color = StudioAccent, fontSize = 12.sp)
        }
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(0.92f), contentAlignment = Alignment.Center) {
            val previewSize = maxWidth.coerceAtMost(maxHeight)
            Box(
                modifier = Modifier.size(previewSize).background(StudioCard, RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                AudioVisualizer(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    levels = levels,
                    settings = settings
                )
            }
        }
        Text(
            musicName,
            color = Color(0xFFAAAAB8),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 12.sp,
            modifier = Modifier.padding(vertical = 10.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            listOf("Espectro", "Aparência", "Projeto").forEachIndexed { index, label ->
                if (selectedTab == index) {
                    Button(onClick = { selectedTab = index }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) {
                        Text(label, fontSize = 12.sp)
                    }
                } else {
                    OutlinedButton(onClick = { selectedTab = index }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) {
                        Text(label, fontSize = 12.sp)
                    }
                }
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 16.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    Text("Formato", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    SpectrumStyle.values().forEach { style ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = settings.style == style,
                                onClick = { onSettingsChange(settings.copy(style = style)) },
                                colors = RadioButtonDefaults.colors(selectedColor = StudioAccent)
                            )
                            Text(style.label, color = Color.White)
                        }
                    }
                    StudioSlider("Barras", settings.barCount.toFloat(), 16f..96f, "${settings.barCount}") {
                        onSettingsChange(settings.copy(barCount = it.roundToInt()))
                    }
                    StudioSlider("Sensibilidade", settings.sensitivity, 0.25f..2f, "${(settings.sensitivity * 100).roundToInt()}%") {
                        onSettingsChange(settings.copy(sensitivity = it))
                    }
                    StudioSlider("Reação aos graves", settings.bassStrength, 0f..1f, "${(settings.bassStrength * 100).roundToInt()}%") {
                        onSettingsChange(settings.copy(bassStrength = it))
                    }
                    if (settings.style != SpectrumStyle.LINEAR) {
                        StudioSlider("Raio", settings.radius, 0.22f..0.70f, "${(settings.radius * 100).roundToInt()}%") {
                            onSettingsChange(settings.copy(radius = it))
                        }
                    }
                }
                1 -> {
                    Text("Paleta de cores", color = Color.White, fontWeight = FontWeight.SemiBold)
                    SpectrumPalette.values().forEach { palette ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = settings.palette == palette,
                                onClick = { onSettingsChange(settings.copy(palette = palette)) },
                                colors = RadioButtonDefaults.colors(selectedColor = StudioAccent)
                            )
                            Text(palette.label, color = Color.White)
                        }
                    }
                    StudioSlider("Intensidade do brilho", settings.glowStrength, 0f..1f, "${(settings.glowStrength * 100).roundToInt()}%") {
                        onSettingsChange(settings.copy(glowStrength = it))
                    }
                    StudioSlider("Espessura das barras", settings.thickness, 0.2f..1f, "${(settings.thickness * 100).roundToInt()}%") {
                        onSettingsChange(settings.copy(thickness = it))
                    }
                }
                else -> {
                    Text("Projeto atual", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text("As alterações aparecem no player imediatamente. Nesta versão ainda não há salvamento permanente nem exportação de vídeo.", color = Color(0xFFAAAAB8), fontSize = 13.sp)
                    Spacer(Modifier.height(18.dp))
                    OutlinedButton(onClick = { onSettingsChange(VisualizerSettings()) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Restaurar padrão", color = StudioAccent)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onChange: (Float) -> Unit
) {
    Spacer(Modifier.height(10.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color.White, fontWeight = FontWeight.SemiBold)
        Text(valueLabel, color = StudioAccent)
    }
    Slider(
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = onChange,
        valueRange = range,
        colors = SliderDefaults.colors(thumbColor = StudioAccent, activeTrackColor = StudioAccent)
    )
}
