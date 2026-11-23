package com.eterno.visualizer

/**
 * Compiler for a real Avee v10 composition graph.
 *
 * Composition references are edges, NOT just image filenames. The renderer
 * must evaluate dependencies before the consumer and preserve the order of
 * elements inside each composition. All unknown effects remain in the plan.
 */
internal data class AveeRenderDependency(
    val targetComposition: Int,
    val property: String,
    val consumerElement: Int
)

internal data class AveeCompositionPass(
    val index: Int,
    val elements: List<AveeGraphNode>,
    val dependencies: List<AveeRenderDependency>
)

internal data class AveeRenderPlan(
    val ordered: List<AveeCompositionPass>,
    val unreachableCompositionIndices: List<Int>,
    val elementTypes: Map<String, Int>,
    val unresolvedReferences: List<String>,
    // Feedback cycles are not malformed files: render the available DAG and
    // defer the offending edge rather than blanking the entire scene.
    val feedbackReferences: List<String> = emptyList()
) {
    val totalVisibleElements: Int get() = ordered.sumOf { pass ->
        pass.elements.count { it.visible }
    }
}

internal object AveeRenderPlanner {
    private val compositionProperties = listOf(
        "customImage", "MaskImage", "TargetImage", "targetImage"
    )

    fun compile(graph: AveeCompositionGraph, root: Int = 0): AveeRenderPlan {
        require(root in graph.compositions.indices) { "Composição principal inválida." }
        val count = graph.compositions.size
        val unresolved = linkedSetOf<String>()
        val feedback = linkedSetOf<String>()
        val ignoredEdges = linkedSetOf<String>()
        val deps = graph.compositions.map { comp ->
            val refs = mutableListOf<AveeRenderDependency>()
            for (node in comp.elements) {
                if (!node.visible) continue
                for (property in compositionProperties) {
                    val raw = node.propertyValue(property) ?: continue
                    if (!raw.startsWith("composition:")) continue
                    val target = raw.removePrefix("composition:").toIntOrNull()
                    if (target == null || target !in 0 until count) {
                        unresolved.add("${comp.index}:${node.elementIndex} $property=$raw")
                    } else {
                        refs.add(AveeRenderDependency(target, property, node.elementIndex))
                    }
                }
                val target = node.propertyValue("sourceCompositionIndex")?.toIntOrNull()
                if (target != null && target >= 0) {
                    if (target < count)
                        refs.add(AveeRenderDependency(target,
                            "sourceCompositionIndex", node.elementIndex))
                    else
                        unresolved.add("${comp.index}:${node.elementIndex} sourceCompositionIndex=$target")
                }
            }
            refs
        }
        val visited = BooleanArray(count)
        val visiting = BooleanArray(count)
        val order = mutableListOf<AveeCompositionPass>()
        fun dfs(index: Int) {
            if (visited[index]) return
            visiting[index] = true
            for (dep in deps[index]) {
                val target = dep.targetComposition
                if (visiting[target]) {
                    // Keep the source JSON unchanged. Skip only this rendering
                    // dependency; the target will be transparent for this frame.
                    // No GPU feedback-loop sampling from the active FBO.
                    ignoredEdges.add("$index:${dep.consumerElement}:${dep.property}:$target")
                    feedback.add("Composição $index → $target (efeito ${dep.consumerElement})")
                } else dfs(target)
            }
            visiting[index] = false
            visited[index] = true
            val comp = graph.compositions[index]
            order.add(AveeCompositionPass(
                index, comp.elements,
                deps[index].filterNot { dep ->
                    "$index:${dep.consumerElement}:${dep.property}:${dep.targetComposition}" in ignoredEdges
                }
            ))
        }
        dfs(root)
        return AveeRenderPlan(
            ordered = order,
            unreachableCompositionIndices = (0 until count).filter { !visited[it] },
            elementTypes = graph.countByType(),
            unresolvedReferences = unresolved.toList(),
            feedbackReferences = feedback.toList()
        )
    }
}

internal enum class AveePassCoverage {
    IMAGE_TEXTURE,
    BARS_CIRCLE,
    /** Formula and shader read from AVRX 1.1.6 (see AveeVizMeasure / AveeGlesEffectPass). */
    AVEE_PORTED,
    /** Analysis node: no pixels of its own. */
    ANALYSIS,
    NEEDS_COMPOSITION_FX,
    UNSUPPORTED
}

internal object AveeRenderCoverage {
    fun classify(node: AveeGraphNode): AveePassCoverage = when (node.type) {
        "Image" -> AveePassCoverage.IMAGE_TEXTURE
        "Bars" -> if (node.propertyValue("ShapePath") == "Circle")
            AveePassCoverage.BARS_CIRCLE else AveePassCoverage.UNSUPPORTED
        "AudioProvider" -> AveePassCoverage.ANALYSIS
        "MotionBlurEffect", "RgbSplitEffect" -> AveePassCoverage.AVEE_PORTED
        "BlurEffect" -> if (AveeGlesBlurPass.enabled) AveePassCoverage.AVEE_PORTED
            else AveePassCoverage.NEEDS_COMPOSITION_FX
        in AveeDummyEffects.knownTypes -> AveePassCoverage.AVEE_PORTED
        "Particles" -> if (node.propertyValue("customImage").orEmpty() in AveeGlesParticlesPass.SPRITES)
            AveePassCoverage.AVEE_PORTED else AveePassCoverage.UNSUPPORTED
        // Still this app's own approximation, not the Avee shader.
        "MirrorEffect", "EdgeEffect", "PixelEffect", "LiquifyEffect", "ColorCorrection", "FOV" ->
            AveePassCoverage.NEEDS_COMPOSITION_FX
        else -> AveePassCoverage.UNSUPPORTED
    }

    /** What is still drawn approximately or not at all (shown to the creator). */
    fun unimplementedByType(plan: AveeRenderPlan): Map<String, Int> =
        plan.ordered.flatMap { it.elements }
            .filter { it.visible && classify(it) !in setOf(AveePassCoverage.IMAGE_TEXTURE,
                AveePassCoverage.BARS_CIRCLE, AveePassCoverage.AVEE_PORTED, AveePassCoverage.ANALYSIS) }
            .groupingBy { it.type }.eachCount()
}
