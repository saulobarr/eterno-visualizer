package com.eterno.visualizer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBackground)
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        TextButton(onClick = onBack) {
            Text("← Voltar ao player", color = StudioAccent)
        }
        Spacer(Modifier.height(12.dp))
        Text("ETERNO STUDIO", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("Personalize seu espectro em tempo real", color = Color(0xFFAAAAB8), fontSize = 13.sp)
        Spacer(Modifier.height(20.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(StudioCard, RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center
        ) {
            AudioVisualizer(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                levels = levels,
                settings = settings
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            musicName,
            color = Color(0xFFAAAAB8),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(24.dp))

        Text("Quantidade de barras: ${settings.barCount}", color = Color.White, fontWeight = FontWeight.SemiBold)
        Slider(
            value = settings.barCount.toFloat(),
            onValueChange = { onSettingsChange(settings.copy(barCount = it.roundToInt())) },
            valueRange = 16f..96f,
            steps = 79,
            colors = SliderDefaults.colors(thumbColor = StudioAccent, activeTrackColor = StudioAccent)
        )

        Spacer(Modifier.height(12.dp))
        Text("Sensibilidade: ${(settings.sensitivity * 100).roundToInt()}%", color = Color.White, fontWeight = FontWeight.SemiBold)
        Slider(
            value = settings.sensitivity,
            onValueChange = { onSettingsChange(settings.copy(sensitivity = it)) },
            valueRange = 0.25f..2f,
            colors = SliderDefaults.colors(thumbColor = StudioAccent, activeTrackColor = StudioAccent)
        )

        Spacer(Modifier.height(12.dp))
        Text("Paleta de cores", color = Color.White, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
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

        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = { onSettingsChange(VisualizerSettings()) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Restaurar padrão", color = StudioAccent)
        }
        Spacer(Modifier.height(16.dp))
    }
}
