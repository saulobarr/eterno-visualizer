package com.eterno.visualizer

import androidx.compose.ui.graphics.Color

data class VisualizerSettings(
    val barCount: Int = 96,
    val sensitivity: Float = 1.10f,
    val palette: SpectrumPalette = SpectrumPalette.ETERNAL,
    val style: SpectrumStyle = SpectrumStyle.CIRCULAR,
    val radius: Float = 0.44f,
    val thickness: Float = 0.65f,
    val bassStrength: Float = 0.60f,
    val glowStrength: Float = 0.52f,
    val attack: Float = 0.78f,
    val release: Float = 0.36f,
    val floorLevel: Float = 0.12f,
    val shakeStrength: Float = 0.12f,
    val shakeMode: ShakeMode = ShakeMode.CLASSIC,
    val scene: StudioScene = StudioScene.CLASSIC,
    val zoomStrength: Float = 0.30f,
    val chromaticStrength: Float = 0f,
    val trailStrength: Float = 0.22f,
    val flashStrength: Float = 0f,
    val vignetteStrength: Float = 0.34f,
    val particlesEnabled: Boolean = true,
    val particleCount: Int = 30,
    val quality: RenderQuality = RenderQuality.BALANCED,
    val gpuPreviewEnabled: Boolean = false,
    val showPerformanceHud: Boolean = true,
    val beatSyncEnabled: Boolean = true,
    val beatSyncSensitivity: Float = 1f,
    val beatSyncImpact: Float = 1f,
    val beatSyncOffsetMs: Int = 0
)

enum class ShakeMode(val label: String, val subtitle: String) {
    CLASSIC("Clássico", "Treme somente o espectro"),
    IMPACT("Impacto", "Move a composição inteira"),
    CHAOS("Terremoto", "Movimento, rotação e zoom no kick")
}

enum class StudioScene {
    CLASSIC, CHROME_PULSE
}

enum class SpectrumStyle(val label: String, val subtitle: String) {
    LINEAR("Barras", "Linha vertical"),
    MIRROR("Espelho", "Simetria esquerda e direita"),
    CIRCULAR("Radial", "Barras que saem do círculo"),
    RING("Anel", "Frequências dos dois lados"),
    WAVE("Onda", "Contorno fluido"),
    ORBIT("Órbita", "Pontos de energia")
}

enum class SpectrumPalette(
    val label: String,
    val top: Color,
    val middle: Color,
    val bottom: Color
) {
    ETERNAL("Eterno", Color(0xFFEBDBFF), Color(0xFFAB82FF), Color(0xFF59D8FF)),
    OCEAN("Oceano", Color(0xFFBDF7FF), Color(0xFF44C7F8), Color(0xFF466CFF)),
    SUNSET("Crepúsculo", Color(0xFFFFDEAE), Color(0xFFFF829D), Color(0xFFAB78FF)),
    EMERALD("Esmeralda", Color(0xFFD5FFEA), Color(0xFF48E2B4), Color(0xFF3DABA4)),
    EMBER("Brasa", Color(0xFFFFD9BF), Color(0xFFFF8175), Color(0xFFFF3B67)),
    MONO("Prata", Color(0xFFFFFFFF), Color(0xFFBEC8D9), Color(0xFF7789A3)),
    LIME("Volt", Color(0xFFE9FFAC), Color(0xFFB0FF69), Color(0xFF53CF9E))
}

enum class RenderQuality(val label: String) {
    ECO("Econômico"), BALANCED("Equilibrado"), HIGH("Máximo")
}

enum class StudioPreset(val label: String, val subtitle: String) {
    NIGHTDRIVE("Nightdrive", "Neon limpo e espacial"),
    IMPACT("Impact", "Graves fortes e movimento"),
    SILK("Silk", "Ondas suaves e elegantes"),
    MINIMAL("Minimal", "Simples, preciso e discreto"),
    CHROME_PULSE("Chrome Pulse", "Metal líquido, partículas e kick cinematográfico");

    fun apply(): VisualizerSettings = when (this) {
        NIGHTDRIVE -> VisualizerSettings()
        IMPACT -> VisualizerSettings(
            barCount = 128, style = SpectrumStyle.CIRCULAR,
            palette = SpectrumPalette.EMBER, sensitivity = 1.35f,
            bassStrength = 0.90f, shakeStrength = 0.36f,
            zoomStrength = 0.60f, glowStrength = 0.72f,
            chromaticStrength = 0.20f, trailStrength = 0.34f,
            flashStrength = 0.12f, particleCount = 46
        )
        SILK -> VisualizerSettings(
            barCount = 128, style = SpectrumStyle.WAVE,
            palette = SpectrumPalette.OCEAN, attack = 0.38f,
            release = 0.22f, glowStrength = 0.68f,
            bassStrength = 0.24f, shakeStrength = 0f,
            zoomStrength = 0.12f, particleCount = 22
        )
        CHROME_PULSE -> VisualizerSettings(
            scene = StudioScene.CHROME_PULSE,
            palette = SpectrumPalette.MONO,
            style = SpectrumStyle.RING,
            barCount = 96,
            gpuPreviewEnabled = true,
            showPerformanceHud = false,
            bassStrength = 0.82f,
            shakeStrength = 2.15f,
            shakeMode = ShakeMode.CHAOS,
            zoomStrength = 0.70f,
            glowStrength = 0.78f,
            chromaticStrength = 0.05f,
            vignetteStrength = 0.46f,
            flashStrength = 0.20f,
            particlesEnabled = true,
            particleCount = 48,
            beatSyncImpact = 1.35f
        )
        MINIMAL -> VisualizerSettings(
            barCount = 64, style = SpectrumStyle.RING,
            palette = SpectrumPalette.MONO, glowStrength = 0.12f,
            bassStrength = 0.18f, shakeStrength = 0f,
            zoomStrength = 0f, particlesEnabled = false,
            vignetteStrength = 0.12f, trailStrength = 0f
        )
    }
}
