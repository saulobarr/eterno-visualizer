package com.eterno.visualizer

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Avee Image "color key" (AVRX com.daaw.avee.comp.AlbumArt.ColorKey.processBitmapColorKey):
 * pixels close to a key colour become transparent. With autoDetect the key is the
 * border sample (4 corners + 4 edge midpoints) closest to their average.
 * Distance d = max(|dLightness|*2, |dHue|*5) clamped to 1 and quantized to 1/255;
 * alpha = 1 - (1 - d^(2*transparencyStrength))^(2*opacityStrength); colour is
 * pulled toward mid grey by (128 - key) * (1 - d) and then multiplied by alpha,
 * exactly as Avee writes it back to the bitmap.
 */
internal data class AveeColorKey(
    val colorKey: Int,
    val autoDetect: Boolean,
    val transparencyStrength: Float,
    val opacityStrength: Float
) {
    val cacheId: String get() = "ck:$colorKey:$autoDetect:$transparencyStrength:$opacityStrength"

    companion object {
        fun from(node: AveeGraphNode): AveeColorKey? {
            if (node.propertyValue("colorKeyEnabled") != "1") return null
            fun f(key: String, d: Float) = node.propertyValue(key)?.toFloatOrNull()?.takeIf { it.isFinite() } ?: d
            return AveeColorKey(
                node.propertyValue("colorKey")?.toLongOrNull()?.toInt() ?: -16711936,
                node.propertyValue("autoDetectColorKey") != "0",
                f("transparencyStrength", 1f).coerceIn(0f, 10f),
                f("opacityStrength", 1f).coerceIn(0f, 10f)
            )
        }
    }
}

internal object AveeVizColorKey {
    private fun channel(c: Int, shift: Int) = (c ushr shift) and 255

    /** androidx ColorUtils.RGBToHSL, hue scaled to 0..1 (GraphicsUtils.intColorToHlsa1). */
    internal fun hueLightness(color: Int, out: FloatArray) {
        val r = channel(color, 16) / 255f; val g = channel(color, 8) / 255f; val b = channel(color, 0) / 255f
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
        val delta = mx - mn
        val l = (mx + mn) / 2f
        var h = if (mx == mn) 0f else when (mx) {
            r -> ((g - b) / delta) % 6f
            g -> (b - r) / delta + 2f
            else -> (r - g) / delta + 4f
        }
        h = (h * 60f) % 360f
        if (h < 0) h += 360f
        out[0] = h / 360f
        out[1] = l
    }

    internal fun pickBackground(samples: IntArray): Int {
        var sr = 0; var sg = 0; var sb = 0
        for (c in samples) { sr += channel(c, 16); sg += channel(c, 8); sb += channel(c, 0) }
        val n = samples.size
        val ar = sr / n; val ag = sg / n; val ab = sb / n
        var best = -16711936; var bestDistance = 999999
        for (c in samples) {
            val d = max(max(abs(channel(c, 16) - ar), abs(channel(c, 8) - ag)), abs(channel(c, 0) - ab))
            if (d < bestDistance) { best = c; bestDistance = d }
        }
        return best
    }

    /** In place on ARGB pixels (Bitmap.getPixels order). */
    fun apply(pixels: IntArray, width: Int, height: Int, params: AveeColorKey) {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return
        val key = if (params.autoDetect) {
            val x1 = width - 1; val y1 = height - 1; val xm = width / 2; val ym = height / 2
            pickBackground(intArrayOf(
                pixels[0], pixels[x1], pixels[x1 + y1 * width], pixels[y1 * width],
                pixels[xm], pixels[x1 + ym * width], pixels[xm + y1 * width], pixels[ym * width]))
        } else params.colorKey
        val keyHl = FloatArray(2).also { hueLightness(key, it) }
        val shiftR = 128 - channel(key, 16); val shiftG = 128 - channel(key, 8); val shiftB = 128 - channel(key, 0)
        val tExp = params.transparencyStrength * 2.0; val oExp = params.opacityStrength * 2.0
        val hl = FloatArray(2)
        for (i in 0 until width * height) {
            val c = pixels[i]
            hueLightness(c, hl)
            val hueTerm = min(abs(hl[0] - keyHl[0]) * 5f, 1f)
            val lightTerm = min(abs(hl[1] - keyHl[1]) * 2f, 1f)
            val d = min(1f, ((max(lightTerm, hueTerm) * 255f).toInt()) / 255f)
            val near = 1f - d
            val alpha = (1.0 - (1.0 - d.toDouble().pow(tExp)).pow(oExp)).toFloat()
            fun mix(v: Int, shift: Int) = ((v + (shift * near).toInt()) * alpha).toInt().coerceIn(0, 255)
            val a = (255f * alpha).toInt().coerceIn(0, 255)
            pixels[i] = (a shl 24) or (mix(channel(c, 16), shiftR) shl 16) or
                (mix(channel(c, 8), shiftG) shl 8) or mix(channel(c, 0), shiftB)
        }
    }
}
