package com.eterno.visualizer.scene

import com.eterno.visualizer.ParamKey

/**
 * Eterno Scene: the founder's own layer-based visualizer format.
 *
 * Everything here is immutable and Kotlin-only. Rendering and UI read these
 * objects; the final value of every number at a media time comes from
 * [SceneEvaluator], so preview and MP4 export produce the same frame.
 */
enum class SceneLayerKind(val label: String) {
    SPECTRUM("Espectro"),
    IMAGE("Imagem"),
    PARTICLES("Partículas"),
    TEXT("Texto"),
    EFFECT("Efeito")
}

/** Where a parameter's music reaction comes from (all from the offline BeatSync analysis). */
enum class SceneSource(val label: String) {
    NONE("Sem reação"),
    KICK("Kick"),
    SNARE("Caixa"),
    HAT("Chimbal"),
    DROP("Drop"),
    BEAT("Batida"),
    BASS("Grave"),
    MID("Médios"),
    HIGH("Agudos"),
    ENERGY("Energia"),
    TRACK_POSITION("Posição na música"),
    TIME("Tempo")
}

enum class SceneBlend(val label: String) {
    NORMAL("Normal"), ADD("Somar luz"), SCREEN("Tela"), MULTIPLY("Multiplicar")
}

enum class SceneSpectrumShape(val label: String) {
    LINE("Linha"), CIRCLE("Círculo"), WAVE("Onda")
}

/** Effects act on everything already drawn below them. */
enum class SceneEffectType(val label: String) {
    GLOW("Brilho"), BLUR("Desfoque"), RGB_SPLIT("Separação RGB"),
    MIRROR("Espelho"), PIXEL("Pixel"), ZOOM("Zoom")
}

enum class SceneBackgroundKind { COLOR, GRADIENT, IMAGE }

/** A music reaction: adds `level × gain` to the parameter's value. */
data class SceneReaction(
    val source: SceneSource,
    val gain: Float = 1f,
    val attackMs: Float = 8f,
    val releaseMs: Float = 220f
)

/** One animatable number: base (or keyframes) + music reaction, kept inside [min]..[max]. */
data class SceneParam(
    val base: Float,
    val min: Float,
    val max: Float,
    val reaction: SceneReaction? = null,
    val keys: List<ParamKey> = emptyList()
)

data class SceneLayer(
    val id: String,
    val name: String,
    val kind: SceneLayerKind,
    val visible: Boolean = true,
    val blend: SceneBlend = SceneBlend.NORMAL,
    val params: Map<String, SceneParam> = SceneParams.defaults(kind),
    /** Non-numeric settings: "shape", "effect", "image" (asset name), "text". */
    val texts: Map<String, String> = SceneParams.defaultTexts(kind)
) {
    fun param(id: String): SceneParam? = params[id]
    fun withParam(id: String, value: SceneParam): SceneLayer = copy(params = params + (id to value))
    fun text(key: String): String = texts[key].orEmpty()
    fun withText(key: String, value: String): SceneLayer = copy(texts = texts + (key to value))
}

data class SceneBackground(
    val kind: SceneBackgroundKind = SceneBackgroundKind.GRADIENT,
    /** ARGB colors; GRADIENT uses both (top → bottom), COLOR only the first. */
    val colorTop: Int = 0xFF0B0716.toInt(),
    val colorBottom: Int = 0xFF000000.toInt(),
    /** Asset name inside the .eterno archive, for IMAGE. */
    val image: String = ""
)

