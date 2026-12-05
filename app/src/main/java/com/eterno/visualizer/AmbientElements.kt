package com.eterno.visualizer

import org.json.JSONArray
import org.json.JSONObject

/** How an element moves. All motions are seamless inside the loop (see [AmbientMotion]). */
internal enum class AmbientAnim(val label: String) {
    NONE("Parado"), PENDULUM("Pêndulo"), CHIME("Badalada"), SWAY("Balanço suave"),
    FLOAT("Flutuar"), BREATHE("Respirar"), FLICKER("Chama"),
    /** Goes round an ellipse (a circle seen in perspective), like a toy train around the tree. */
    ORBIT("Trilho em volta")
}

internal enum class AmbientLightMode(val label: String) {
    CONSTANT("Constante"), BREATHE("Respiração"), TWINKLE("Cintilar"),
    ALTERNATE("Alternar grupos"), WAVE("Onda")
}

internal enum class AmbientLightPalette(val label: String, val colors: IntArray) {
    WARM("Quente clássica", intArrayOf(0xFFFFD9A0.toInt(), 0xFFFFC07A.toInt(), 0xFFFFE6BF.toInt())),
    VINTAGE("Multicor vintage", intArrayOf(0xFFE8574A.toInt(), 0xFFF2B451.toInt(), 0xFF5DBB86.toInt(),
        0xFF5B9BE0.toInt(), 0xFFF3E6C8.toInt())),
    CANDLE("Vela", intArrayOf(0xFFFFB45E.toInt(), 0xFFFF9A47.toInt())),
    ICE("Gelo", intArrayOf(0xFFDDEBFF.toInt(), 0xFFB9D6FF.toInt()))
}

internal enum class AmbientParticleKind(val label: String) {
    SNOW_FAR("Neve distante"), SNOW("Neve"), SNOW_NEAR("Neve próxima"), SNOW_WIND("Neve com vento"),
    BLIZZARD("Tempestade"), GOLD_DUST("Poeira dourada"), EMBERS("Brasas"), BOKEH("Bokeh"),
    STARS("Estrelas"), SPARKLES("Brilhos"),
    /** Snow swirling inside a glass globe: stays in the circle inscribed in the layer's area. */
    GLOBE_SNOW("Neve do globo")
}

/** Depth plane: drawn behind the scene, between scene and text, or in front of everything. */
internal enum class AmbientDepth(val label: String, val scale: Float, val speed: Float, val alpha: Float) {
    BACK("Traseira", .7f, .6f, .75f), MID("Intermediária", 1f, 1f, .9f), FRONT("Frontal", 1.7f, 1.6f, 1f)
}

internal data class AmbientElement(
    val id: String,
    val name: String,
    /** "builtin:<name>" (bundled PNG), "proc:fire" (procedural), or a content:// image. */
    val asset: String,
    /** Pivot position, fractions of the design width/height. */
    val x: Float, val y: Float,
    /** Sprite height as a fraction of the design height. */
    val scale: Float,
    val rotation: Float = 0f,
    val opacity: Float = 1f,
    val flip: Boolean = false,
    /** Pivot inside the sprite (0..1). Bells hang from the top: (0.5, 0.03). */
    val pivotX: Float = .5f, val pivotY: Float = .5f,
    val anim: AmbientAnim = AmbientAnim.NONE,
    val animAmount: Float = 1f,
    val animSpeed: Float = 1f,
    val animPhase: Float = 0f,
    /** Warm moving glint on metal/glass (bells, baubles), 0..1. */
    val glint: Float = 0f,
    /** Soft drop shadow, 0..1. */
    val shadow: Float = 0f,
    /** ARGB multiply tint, 0 = none. */
    val tint: Int = 0,
    /** Soft fade of the image edges into the scene (photos without a cut-out), 0..1. */
    val fade: Float = 0f,
    /** ORBIT radii as fractions of the design width / height (x, y = centre of the track). */
    val orbitRx: Float = 0f, val orbitRy: Float = 0f,
    /** Smoke puffs from a chimney (toy locomotive), 0..1. */
    val smoke: Float = 0f,
    /** Drawn in depth order with the other depth-sorted elements (by the current base line). */
    val ysort: Boolean = false,
    /** Drawn after the middle particles (glass in front of the snow inside a globe). */
    val front: Boolean = false,
    val visible: Boolean = true,
    val locked: Boolean = false
)

