package com.eterno.visualizer.scene

import com.eterno.visualizer.Bezier
import com.eterno.visualizer.KeyEase
import com.eterno.visualizer.ParamKey
import org.json.JSONArray
import org.json.JSONObject

/**
 * scene.json of a .eterno file. The reader is forgiving: unknown fields are
 * ignored, missing ones get defaults, hostile numbers are sanitized. A scene
 * written by a NEWER app is refused instead of being silently truncated.
 */
object EternoSceneCodec {
    const val VERSION = 1
    const val MAX_LAYERS = 64
    private const val MAX_KEYS = 256
    const val NEWER_VERSION_MESSAGE = "Esta cena foi feita numa versão mais nova do Eterno."

    fun encode(scene: EternoScene): String = JSONObject().apply {
        put("format", "eterno-scene")
        put("version", VERSION)
        put("background", JSONObject().apply {
            put("kind", scene.background.kind.name)
            put("colorTop", scene.background.colorTop)
            put("colorBottom", scene.background.colorBottom)
            put("image", scene.background.image)
        })
        put("camera", params(scene.camera))
        put("layers", JSONArray().apply {
            scene.layers.forEach { l ->
                put(JSONObject().apply {
                    put("id", l.id); put("name", l.name); put("kind", l.kind.name)
                    put("visible", l.visible); put("blend", l.blend.name)
                    put("params", params(l.params))
                    put("texts", JSONObject(l.texts))
                })
            }
        })
    }.toString()

    fun decode(json: String): EternoScene {
        val root = JSONObject(json)
        val version = root.optInt("version", 1)
        require(version <= VERSION) { NEWER_VERSION_MESSAGE }
        val bg = root.optJSONObject("background")
        val background = SceneBackground(
            kind = enumOr(bg?.optString("kind"), SceneBackgroundKind.GRADIENT),
            colorTop = bg?.optInt("colorTop", SceneBackground().colorTop) ?: SceneBackground().colorTop,
            colorBottom = bg?.optInt("colorBottom", SceneBackground().colorBottom) ?: SceneBackground().colorBottom,
            image = bg?.optString("image", "").orEmpty()
        )
        val layers = mutableListOf<SceneLayer>()
        val ids = mutableSetOf<String>()
        val array = root.optJSONArray("layers") ?: JSONArray()
        for (i in 0 until array.length()) {
            if (layers.size >= MAX_LAYERS) break
            val o = array.optJSONObject(i) ?: continue
            // Unknown kind: a newer layer type this app cannot draw. Skip it.
            val kind = SceneLayerKind.values().firstOrNull { it.name == o.optString("kind") } ?: continue
            var id = o.optString("id").take(64).ifBlank { "layer-${i + 1}" }
            while (id in ids) id += "+"
            ids += id
            val defaults = SceneParams.defaults(kind)
            layers += SceneLayer(
                id = id,
                name = o.optString("name").take(80).ifBlank { kind.label },
                kind = kind,
                visible = o.optBoolean("visible", true),
                blend = enumOr(o.optString("blend"), SceneBlend.NORMAL),
                params = defaults + readParams(o.optJSONObject("params"), defaults),
                texts = SceneParams.defaultTexts(kind) + readTexts(o.optJSONObject("texts"))
            )
        }
        val cameraDefaults = SceneParams.camera()
        return EternoScene(
            version = VERSION,
            layers = layers,
            background = background,
            camera = cameraDefaults + readParams(root.optJSONObject("camera"), cameraDefaults)
        )
    }

    private fun params(map: Map<String, SceneParam>) = JSONObject().apply {
        map.forEach { (id, p) ->
            put(id, JSONObject().apply {
                put("base", p.base.toDouble()); put("min", p.min.toDouble()); put("max", p.max.toDouble())
                p.reaction?.let { r ->
                    put("reaction", JSONObject().apply {
                        put("source", r.source.name); put("gain", r.gain.toDouble())
                        put("attackMs", r.attackMs.toDouble()); put("releaseMs", r.releaseMs.toDouble())
                    })
                }
                if (p.keys.isNotEmpty()) put("keys", JSONArray().apply {
                    p.keys.forEach { k ->
                        put(JSONObject().apply {
                            put("t", k.timeMs); put("v", k.value.toDouble()); put("ease", k.ease.name)
                            k.bezier?.let { b -> put("bezier", JSONArray(listOf(b.x1, b.y1, b.x2, b.y2).map { it.toDouble() })) }
                        })
                    }
                })
            })
        }
    }

    /**
     * Only ids the app knows are read, and min/max always come from the app's
     * defaults: a file cannot widen a range the renderer was never built for.
     */
    private fun readParams(o: JSONObject?, defaults: Map<String, SceneParam>): Map<String, SceneParam> {
        if (o == null) return emptyMap()
        val out = mutableMapOf<String, SceneParam>()
        for ((id, def) in defaults) {
            val p = o.optJSONObject(id) ?: continue
            fun f(key: String, fallback: Float): Float =
                p.optDouble(key, fallback.toDouble()).toFloat().takeIf { it.isFinite() } ?: fallback
            val reaction = p.optJSONObject("reaction")?.let { r ->
                SceneReaction(
                    source = enumOr(r.optString("source"), SceneSource.NONE),
                    gain = clampF(r, "gain", 1f, -100f, 100f),
                    attackMs = clampF(r, "attackMs", 8f, 0f, 2000f),
                    releaseMs = clampF(r, "releaseMs", 220f, 1f, 10_000f)
                )
            }
            val keys = mutableListOf<ParamKey>()
            val ka = p.optJSONArray("keys")
            if (ka != null) for (i in 0 until minOf(ka.length(), MAX_KEYS)) {
                val k = ka.optJSONObject(i) ?: continue
                val t = k.optLong("t", -1L)
                val v = k.optDouble("v", Double.NaN).toFloat()
                if (t !in 0..86_400_000L || !v.isFinite()) continue
                val bz = k.optJSONArray("bezier")?.takeIf { it.length() == 4 }?.let {
                    Bezier(it.optDouble(0).toFloat(), it.optDouble(1).toFloat(),
                        it.optDouble(2).toFloat(), it.optDouble(3).toFloat()).sanitized()
                }
                keys += ParamKey(t, v.coerceIn(def.min, def.max),
                    enumOr(k.optString("ease"), KeyEase.SMOOTH), bz)
            }
            out[id] = def.copy(
                base = f("base", def.base).coerceIn(def.min, def.max),
                reaction = reaction,
                keys = keys.sortedBy { it.timeMs }.distinctBy { it.timeMs }
            )
        }
        return out
    }

    private fun readTexts(o: JSONObject?): Map<String, String> {
        if (o == null) return emptyMap()
        val out = mutableMapOf<String, String>()
        for (key in listOf("shape", "effect", "image", "text")) {
            if (o.has(key)) out[key] = o.optString(key).take(if (key == "text") 500 else 128)
        }
        return out
    }

    private fun clampF(o: JSONObject, key: String, fallback: Float, lo: Float, hi: Float): Float =
        (o.optDouble(key, fallback.toDouble()).toFloat().takeIf { it.isFinite() } ?: fallback).coerceIn(lo, hi)

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: fallback
}
