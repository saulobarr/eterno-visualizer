package com.eterno.visualizer

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun AudioVisualizer(
    modifier: Modifier = Modifier,
    levels: List<Float> = emptyList(),
    settings: VisualizerSettings = VisualizerSettings()
) {
    val count = settings.barCount.coerceIn(16, 96)
    val animated = FloatArray(count)
    for (i in 0 until count) {
        val from = i * 64 / count
        val to = ((i + 1) * 64 / count).coerceAtLeast(from + 1)
        var peak = 0f
        for (j in from until to.coerceAtMost(64)) {
            peak = maxOf(peak, levels.getOrNull(j) ?: 0f)
        }
        val target = (peak * settings.sensitivity).coerceIn(0f, 1f)
        val value by animateFloatAsState(
            targetValue = target,
            animationSpec = tween(durationMillis = 110),
            label = "spectrum_$i"
        )
        animated[i] = value
    }

    // Aproximação de energia grave a partir das primeiras bandas do analisador.
    // Não é um detector de kick independente; depende da saída do AudioAnalyzer.
    val bassTarget = (levels.take(8).let { low ->
        if (low.isEmpty()) 0f else low.sum() / low.size
    } * settings.sensitivity).coerceIn(0f, 1f)
    val bass by animateFloatAsState(
        targetValue = bassTarget,
        animationSpec = tween(durationMillis = 125),
        label = "bass_reactor"
    )
    val pulse = bass * settings.bassStrength.coerceIn(0f, 1f)
    val glow = settings.glowStrength.coerceIn(0f, 1f)

    Canvas(modifier = modifier.fillMaxSize()) {
        val palette = settings.palette
        val thickness = settings.thickness.coerceIn(0.2f, 1f)
        if (settings.style == SpectrumStyle.LINEAR) {
            val step = size.width / count
            val barWidth = step * thickness
            val mid = size.height / 2f
            val maxHalf = size.height * 0.43f
            for (i in 0 until count) {
                val level = animated[i]
                val half = (0.012f + level * level * 0.988f) * maxHalf * (1f + pulse * 0.30f)
                val x = (i + 0.5f) * step
                val top = mid - half
                val bottom = mid + half
                drawLine(
                    color = palette.middle.copy(alpha = 0.05f + glow * 0.30f),
                    start = Offset(x, top), end = Offset(x, bottom),
                    strokeWidth = barWidth * (1.4f + glow * 1.8f), cap = StrokeCap.Round
                )
                drawLine(
                    brush = Brush.verticalGradient(
                        listOf(palette.top, palette.middle, palette.bottom),
                        startY = top, endY = bottom
                    ),
                    start = Offset(x, top), end = Offset(x, bottom),
                    strokeWidth = barWidth, cap = StrokeCap.Round
                )
            }
        } else {
            val center = Offset(size.width / 2f, size.height / 2f)
            val halfSide = min(size.width, size.height) / 2f
            val ringRadius = halfSide * settings.radius.coerceIn(0.22f, 0.7f) * (1f + pulse * 0.075f)
            val maxLength = (halfSide - ringRadius - 8f).coerceAtLeast(0f)
            val circumferenceStep = (2f * PI.toFloat() * ringRadius) / count
            val barWidth = (circumferenceStep * thickness).coerceAtLeast(1f)
            for (i in 0 until count) {
                val angle = (2.0 * PI * i / count - PI / 2).toFloat()
                val dx = cos(angle)
                val dy = sin(angle)
                val level = animated[i]
                val length = when (settings.style) {
                    SpectrumStyle.RING -> (4f + level * maxLength * 0.30f).coerceAtMost(maxLength)
                    else -> (4f + level * level * maxLength * 0.95f).coerceAtMost(maxLength)
                }
                val start = Offset(center.x + dx * ringRadius, center.y + dy * ringRadius)
                val reactiveLength = (length * (1f + pulse * 0.35f)).coerceAtMost(maxLength)
                val end = Offset(center.x + dx * (ringRadius + reactiveLength), center.y + dy * (ringRadius + reactiveLength))
                drawLine(
                    color = palette.middle.copy(alpha = 0.05f + glow * 0.30f),
                    start = start, end = end,
                    strokeWidth = barWidth * (1.4f + glow * 1.8f), cap = StrokeCap.Round
                )
                drawLine(
                    brush = Brush.linearGradient(listOf(palette.top, palette.middle, palette.bottom), start, end),
                    start = start, end = end,
                    strokeWidth = barWidth, cap = StrokeCap.Round
                )
            }
        }
    }
}