internal data class AmbientLights(
    val id: String,
    val name: String,
    /** Light centres, alternating x,y fractions of the design size. */
    val points: FloatArray,
    val radius: Float = 7f,
    val mode: AmbientLightMode = AmbientLightMode.TWINKLE,
    val palette: AmbientLightPalette = AmbientLightPalette.WARM,
    val intensity: Float = .85f,
    val speed: Float = 1f,
    val seed: Int = 1,
    val visible: Boolean = true
) {
    val count: Int get() = points.size / 2
    override fun equals(other: Any?): Boolean = other is AmbientLights && id == other.id && name == other.name &&
        points.contentEquals(other.points) && radius == other.radius && mode == other.mode &&
        palette == other.palette && intensity == other.intensity && speed == other.speed &&
        seed == other.seed && visible == other.visible
    override fun hashCode(): Int = id.hashCode() * 31 + points.contentHashCode()
}

internal data class AmbientParticleLayer(
    val id: String,
    val kind: AmbientParticleKind,
    val depth: AmbientDepth = AmbientDepth.MID,
    val density: Int = 80,
    val speed: Float = 1f,
    val sizeMin: Float = 1.5f,
    val sizeMax: Float = 4f,
    val wind: Float = 0f,
    val turbulence: Float = .5f,
    val opacity: Float = .8f,
    val color: Int = 0xFFFFF8EE.toInt(),
    /** Defocus 0..1: soft discs instead of crisp dots. */
    val blur: Float = 0f,
    val seed: Int = 7,
    /** Emission band x0,y0,x1,y1 (fractions). Embers stay inside the fireplace, stars in the sky. */
    val area: FloatArray = floatArrayOf(0f, 0f, 1f, 1f),
    val visible: Boolean = true
) {
    override fun equals(other: Any?): Boolean = other is AmbientParticleLayer && id == other.id &&
        kind == other.kind && depth == other.depth && density == other.density && speed == other.speed &&
        sizeMin == other.sizeMin && sizeMax == other.sizeMax && wind == other.wind &&
        turbulence == other.turbulence && opacity == other.opacity && color == other.color &&
        blur == other.blur && seed == other.seed && area.contentEquals(other.area) && visible == other.visible
    override fun hashCode(): Int = id.hashCode() * 31 + kind.hashCode() * 7 + seed
}

/** JSON for the composition lists stored inside [AmbientConfig] (format v2). */
internal object AmbientCompositionJson {
    const val MAX_ELEMENTS = 48
    const val MAX_LIGHT_SETS = 12
    const val MAX_PARTICLE_LAYERS = 6
    const val MAX_PARTICLES = 320

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: fallback
    private fun JSONObject.f(key: String, def: Float, lo: Float, hi: Float): Float =
        optDouble(key, def.toDouble()).toFloat().let { if (it.isFinite()) it.coerceIn(lo, hi) else def }
    private fun floats(a: FloatArray) = JSONArray().apply { a.forEach { put(it.toDouble()) } }
    private fun readFloats(a: JSONArray?, max: Int, lo: Float, hi: Float): FloatArray? {
        if (a == null) return null
        val n = minOf(a.length(), max)
        return FloatArray(n) { i -> a.optDouble(i, 0.0).toFloat().let { if (it.isFinite()) it.coerceIn(lo, hi) else 0f } }
    }

