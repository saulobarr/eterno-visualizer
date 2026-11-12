package com.eterno.visualizer

/**
 * First source-driven bridge between a lossless VIZ graph and the preview /
 * offline EGL renderer. It does not claim full effect support.
 *
 * The existing Reference shader can at least respect the original Bars count,
 * visibility and scale rather than drawing six rings for EVERY imported VIZ.
 * Both preview and export use this same descriptor.
 */
internal data class AveeVizRuntimeDescriptor(
    val ringCount: Int = 6,
    val ringScale: Float = 1f,
    val sceneTypes: Map<String, Int> = emptyMap()
) {
    companion object {
        fun fromGraph(graph: AveeCompositionGraph): AveeVizRuntimeDescriptor {
            val bars = graph.elements.filter { it.type == "Bars" && it.visible }
            val originalScales = bars.mapNotNull { element ->
                val raw = element.propertyValue("scale") ?: return@mapNotNull null
                raw.split(Regex("\\s+"))
                    .firstOrNull()?.toFloatOrNull()
                    ?.takeIf { it.isFinite() && it > 0f }
            }
            val mean = originalScales.takeIf { it.isNotEmpty() }
                ?.average()?.toFloat() ?: .37f
            return AveeVizRuntimeDescriptor(
                ringCount = bars.size.coerceIn(0, 16),
                ringScale = (mean / .37f).coerceIn(.25f, 4f),
                sceneTypes = graph.countByType()
            )
        }
    }
}
