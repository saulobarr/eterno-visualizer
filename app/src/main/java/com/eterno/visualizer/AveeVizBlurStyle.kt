package com.eterno.visualizer

/**
 * Reads the actual three-layer color/scale model used by v10 BlurEffect.
 * In particular, the Saulo Songs .viz has a RED + PURPLE glow in composition 4
 * and BLACK tinted layers with unblurred content underneath in composition 5.
 *
 * This is data interpretation; shader sampling kernels still require Avee
 * reference-frame comparison before claiming pixel parity.
 */
internal data class AveeVizBlurLayer(
    val red: Float, val green: Float, val blue: Float, val alpha: Float,
    val scale: Float
) {
    val enabled: Boolean get() = scale > .0001f && alpha > .0001f
}

internal data class AveeVizBlurStyle(
    val radius: Float,
    val multiplier: Float,
    val showOriginalUnder: Boolean,
    val showOriginalOver: Boolean,
    val layers: List<AveeVizBlurLayer>
) {
    companion object {
        fun from(node: AveeGraphNode): AveeVizBlurStyle {
            fun number(key: String, fallback: Float): Float =
                node.propertyValue(key)?.toFloatOrNull()
                    ?.takeIf { it.isFinite() } ?: fallback
            fun enabled(key: String) = node.propertyValue(key) == "1"
            val layers = (1..3).map { index ->
                val raw = node.propertyValue("${index}layerColor")?.toLongOrNull()
                    ?: -1L
                val argb = raw.toInt()
                fun channel(shift: Int) = ((argb ushr shift) and 255) / 255f
                val size = AveeVizAnimation.pair(
                    node.propertyValue("${index}layerScale"),0f,0f)
                AveeVizBlurLayer(
                    channel(16),channel(8),channel(0),channel(24),
                    (kotlin.math.abs(size[0])+kotlin.math.abs(size[1]))*.5f
                )
            }
            return AveeVizBlurStyle(
                number("blurRadius",0f).coerceIn(0f,25f),
                number("blurMultiplier",1f).coerceIn(0f,20f),
                enabled("showUnblurredContentUnder"),
                enabled("showUnblurredContent"),
                layers
            )
        }
    }
}