    fun elements(list: List<AmbientElement>) = JSONArray().apply {
        list.forEach { e -> put(JSONObject().apply {
            put("id", e.id); put("name", e.name); put("asset", e.asset)
            put("x", e.x.toDouble()); put("y", e.y.toDouble()); put("scale", e.scale.toDouble())
            put("rotation", e.rotation.toDouble()); put("opacity", e.opacity.toDouble()); put("flip", e.flip)
            put("pivotX", e.pivotX.toDouble()); put("pivotY", e.pivotY.toDouble())
            put("anim", e.anim.name); put("animAmount", e.animAmount.toDouble())
            put("animSpeed", e.animSpeed.toDouble()); put("animPhase", e.animPhase.toDouble())
            put("glint", e.glint.toDouble()); put("shadow", e.shadow.toDouble()); put("tint", e.tint)
            put("fade", e.fade.toDouble()); put("visible", e.visible)
            put("orbitRx", e.orbitRx.toDouble()); put("orbitRy", e.orbitRy.toDouble()); put("smoke", e.smoke.toDouble())
            put("ysort", e.ysort); put("front", e.front); put("locked", e.locked)
        }) }
    }

    fun readElements(a: JSONArray?): List<AmbientElement> {
        if (a == null) return emptyList()
        val out = ArrayList<AmbientElement>()
        val ids = HashSet<String>()
        for (i in 0 until minOf(a.length(), MAX_ELEMENTS)) {
            val o = a.optJSONObject(i) ?: continue
            val asset = o.optString("asset").take(512)
            if (asset.isBlank()) continue
            var id = o.optString("id").take(40).ifBlank { "el-$i" }
            while (!ids.add(id)) id += "+"
            out += AmbientElement(
                id = id, name = o.optString("name").take(60).ifBlank { "Elemento" }, asset = asset,
                x = o.f("x", .5f, -.5f, 1.5f), y = o.f("y", .5f, -.5f, 1.5f), scale = o.f("scale", .3f, .01f, 2f),
                rotation = o.f("rotation", 0f, -360f, 360f), opacity = o.f("opacity", 1f, 0f, 1f),
                flip = o.optBoolean("flip", false),
                pivotX = o.f("pivotX", .5f, 0f, 1f), pivotY = o.f("pivotY", .5f, 0f, 1f),
                anim = enumOr(o.optString("anim"), AmbientAnim.NONE), animAmount = o.f("animAmount", 1f, 0f, 2f),
                animSpeed = o.f("animSpeed", 1f, .1f, 3f), animPhase = o.f("animPhase", 0f, -10f, 10f),
                glint = o.f("glint", 0f, 0f, 1f), shadow = o.f("shadow", 0f, 0f, 1f), tint = o.optInt("tint", 0),
                fade = o.f("fade", 0f, 0f, 1f),
                orbitRx = o.f("orbitRx", 0f, 0f, .6f), orbitRy = o.f("orbitRy", 0f, 0f, .6f), smoke = o.f("smoke", 0f, 0f, 1f),
                ysort = o.optBoolean("ysort", false), front = o.optBoolean("front", false),
                visible = o.optBoolean("visible", true), locked = o.optBoolean("locked", false)
            )
        }
        return out
    }

    fun lights(list: List<AmbientLights>) = JSONArray().apply {
        list.forEach { l -> put(JSONObject().apply {
            put("id", l.id); put("name", l.name); put("points", floats(l.points)); put("radius", l.radius.toDouble())
            put("mode", l.mode.name); put("palette", l.palette.name); put("intensity", l.intensity.toDouble())
            put("speed", l.speed.toDouble()); put("seed", l.seed); put("visible", l.visible)
        }) }
    }

    fun readLights(a: JSONArray?): List<AmbientLights> {
        if (a == null) return emptyList()
        val out = ArrayList<AmbientLights>()
        for (i in 0 until minOf(a.length(), MAX_LIGHT_SETS)) {
            val o = a.optJSONObject(i) ?: continue
            val pts = readFloats(o.optJSONArray("points"), 400, -.5f, 1.5f) ?: continue
            if (pts.size < 2) continue
            out += AmbientLights(
                id = o.optString("id").take(40).ifBlank { "lights-$i" }, name = o.optString("name").take(60).ifBlank { "Luzes" },
                points = if (pts.size % 2 == 0) pts else pts.copyOf(pts.size - 1),
                radius = o.f("radius", 7f, 1f, 160f), mode = enumOr(o.optString("mode"), AmbientLightMode.TWINKLE),
                palette = enumOr(o.optString("palette"), AmbientLightPalette.WARM), intensity = o.f("intensity", .85f, 0f, 1.5f),
                speed = o.f("speed", 1f, .1f, 3f), seed = o.optInt("seed", 1), visible = o.optBoolean("visible", true)
            )
        }
        return out
    }

