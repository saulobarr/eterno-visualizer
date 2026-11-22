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
    MIRROR("MirrorEffect"),
    APP_LOGO("AppLogo"),
    COLOR_CORRECTION("ColorCorrection"),
    LIQUIFY("LiquifyEffect"),
    FOV("FOV"),
    PIXEL("PixelEffect")
}

/** A user-visible property, without ever flattening/rewriting the source JSON. */
internal data class AveeEditableProperty(
    val path: List<String>,
    val value: String,
    val dataType: String,
    val label: String
)

/**
 * A type-agnostic inspector means unsupported/future effects still get an
 * editor for their original scalar parameters. The raw nested JSON remains
 * available unchanged; this only produces editable paths and labels.
 */
internal object AveePropertyInspector {
    fun properties(node: AveeGraphNode): List<AveeEditableProperty> {
        val found = mutableListOf<AveeEditableProperty>()
        fun walk(obj: Any, path: List<String>, depth: Int) {
            if (depth > 12 || found.size >= 500) return
            when (obj) {
                is JSONObject -> {
                    if (path.isNotEmpty() && obj.has("v")) {
                        val v = obj.opt("v")
                        if (v != null && v !is JSONObject && v !is JSONArray) {
                            found.add(AveeEditableProperty(
                                path, v.toString(),
                                obj.optString("t", ""),
                                path.joinToString(" › ")
                            ))
                        }
                    }
                    for (key in obj.keys()) {
                        if (key in setOf("v", "t", "o", "tag", "objType", "ver", "_id")) continue
                        val value = obj.opt(key)
                        if (value is JSONObject || value is JSONArray)
                            walk(value, path + key, depth + 1)
                    }
                }
                is JSONArray -> {
                    for (i in 0 until minOf(obj.length(), 100)) {
                        val next = obj.opt(i)
                        if (next is JSONObject || next is JSONArray)
                            walk(next, path + i.toString(), depth + 1)
                    }
                }
            }
        }
        walk(node.properties, emptyList(), 0)
        return found
    }
}
