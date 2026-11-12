package com.eterno.visualizer

import androidx.compose.ui.graphics.Color
import java.util.Locale

/** Editor color values are deliberately limited to opaque sRGB #RRGGBB. */
internal object StudioHex {
    fun normalize(raw: String): String? {
        val value = raw.trim().removePrefix("#")
        if (value.length != 6 || value.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) return null
        return "#" + value.uppercase(Locale.ROOT)
    }

    fun safe(raw: String, fallback: String): String = normalize(raw) ?: fallback

    fun color(raw: String, fallback: Color): Color {
        val code = normalize(raw) ?: return fallback
        return Color((0xFF000000L or code.substring(1).toLong(16)).toInt())
    }

    fun encode(color: Color): String {
        fun channel(value: Float) = (value * 255f + .5f).toInt().coerceIn(0, 255)
        return String.format(Locale.ROOT, "#%02X%02X%02X",
            channel(color.red), channel(color.green), channel(color.blue))
    }
}

enum class StudioColorMode { PRESET, SOLID, GRADIENT }

internal data class StudioArtPalette(val top: Color, val middle: Color, val bottom: Color)

/** Shared palette for Compose preview, OpenGL export and effect layers. */
internal fun VisualizerSettings.artPalette(): StudioArtPalette {
    val original = StudioArtPalette(palette.top, palette.middle, palette.bottom)
    return when (colorMode) {
        StudioColorMode.PRESET -> original
        StudioColorMode.SOLID -> {
            val color = StudioHex.color(customColorMiddle, original.middle)
            StudioArtPalette(color, color, color)
        }
        StudioColorMode.GRADIENT -> StudioArtPalette(
            StudioHex.color(customColorTop, original.top),
            StudioHex.color(customColorMiddle, original.middle),
            StudioHex.color(customColorBottom, original.bottom)
        )
    }
}