data class EternoScene(
    val version: Int = EternoSceneCodec.VERSION,
    val layers: List<SceneLayer> = emptyList(),
    val background: SceneBackground = SceneBackground(),
    val camera: Map<String, SceneParam> = SceneParams.camera()
) {
    fun layer(id: String): SceneLayer? = layers.firstOrNull { it.id == id }

    fun add(layer: SceneLayer): EternoScene {
        require(layers.none { it.id == layer.id }) { "Camada repetida: ${layer.id}" }
        return copy(layers = layers + layer)
    }

    fun remove(id: String): EternoScene = copy(layers = layers.filterNot { it.id == id })

    fun replace(layer: SceneLayer): EternoScene =
        copy(layers = layers.map { if (it.id == layer.id) layer else it })

    /** Copy placed right above the original, with a fresh id. */
    fun duplicate(id: String, newId: String = nextId()): EternoScene {
        val index = layers.indexOfFirst { it.id == id }
        if (index < 0) return this
        val source = layers[index]
        val copy = source.copy(id = newId, name = "${source.name} cópia")
        return copy(layers = layers.toMutableList().apply { add(index + 1, copy) })
    }

    /** Moves a layer to [toIndex] (0 = bottom), clamped to the list. */
    fun move(id: String, toIndex: Int): EternoScene {
        val index = layers.indexOfFirst { it.id == id }
        if (index < 0) return this
        val list = layers.toMutableList()
        val layer = list.removeAt(index)
        list.add(toIndex.coerceIn(0, list.size), layer)
        return copy(layers = list)
    }

    /** Smallest "layer-N" id not in use. */
    fun nextId(): String {
        val used = layers.map { it.id }.toSet()
        var n = layers.size + 1
        while ("layer-$n" in used) n++
        return "layer-$n"
    }
}

/** Default parameters per layer kind. Ids are stable: they are saved in .eterno files. */
object SceneParams {
    private fun transform() = mapOf(
        "x" to SceneParam(0f, -1f, 1f),
        "y" to SceneParam(0f, -1f, 1f),
        "scale" to SceneParam(1f, 0f, 4f),
        "rotation" to SceneParam(0f, -360f, 360f),
        "opacity" to SceneParam(1f, 0f, 1f)
    )

    fun defaults(kind: SceneLayerKind): Map<String, SceneParam> = transform() + when (kind) {
        SceneLayerKind.SPECTRUM -> mapOf(
            "bars" to SceneParam(96f, 8f, 256f),
            "radius" to SceneParam(.3f, 0f, 1f),
            "height" to SceneParam(.5f, 0f, 2f),
            "thickness" to SceneParam(.4f, 0f, 1f),
            "hue" to SceneParam(0f, 0f, 1f),
            "saturation" to SceneParam(0f, 0f, 1f),
            "brightness" to SceneParam(1f, 0f, 1f)
        )
        SceneLayerKind.IMAGE -> mapOf(
            "size" to SceneParam(.4f, 0f, 2f)
        )
        SceneLayerKind.PARTICLES -> mapOf(
            "count" to SceneParam(80f, 0f, 600f),
            "speed" to SceneParam(.3f, 0f, 2f),
            "size" to SceneParam(.2f, 0f, 1f)
        )
        SceneLayerKind.TEXT -> mapOf(
            "size" to SceneParam(.08f, 0f, .5f),
            "glow" to SceneParam(0f, 0f, 1f)
        )
        SceneLayerKind.EFFECT -> mapOf(
            "amount" to SceneParam(.5f, 0f, 1f)
        )
    }

    fun defaultTexts(kind: SceneLayerKind): Map<String, String> = when (kind) {
        SceneLayerKind.SPECTRUM -> mapOf("shape" to SceneSpectrumShape.CIRCLE.name)
        SceneLayerKind.IMAGE -> mapOf("image" to "")
        SceneLayerKind.TEXT -> mapOf("text" to "")
        SceneLayerKind.EFFECT -> mapOf("effect" to SceneEffectType.GLOW.name)
        SceneLayerKind.PARTICLES -> emptyMap()
    }

    /** 2D camera over the whole scene; each value can react to music. */
    fun camera(): Map<String, SceneParam> = mapOf(
        "x" to SceneParam(0f, -1f, 1f),
        "y" to SceneParam(0f, -1f, 1f),
        "zoom" to SceneParam(1f, .25f, 4f),
        "rotation" to SceneParam(0f, -360f, 360f),
        "shake" to SceneParam(0f, 0f, 1f)
    )
}
