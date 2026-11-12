package com.eterno.visualizer

import org.json.JSONArray
import org.json.JSONObject

/**
 * Full-fidelity, order-preserving representation of an Avee v10 scene.
 *
 * It is intentionally not a Kotlin enum of selected effects: ALL source
 * elements (including hidden nodes and unknown future properties) survive.
 * Rendering is a separate task, and unsupported nodes must be reported rather
 * than silently dropped or replaced by procedurally similar shapes.
 */
internal data class AveeGraphNode(
    val compositionIndex: Int,
    val elementIndex: Int,
    val type: String,
    val visible: Boolean,
    val blendMode: String,
    val properties: JSONObject
) {
    fun rawProperty(key: String): JSONObject? = properties.optJSONObject(key)
    fun propertyValue(key: String): String? =
        properties.optJSONObject(key)?.opt("v")?.toString()
}

internal data class AveeGraphComposition(
    val index: Int,
    val metadata: JSONObject,
    val elements: List<AveeGraphNode>
)

internal data class AveeCompositionGraph(
    val source: JSONObject,
    val compositions: List<AveeGraphComposition>
) {
    val elements: List<AveeGraphNode> by lazy { compositions.flatMap { it.elements } }
    fun countByType(): Map<String, Int> =
        elements.groupingBy { it.type }.eachCount()
    fun unchangedSceneJson(): String = source.toString()

    companion object {
        fun parse(json: String): AveeCompositionGraph {
            val root = JSONObject(json)
            require(root.optString("objType") == "Root" &&
                root.optString("ver") == "10") { "Estrutura Avee v10 não suportada." }
            val compArray: JSONArray = root.optJSONArray("compositions")
                ?: error("Composições ausentes.")
            require(compArray.length() in 1..128) {
                "Quantidade inválida de composições."
            }
            val comps = (0 until compArray.length()).map { ci ->
                val item = compArray.optJSONObject(ci)
                    ?: error("Composição inválida: $ci")
                val entries = item.optJSONArray("elements")
                    ?: error("Elementos ausentes na composição $ci")
                val nodes = (0 until entries.length()).map { ei ->
                    val raw = entries.optJSONObject(ei)
                        ?: error("Elemento inválido $ci:$ei")
                    // The element's raw subtree is never normalized, so nested
                    // masks, keyframes, audio measures and transforms survive.
                    AveeGraphNode(
                        compositionIndex = ci,
                        elementIndex = ei,
                        type = raw.optString("objType", "Unknown"),
                        visible = raw.optJSONObject("visible")?.optInt("v", 1) != 0,
                        blendMode = raw.optJSONObject("blendMode")
                            ?.optString("v", "Alpha") ?: "Alpha",
                        properties = raw
                    )
                }
                AveeGraphComposition(ci, item, nodes)
            }
            return AveeCompositionGraph(root, comps)
        }
    }
}

/**
 * Implementation coverage is intentionally explicit. "Imported" and
 * "rendered faithfully" are different states; tests and UI can report gaps.
 */
internal enum class AveeElementKind(val type: String) {
    AUDIO("AudioProvider"),
    IMAGE("Image"),
    BARS("Bars"),
    PARTICLES("Particles"),
    TEXT("Text"),
    BLUR("BlurEffect"),
    MOTION_BLUR("MotionBlurEffect"),
    RGB_SPLIT("RgbSplitEffect"),
    EDGE("EdgeEffect"),
    MIRROR("MirrorEffect")
}
