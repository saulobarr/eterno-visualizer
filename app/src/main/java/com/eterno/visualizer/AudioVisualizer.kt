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

@Composable
fun AudioVisualizer(
    modifier: Modifier = Modifier,
    levels: List<Float> = emptyList(),
    settings: VisualizerSettings = VisualizerSettings()
) {
    val count = settings.barCount.coerceIn(16, 96)
    val animated = FloatArray(count)
    for (i in 0 until count) {
        // Agrupa as 64 bandas originais quando ha menos barras.
        val from = i * 64 / count
        val to = ((i + 1) * 64 / count).coerceAtLeast(from + 1)
        var peak = 0f
        for (j in from until to.coerceAtMost(64)) {
            peak = maxOf(peak, levels.getOrNull(j) ?: 0f)
        }
        // Para mais de 64 barras, reutiliza bandas vizinhas.
        if (from >= 64) peak = levels.lastOrNull() ?: 0f
        val target = (peak * settings.sensitivity).coerceIn(0f, 1f)
        val value by animateFloatAsState(
            targetValue = target,
            animationSpec = tween(durationMillis = 110),
            label = "spectrum_$i"
        )
        animated[i] = value
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val step = size.width / count
        val barWidth = step * 0.60f
        val mid = size.height * 0.50f
        val maxHalfHeight = size.height * 0.43f
        val palette = settings.palette

        drawLine(
            color = palette.middle.copy(alpha = 0.13f),
            start = Offset(0f, mid),
            end = Offset(size.width, mid),
            strokeWidth = 1f
        )

        for (i in 0 until count) {
            val value = animated[i]
            val halfHeight = (0.012f + value * value * 0.988f) * maxHalfHeight
            val x = (i + 0.5f) * step
            val top = mid - halfHeight
            val bottom = mid + halfHeight
            val brush = Brush.verticalGradient(
                colors = listOf(palette.top, palette.middle, palette.bottom.copy(alpha = 0.85f)),
                startY = top,
                endY = bottom
            )
            drawLine(
                color = palette.middle.copy(alpha = 0.14f),
                start = Offset(x, top),
                end = Offset(x, bottom),
                strokeWidth = barWidth * 2.1f,
                cap = StrokeCap.Round
            )
            drawLine(
                brush = brush,
                start = Offset(x, top),
                end = Offset(x, bottom),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )
            if (value > 0.18f) {
                drawCircle(
                    color = palette.top.copy(alpha = 0.55f),
                    radius = barWidth * 0.32f,
                    center = Offset(x, top)
                )
            }
        }
    }
}