    fun particles(list: List<AmbientParticleLayer>) = JSONArray().apply {
        list.forEach { p -> put(JSONObject().apply {
            put("id", p.id); put("kind", p.kind.name); put("depth", p.depth.name); put("density", p.density)
            put("speed", p.speed.toDouble()); put("sizeMin", p.sizeMin.toDouble()); put("sizeMax", p.sizeMax.toDouble())
            put("wind", p.wind.toDouble()); put("turbulence", p.turbulence.toDouble()); put("opacity", p.opacity.toDouble())
            put("color", p.color); put("blur", p.blur.toDouble()); put("seed", p.seed); put("area", floats(p.area))
            put("visible", p.visible)
        }) }
    }

    fun readParticles(a: JSONArray?): List<AmbientParticleLayer> {
        if (a == null) return emptyList()
        val out = ArrayList<AmbientParticleLayer>()
        for (i in 0 until minOf(a.length(), MAX_PARTICLE_LAYERS)) {
            val o = a.optJSONObject(i) ?: continue
            val kind = AmbientParticleKind.values().firstOrNull { it.name == o.optString("kind") } ?: continue
            val area = readFloats(o.optJSONArray("area"), 4, -.2f, 1.2f)?.takeIf { it.size == 4 } ?: floatArrayOf(0f, 0f, 1f, 1f)
            val sMin = o.f("sizeMin", 1.5f, .3f, 60f)
            out += AmbientParticleLayer(
                id = o.optString("id").take(40).ifBlank { "particles-$i" }, kind = kind,
                depth = enumOr(o.optString("depth"), AmbientDepth.MID), density = o.optInt("density", 80).coerceIn(0, MAX_PARTICLES),
                speed = o.f("speed", 1f, .05f, 3f), sizeMin = sMin, sizeMax = o.f("sizeMax", 4f, sMin, 80f),
                wind = o.f("wind", 0f, -2f, 2f), turbulence = o.f("turbulence", .5f, 0f, 2f), opacity = o.f("opacity", .8f, 0f, 1f),
                color = o.optInt("color", 0xFFFFF8EE.toInt()), blur = o.f("blur", 0f, 0f, 1f), seed = o.optInt("seed", 7),
                area = area, visible = o.optBoolean("visible", true)
            )
        }
        return out
    }
}

/** Pure editing operations on a composition (used by the editor; unit-tested). */
internal object AmbientEdit {
    /** Bundled sprites offered by "Adicionar elemento": asset name to label, default size and pivot. */
    data class Library(val asset: String, val label: String, val scale: Float, val pivotY: Float, val anim: AmbientAnim = AmbientAnim.NONE)
    val LIBRARY = listOf(
        Library("santa", "Papai Noel", .7f, 1f), Library("bell", "Sino", .2f, .05f, AmbientAnim.PENDULUM),
        Library("bow", "Laço", .13f, .37f, AmbientAnim.SWAY), Library("bauble", "Bola", .11f, .04f, AmbientAnim.PENDULUM),
        Library("gifts", "Presentes", .2f, 1f), Library("garland", "Guirlanda", .28f, 0f), Library("tree", "Árvore", .7f, .87f),
        Library("star", "Estrela", .08f, .5f, AmbientAnim.BREATHE), Library("stocking", "Meia", .16f, .03f, AmbientAnim.SWAY),
        Library("candle", "Vela", .12f, .98f), Library("lamp", "Poste", .4f, 1f), Library("fireplace", "Lareira", .6f, 1f),
        Library("logs", "Lenha", .08f, .8f)
    )

    fun uniqueId(base: String, taken: Collection<String>): String {
        if (base !in taken) return base
        var n = 2
        while ("$base-$n" in taken) n++
        return "$base-$n"
    }

