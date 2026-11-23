package com.eterno.visualizer

import android.content.Context
import org.json.JSONObject

/**
 * Registry of Avee's shader-driven effects (every AVRX 1.1.6 class extending
 * DummyElement: FOV, EdgeEffect, PixelEffect, LiquifyEffect, ColorCorrection,
 * Kaleidoscope, TwirlEffect, ZoomBlurEffect, the remix_* looks...).
 *
 * `assets/avee_dummy_effects.json` holds, per typeName, the original GLSL ES
 * 1.00 vertex/fragment source and the default of each `u_<name>` value, exactly
 * as the classes' initCustomShader/initCustomValues define them. It is
 * generated from the decompiled AVRX build (authorized by the founder); a theme
 * may still override both shaders with its own `shaderVertex`/`shaderFragment`.
 */
internal data class AveeDummyEffect(
    val type: String,
    val vertex: String,
    val fragment: String,
    /** Ordered like Avee's LinkedHashMap: uniforms are set in this order. */
    val values: LinkedHashMap<String, Float>
) {
    /** "u_<name>" built once, not per frame. */
    val uniformNames: Map<String, String> = values.keys.associateWith { "u_$it" }
}

internal object AveeDummyEffects {
    private const val ASSET = "avee_dummy_effects.json"
    @Volatile private var cache: Map<String, AveeDummyEffect>? = null

    fun parse(json: String): Map<String, AveeDummyEffect> {
        val root = JSONObject(json)
        val out = LinkedHashMap<String, AveeDummyEffect>()
        for (type in root.keys()) {
            val e = root.optJSONObject(type) ?: continue
            val values = LinkedHashMap<String, Float>()
            e.optJSONObject("values")?.let { v ->
                for (name in v.keys()) values[name] = v.optDouble(name, 0.0).toFloat()
            }
            val vert = e.optString("vert"); val frag = e.optString("frag")
            if (vert.isNotBlank() && frag.isNotBlank()) out[type] = AveeDummyEffect(type, vert, frag, values)
        }
        return out
    }

    fun all(context: Context): Map<String, AveeDummyEffect> = cache ?: synchronized(this) {
        cache ?: runCatching {
            parse(context.assets.open(ASSET).bufferedReader().use { it.readText() })
        }.getOrDefault(emptyMap()).also { cache = it }
    }

    /** Types the renderer can draw with the original shader (no Context needed). */
    @Volatile var knownTypes: Set<String> = emptySet()
        internal set

    fun load(context: Context): Map<String, AveeDummyEffect> = all(context).also { knownTypes = it.keys }
}
