
package com.eterno.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import kotlin.math.sin

@Composable
fun AudioVisualizer(
    modifier: Modifier = Modifier
) {
    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            phase += 0.12f
            delay(33)
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val barCount = 48
        val spacing = size.width / barCount
        val barWidth = spacing * 0.55f

        for (i in 0 until barCount) {
            val wave = sin(i * 0.35f + phase)
            val amplitude = (wave + 1f) / 2f
            val barHeight = size.height * (0.12f + amplitude * 0.65f)

            val x = i * spacing + spacing / 2f

            drawLine(
                color = Color(0xFF9B6DFF),
                start = Offset(x, (size.height - barHeight) / 2f),
                end = Offset(x, (size.height + barHeight) / 2f),
                strokeWidth = barWidth
            )
        }
    }
}
