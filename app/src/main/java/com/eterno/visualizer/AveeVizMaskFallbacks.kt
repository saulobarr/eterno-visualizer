package com.eterno.visualizer

/**
 * An Avee image with an empty customImage can be an album-art/placeholder
 * source rather than an explicit transparent sprite. When such an otherwise
 * empty composition is used ONLY AS A MASK we cannot reconstruct the unknown
 * artwork from the .viz ZIP. A neutral opaque mask keeps supplied source logos
 * visible without pretending that missing album art has been reconstructed.
 *
 * Only targets composed solely of blank Image nodes qualify. Other transparent
 * or intentionally-black composition masks must retain their real alpha.
 */
internal object AveeVizMaskFallbacks {
    fun neutralMasks(graph:AveeCompositionGraph):Set<Int> {
        val referencedMasks=graph.elements.asSequence()
            .filter { it.visible && it.type=="Image" }
            .mapNotNull { it.propertyValue("MaskImage") }
            .filter { it.startsWith("composition:") }
            .mapNotNull { it.removePrefix("composition:").toIntOrNull() }
            .toSet()
        return referencedMasks.filterTo(mutableSetOf()) { index ->
            val comp=graph.compositions.getOrNull(index) ?: return@filterTo false
            val active=comp.elements.filter { it.visible }
            active.isNotEmpty() && active.all {
                it.type=="Image" && it.propertyValue("customImage").isNullOrBlank()
            }
        }
    }
}