    fun add(cfg: AmbientConfig, item: Library): AmbientConfig {
        if (cfg.elements.size >= AmbientCompositionJson.MAX_ELEMENTS) return cfg
        val id = uniqueId(item.asset, cfg.elements.map { it.id })
        return cfg.copy(elements = cfg.elements + AmbientElement(id, item.label, "builtin:" + item.asset, .5f,
            if (item.pivotY >= .9f) .95f else .4f, item.scale, pivotY = item.pivotY, anim = item.anim,
            glint = if (item.anim == AmbientAnim.PENDULUM) .6f else 0f))
    }

    fun addImage(cfg: AmbientConfig, uri: String): AmbientConfig {
        if (cfg.elements.size >= AmbientCompositionJson.MAX_ELEMENTS) return cfg
        val id = uniqueId("image", cfg.elements.map { it.id })
        return cfg.copy(elements = cfg.elements + AmbientElement(id, "Imagem", uri, .5f, .5f, .35f))
    }

    /** Puts [uri] in the artist photo slot (adds the slot on the right when the template has none). */
    fun setArtistPhoto(cfg: AmbientConfig, uri: String): AmbientConfig {
        val id = AmbientChristmas.ARTIST_PHOTO
        if (cfg.elements.any { it.id == id }) return cfg.copy(elements = cfg.elements.map { if (it.id == id) it.copy(asset = uri, visible = true) else it })
        if (cfg.elements.size >= AmbientCompositionJson.MAX_ELEMENTS) return cfg
        val photo = AmbientElement(id, "Foto do artista", uri, .765f, 1f, .96f, pivotX = .5f, pivotY = 1f, fade = .6f)
        return cfg.copy(elements = listOf(photo) + cfg.elements) // behind the decorations
    }

    fun duplicate(cfg: AmbientConfig, id: String): AmbientConfig {
        val i = cfg.elements.indexOfFirst { it.id == id }
        if (i < 0 || cfg.elements.size >= AmbientCompositionJson.MAX_ELEMENTS) return cfg
        val e = cfg.elements[i]
        val copy = e.copy(id = uniqueId(e.id, cfg.elements.map { it.id }), name = e.name + " cópia",
            x = (e.x + .04f).coerceAtMost(1.2f), animPhase = e.animPhase + .9f, locked = false)
        return cfg.copy(elements = cfg.elements.toMutableList().apply { add(i + 1, copy) })
    }

    fun remove(cfg: AmbientConfig, id: String) = cfg.copy(elements = cfg.elements.filterNot { it.id == id })

    /** Moves an element one step towards the front (+1) or the back (-1). */
    fun move(cfg: AmbientConfig, id: String, delta: Int): AmbientConfig {
        val i = cfg.elements.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in cfg.elements.indices) return cfg
        val list = cfg.elements.toMutableList(); val e = list.removeAt(i); list.add(j, e)
        return cfg.copy(elements = list)
    }

    fun replace(cfg: AmbientConfig, e: AmbientElement) = cfg.copy(elements = cfg.elements.map { if (it.id == e.id) e else it })
    fun replace(cfg: AmbientConfig, l: AmbientLights) = cfg.copy(lights = cfg.lights.map { if (it.id == l.id) l else it })
    fun replace(cfg: AmbientConfig, p: AmbientParticleLayer) =
        cfg.copy(particleLayers = cfg.particleLayers.map { if (it.id == p.id) p else it })

    fun addParticles(cfg: AmbientConfig, kind: AmbientParticleKind): AmbientConfig {
        if (cfg.particleLayers.size >= AmbientCompositionJson.MAX_PARTICLE_LAYERS) return cfg
        val id = uniqueId(kind.name.lowercase(), cfg.particleLayers.map { it.id })
        val seed = 100 + cfg.particleLayers.size * 17
        return cfg.copy(particleLayers = cfg.particleLayers + AmbientParticleLayer(id, kind, seed = seed))
    }
    fun removeParticles(cfg: AmbientConfig, id: String) = cfg.copy(particleLayers = cfg.particleLayers.filterNot { it.id == id })
}
