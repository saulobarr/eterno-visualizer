package com.eterno.visualizer

import androidx.compose.ui.graphics.Color

data class VisualizerSettings(
    val barCount: Int = 64,
    val sensitivity: Float = 1f,
    val palette: SpectrumPalette = SpectrumPalette.ETERNAL,
    val style: SpectrumStyle = SpectrumStyle.LINEAR,
    val radius: Float = 0.48f,
    val thickness: Float = 0.60f,
    val bassStrength: Float = 0.45f,
    val glowStrength: Float = 0.40f
)

enum class SpectrumStyle(val label: String) {
    LINEAR("Linear"), CIRCULAR("Circular"), RING("Anel")
}

enum class SpectrumPalette(val label: String, val top: Color, val middle: Color, val bottom: Color) {
    ETERNAL("Eterno", Color(0xFFC7A9FF), Color(0xFF9B6DFF), Color(0xFF75D6FF)),
    OCEAN("Oceano", Color(0xFF9BF5FF), Color(0xFF34B6EE), Color(0xFF345BFF)),
    SUNSET("Pôr do sol", Color(0xFFFFD08B), Color(0xFFFF7598), Color(0xFFB26CFF)),
    EMERALD("Esmeralda", Color(0xFFB5FFDB), Color(0xFF35DDAA), Color(0xFF27A6A2))
}
