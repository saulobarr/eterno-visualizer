package com.eterno.visualizer

/**
 * One-tap gradients. Each follows the same recipe as the Feline default:
 * a near-white highlight, a saturated core and a deep shadow, so halo, edge
 * and background stay readable whichever palette is chosen.
 */
internal data class QuickPalette(
    val id: String,
    val label: String,
    val top: String,
    val middle: String,
    val bottom: String
)

internal object StudioQuickPalettes {
    val all = listOf(
        QuickPalette("crimson", "Vermelho", "#FFE6E6", "#FF384B", "#680C19"),
        QuickPalette("violet", "Roxo", "#F1E4FF", "#9B4DFF", "#2A0B5C"),
        QuickPalette("neon", "Verde neon", "#E9FFE8", "#39FF6A", "#063D1A"),
        QuickPalette("gold", "Dourado", "#FFF6DD", "#FFB627", "#5A3300"),
        QuickPalette("ice", "Azul gelo", "#E8F8FF", "#3EC6FF", "#06304F"),
        QuickPalette("pink", "Rosa choque", "#FFE5F4", "#FF2E9A", "#5C0A35"),
        QuickPalette("sunset", "Pôr do sol", "#FFE9D6", "#FF6A2B", "#4A0E2E"),
        QuickPalette("cyber", "Cyber", "#E6FFFD", "#00E5D4", "#2B0A5C"),
        QuickPalette("mono", "Preto e branco", "#FFFFFF", "#B8B8B8", "#1A1A1A")
    )

    fun apply(settings: VisualizerSettings, palette: QuickPalette): VisualizerSettings =
        settings.copy(
            colorMode = StudioColorMode.GRADIENT,
            customColorTop = palette.top,
            customColorMiddle = palette.middle,
            customColorBottom = palette.bottom
        )

    fun selected(settings: VisualizerSettings): QuickPalette? =
        if (settings.colorMode != StudioColorMode.GRADIENT) null else all.firstOrNull {
            StudioHex.normalize(settings.customColorTop) == it.top &&
                StudioHex.normalize(settings.customColorMiddle) == it.middle &&
                StudioHex.normalize(settings.customColorBottom) == it.bottom
        }
}
