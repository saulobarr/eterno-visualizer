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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap

/**
 * Eterno Spectrum Pro - visualizador linear com reflexo e brilho.
 * Recebe 64 bandas normalizadas (0f..1f) do AudioAnalyzer.
 * Nao captura audio nem depende de permissoes adicionais.
 */
@Composable
fun AudioVisualizer(
    modifier: Modifier = Modifier,
    levels: List<Float> = emptyList()
) {
    val animatedLevels = FloatArray(64)
    for (i in 0 until 64) {
        val target = (levels.getOrNull(i) ?: 0f).coerceIn(0f, 1f)
        val animated by animateFloatAsState(
            targetValue = target,
            animationSpec = tween(durationMillis = 110),
            label = "spectrum_$i"
        )
        animatedLevels[i] = animated
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val count = 64
        val step = size.width / count
        val barWidth = step * 0.60f
        val mid = size.height * 0.50f
        val maxHalfHeight = size.height * 0.43f
        val purple = Color(0xFF9B6DFF)
        val lavender = Color(0xFFC7A9FF)
        val cyan = Color(0xFF75D6FF)

        // Uma linha discreta deixa o espectro legivel durante o silencio.
        drawLine(
            color = purple.copy(alpha = 0.13f),
            start = Offset(0f, mid),
            end = Offset(size.width, mid),
            strokeWidth = 1f
        )

        for (i in 0 until count) {
            val value = animatedLevels[i]
            val halfHeight = (0.012f + value * value * 0.988f) * maxHalfHeight
            val x = (i + 0.5f) * step
            val top = mid - halfHeight
            val bottom = mid + halfHeight
            val mainBrush = Brush.verticalGradient(
                colors = listOf(lavender, purple, cyan.copy(alpha = 0.85f)),
                startY = top,
                endY = bottom
            )

            // Halo sutil, sem processamento pesado de blur.
            drawLine(
                color = purple.copy(alpha = 0.14f),
                start = Offset(x, top),
                end = Offset(x, bottom),
                strokeWidth = barWidth * 2.1f,
                cap = StrokeCap.Round
            )

            drawLine(
                brush = mainBrush,
                start = Offset(x, top),
                end = Offset(x, bottom),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )

            // Ponto de destaque nas extremidades, proporcional a intensidade.
            if (value > 0.18f) {
                drawCircle(
                    color = lavender.copy(alpha = 0.55f),
                    radius = barWidth * 0.32f,
                    center = Offset(x, top)
                )
            }
        }
    }
}
