package com.eterno.visualizer

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Single source of truth for the composition effects the GLES runner draws.
 *
 * Before this table the same list lived in four places (runner dispatch,
 * effect pass, coverage report, element enum). PixelEffect was missing from
 * all of them, so its composition stayed transparent and every effect that
 * consumed it (e.g. a LiquifyEffect reading composition:30 in the founder's
 * exem.viz) received an empty texture.
 *
 * The integer is the shader `uMode` of [AveeGlesEffectPass].
 */
internal object AveeVizEffectKinds {
    const val MIRROR = 1
    const val BLUR = 2
    const val RGB_SPLIT = 3
    const val MOTION_BLUR = 4
    const val EDGE = 5
    const val FOV = 6
    const val COLOR_CORRECTION = 7
    const val LIQUIFY = 8
    const val PIXEL = 9

    private val byType = linkedMapOf(
        "MirrorEffect" to MIRROR,
        "BlurEffect" to BLUR,
        "RgbSplitEffect" to RGB_SPLIT,
        "MotionBlurEffect" to MOTION_BLUR,
        "EdgeEffect" to EDGE,
        "FOV" to FOV,
        "ColorCorrection" to COLOR_CORRECTION,
        "LiquifyEffect" to LIQUIFY,
        "PixelEffect" to PIXEL
    )

    val types: Set<String> get() = byType.keys

    /** Shader mode for a source objType, or null when the runner has no pass. */
    fun modeOf(type: String): Int? = byType[type]

    fun isCompositionFx(type: String): Boolean = type in byType
}

/**
 * PixelEffect parameters, read from the source `amount` (0..1) and
 * `aspectRatio` (0..2) fields.
 *
 * Interpretation (NOT verified against an Avee reference frame; no licensed
 * source defines it): `amount` maps logarithmically from 1 px cells (0) to
 * cells of 1/8 of the short side (1); `aspectRatio` is cell width / height.
 * Only the first number of a measured value is used, the same convention as
 * the other effect strengths in [AveeGlesEffectPass].
 */
internal data class AveeVizPixelStyle(val cellWidthPx: Float, val cellHeightPx: Float) {
    companion object {
        const val MAX_CELL_FRACTION = 1f / 8f
        private const val MIN_ASPECT = 0.05f

        fun from(node: AveeGraphNode, width: Int, height: Int): AveeVizPixelStyle =
            of(firstNumber(node.propertyValue("amount"), 0.5f),
                firstNumber(node.propertyValue("aspectRatio"), 1f), width, height)

        fun of(amount: Float, aspect: Float, width: Int, height: Int): AveeVizPixelStyle {
            val shortSide = max(1, min(width, height)).toFloat()
            val maxCell = max(1f, shortSide * MAX_CELL_FRACTION)
            val a = (if (amount.isFinite()) amount else 0f).coerceIn(0f, 1f)
            // Log mapping: perceptually even steps from 1 px to maxCell.
            val cell = 2f.pow(a * (ln(maxCell) / ln(2f)))
            val r = (if (aspect.isFinite()) aspect else 1f).coerceIn(MIN_ASPECT, 2f)
            // Keep the cell area of a square cell; aspect = width / height.
            val root = kotlin.math.sqrt(r)
            return AveeVizPixelStyle(
                (cell * root).coerceIn(1f, shortSide),
                (cell / root).coerceIn(1f, shortSide)
            )
        }

        private val TOKEN_SEPARATOR = Regex("[\\s;]+")

        internal fun firstNumber(raw: String?, fallback: Float): Float =
            raw.orEmpty().trim().split(TOKEN_SEPARATOR)
                .firstNotNullOfOrNull { it.toFloatOrNull() }
                ?.takeIf { it.isFinite() } ?: fallback
    }

    /** Rounded for stable test assertions and logs. */
    override fun toString(): String =
        "Pixel(${cellWidthPx.roundToInt()}x${cellHeightPx.roundToInt()} px)"
}

/**
 * The three source tints of a v10 RgbSplitEffect (`splitColor0..2`, signed
 * ARGB). Tap i samples at offset (i - 1) * split and is tinted by color i;
 * the taps are added, matching the element's `blendModeContent = Add`.
 *
 * Returns null when the element has no split colors (older templates such as
 * Template_Aveeplayer.viz), so the previous red/blue split stays unchanged.
 */
internal data class AveeVizRgbSplitStyle(val colors: List<FloatArray>) {
    companion object {
        fun from(node: AveeGraphNode): AveeVizRgbSplitStyle? {
            val raws = (0..2).map { node.propertyValue("splitColor$it")?.toLongOrNull() }
            if (raws.any { it == null }) return null
            return AveeVizRgbSplitStyle(raws.map { argb(it!!.toInt()) })
        }

        /** Straight (non-premultiplied) RGBA in 0..1 from a signed ARGB int. */
        fun argb(value: Int): FloatArray {
            fun channel(shift: Int) = ((value ushr shift) and 255) / 255f
            return floatArrayOf(channel(16), channel(8), channel(0), channel(24))
        }
    }
}
