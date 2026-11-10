
package com.eterno.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap

@Composable
fun AudioVisualizer(
    modifier: Modifier = Modifier,
    levels: List<Float> = emptyList()
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val barCount = 64
        val spacing = size.width / barCount
        val barWidth = spacing * 0.68f
        val centerY = size.height / 2f

        for (i in 0 until barCount) {
            val level = levels.getOrNull(i)
                ?.coerceIn(0f, 1f) ?: 0.05f

            val barHeight = size.height *
                (0.04f + level * 0.88f)

            val x = i * spacing + spacing / 2f

            drawLine(
                color = Color(0xFF9B6DFF),
                start = Offset(
                    x,
                    centerY - barHeight / 2f
                ),
                end = Offset(
                    x,
                    centerY + barHeight / 2f
                ),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )
        }
    }
}
