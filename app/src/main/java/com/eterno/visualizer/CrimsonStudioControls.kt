package com.eterno.visualizer

import androidx.compose.foundation.layout.Arrangement
import com.eterno.visualizer.ui.theme.EternoColors
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val CrimsonText = EternoColors.Text
private val CrimsonDim = EternoColors.Muted

/** An actual per-component inspector. No dummy sliders: each emits a stored setting
 * consumed by the same GL shader in the preview AND the offline export.
 */
@Composable
internal fun CrimsonStudioControls(
    values: CrimsonControls,
    advanced: Boolean,
    onChange: (CrimsonControls) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("COMPONENTES DA CENA",
            color = Color(0xFFFF8499), fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text("Elementos independentes alimentados pelo mesmo áudio PCM.",
            color = CrimsonDim, fontSize = 11.sp)
        CrimsonLevel("Anel central", values.ringLevel, 0f..1.6f) {
            onChange(values.copy(ringLevel = it))
        }
        CrimsonLevel("Espectros externos", values.outerBarsLevel, 0f..2f) {
            onChange(values.copy(outerBarsLevel = it))
        }
        CrimsonLevel("Ondas fluidas", values.ribbonLevel, 0f..2f) {
            onChange(values.copy(ribbonLevel = it))
        }
        if (advanced) {
            HorizontalDivider(color = EternoColors.Border)
            CrimsonLevel("Largura das barras", values.outerBarsWidth, .4f..2f) {
                onChange(values.copy(outerBarsWidth = it))
            }
            CrimsonLevel("Partículas e rastros", values.particleLevel, 0f..2f) {
                onChange(values.copy(particleLevel = it))
            }
            CrimsonLevel("Fundo e profundidade", values.atmosphereLevel, 0f..2f) {
                onChange(values.copy(atmosphereLevel = it))
            }
            CrimsonLevel("Eco após o kick", values.kickRippleLevel, 0f..2f) {
                onChange(values.copy(kickRippleLevel = it))
            }
            CrimsonLevel("Tamanho do logo", values.logoScale, .4f..1.7f) {
                onChange(values.copy(logoScale = it))
            }
            Text("Os controles de cor estão em Estética; a logo e a alternância estão em Projeto.",
                color = CrimsonDim, fontSize = 11.sp)
        }
    }
}

@Composable
private fun CrimsonLevel(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    update: (Float) -> Unit
) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = CrimsonText, fontSize = 12.sp)
        Text("${(value * 100f).roundToInt()}%",
            color = CrimsonDim, fontSize = 11.sp)
    }
    Slider(
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = update,
        valueRange = range,
        modifier = Modifier.fillMaxWidth()
    )
}
