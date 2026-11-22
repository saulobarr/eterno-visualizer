package com.eterno.visualizer

import org.json.JSONArray
import org.json.JSONObject

/**
 * Etapa 1 — keyframes for global parameters (one system for every animatable
 * property). Stateless: the value at any time is computed from the keys, so
 * seek, preview and export give the same frame.
 *
 * Order (spec): base value → keyframes → BeatSync modulation (inside the
 * renderer) → limits.
 */
/**
 * Cubic bezier easing from (0,0) to (1,1) with two handles. X handles are kept in 0..1
 * so time never runs backwards; Y may overshoot (a spring curve).
 */
data class Bezier(val x1: Float, val y1: Float, val x2: Float, val y2: Float) {
    fun sanitized(): Bezier = Bezier(
        x1.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
        y1.takeIf { it.isFinite() }?.coerceIn(-1f, 2f) ?: 0f,
        x2.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f,
        y2.takeIf { it.isFinite() }?.coerceIn(-1f, 2f) ?: 1f,
    )

    /** Progress at fraction [t] of the segment: solve x(s)=t by bisection, then read y(s). */
    fun at(t: Float): Float {
        val c = sanitized()
        val x = t.coerceIn(0f, 1f)
        if (x <= 0f) return 0f
        if (x >= 1f) return 1f
        var lo = 0f
        var hi = 1f
        repeat(24) {
            val mid = (lo + hi) * 0.5f
            if (c.bx(mid) < x) lo = mid else hi = mid
        }
        return c.by((lo + hi) * 0.5f)
    }

    internal fun bx(s: Float): Float = 3f * (1f - s) * (1f - s) * s * x1 + 3f * (1f - s) * s * s * x2 + s * s * s
    internal fun by(s: Float): Float = 3f * (1f - s) * (1f - s) * s * y1 + 3f * (1f - s) * s * s * y2 + s * s * s
}

object CurvePresets {
    val entryExit = Bezier(0.42f, 0f, 0.58f, 1f)
    val easeIn = Bezier(0.42f, 0f, 1f, 1f)
    val easeOut = Bezier(0f, 0f, 0.58f, 1f)
    val spring = Bezier(0.34f, 1.56f, 0.64f, 1f)
    val all: List<Pair<String, Bezier>> = listOf(
        "Suave" to entryExit, "Acelerar" to easeIn, "Desacelerar" to easeOut, "Mola" to spring,
    )
}

enum class KeyEase(val label: String) {
    LINEAR("Linear"), HOLD("Constante"), SMOOTH("Suave"),
    EASE_IN("Acelerar"), EASE_OUT("Desacelerar"), OVERSHOOT("Passar e voltar"), CUSTOM("Curva");

    fun apply(t: Float): Float = when (this) {
        CUSTOM -> t
        LINEAR -> t
        HOLD -> 0f
        SMOOTH -> t * t * (3f - 2f * t)
        EASE_IN -> t * t * t
        EASE_OUT -> 1f - (1f - t) * (1f - t) * (1f - t)
        OVERSHOOT -> { val c = 1.70158f; val u = t - 1f; 1f + (c + 1f) * u * u * u + c * u * u }
    }
}

data class ParamKey(val timeMs: Long, val value: Float, val ease: KeyEase = KeyEase.SMOOTH, val bezier: Bezier? = null)

/** Stable ids: never rename an id once shipped (projects store them). */
enum class AnimatableParam(val id: String, val label: String, val min: Float, val max: Float) {
    GLOW("glow", "Brilho", 0f, 1f),
    KICK_PULSE("kickPulse", "Pulso no kick", 0f, 2f),
    SIZE("size", "Tamanho da composição", .22f, .70f),
    // Keyframes, part 2
    BARS("bars", "Bars (reação aos graves)", 0f, 1.6f),
    RAIN("rain", "Chuva", 0f, 2f),
    SMOKE("smoke", "Fumaça", 0f, 2f),
    STACK_SHAKE("stackShake", "Tranco da câmera", 0f, 2f),
    STACK_ZOOM("stackZoom", "Zoom no kick", 0f, 2f),
    STACK_SPLIT("stackSplit", "RGB split", 0f, 2f),
    STACK_BLUR("stackBlur", "Motion blur", 0f, 2f),
    // Lyrics Studio: the text block (After Effects-like keyframes on the text).
    TEXT_X("textX", "Posição horizontal", 0f, 1f),
    TEXT_Y("textY", "Posição vertical", 0f, 1f),
    TEXT_SIZE("textSize", "Tamanho do texto", .3f, 3f),
    TEXT_ROTATION("textRot", "Rotação", -45f, 45f),
    TEXT_OPACITY("textOpacity", "Opacidade do texto", 0f, 1f),
    TEXT_GLOW("textGlow", "Brilho do texto", 0f, 1.5f),
    TEXT_SPACING("textSpacing", "Espaço entre letras", -.1f, .6f),
    TEXT_SHADOW("textShadow", "Sombra", 0f, 1f),
    BG_DIM("bgDim", "Escurecer fundo", 0f, .95f);

    /** Parameters that belong to the Lyrics Studio (not shown in the spectrum editor). */
    val lyrics: Boolean get() = id.startsWith("text") || id == "bgDim"

    /** The effect-stack row this parameter drives, if any. */
    val stackEffect: StackEffect? get() = when (this) {
        STACK_SHAKE -> StackEffect.SHAKE
        STACK_ZOOM -> StackEffect.ZOOM
        STACK_SPLIT -> StackEffect.SPLIT
        STACK_BLUR -> StackEffect.MOTION_BLUR
        else -> null
    }

    fun read(s: VisualizerSettings): Float = when (this) {
        GLOW -> s.glowStrength
        KICK_PULSE -> s.crimson.kickRippleLevel
        SIZE -> s.radius
        BARS -> s.crimson.ringLevel
        RAIN -> s.crimson.particleLevel
        SMOKE -> s.crimson.atmosphereLevel
        STACK_SHAKE, STACK_ZOOM, STACK_SPLIT, STACK_BLUR -> s.effectStack.level(stackEffect!!)
        TEXT_X -> s.lyrics.style.x
        TEXT_Y -> s.lyrics.style.y
        TEXT_SIZE -> s.lyrics.style.size
        TEXT_ROTATION -> s.lyrics.style.rotation
        TEXT_OPACITY -> s.lyrics.style.opacity
        TEXT_GLOW -> s.lyrics.style.glow
        TEXT_SPACING -> s.lyrics.style.letterSpacing
        TEXT_SHADOW -> s.lyrics.style.shadowOpacity
        BG_DIM -> s.lyrics.background.dim
    }

    fun write(s: VisualizerSettings, v: Float): VisualizerSettings {
        val x = v.coerceIn(min, max)
        return when (this) {
            GLOW -> s.copy(glowStrength = x)
            KICK_PULSE -> s.copy(crimson = s.crimson.copy(kickRippleLevel = x))
            SIZE -> s.copy(radius = x)
            BARS -> s.copy(crimson = s.crimson.copy(ringLevel = x))
            RAIN -> s.copy(crimson = s.crimson.copy(particleLevel = x))
            SMOKE -> s.copy(crimson = s.crimson.copy(atmosphereLevel = x))
            STACK_SHAKE, STACK_ZOOM, STACK_SPLIT, STACK_BLUR ->
                s.copy(effectStack = s.effectStack.withLevel(stackEffect!!, x))
            TEXT_X -> s.withStyle { it.copy(x = x) }
            TEXT_Y -> s.withStyle { it.copy(y = x) }
            TEXT_SIZE -> s.withStyle { it.copy(size = x) }
            TEXT_ROTATION -> s.withStyle { it.copy(rotation = x) }
            TEXT_OPACITY -> s.withStyle { it.copy(opacity = x) }
            TEXT_GLOW -> s.withStyle { it.copy(glow = x) }
            TEXT_SPACING -> s.withStyle { it.copy(letterSpacing = x) }
            TEXT_SHADOW -> s.withStyle { it.copy(shadowOpacity = x) }
            BG_DIM -> s.copy(lyrics = s.lyrics.copy(background = s.lyrics.background.copy(dim = x)))
        }
    }

    companion object {
        fun byId(id: String) = values().firstOrNull { it.id == id }
    }
}

object Automation {
    const val MAX_KEYS = 64
    /** A key "is here" when the playhead is this close to it. */
    const val SNAP_MS = 120L

    fun valueAt(keys: List<ParamKey>, timeMs: Long): Float? {
        if (keys.isEmpty()) return null
        if (timeMs <= keys.first().timeMs) return keys.first().value
        for (i in 0 until keys.size - 1) {
            val a = keys[i]; val b = keys[i + 1]
            if (timeMs < b.timeMs) {
                val span = (b.timeMs - a.timeMs).coerceAtLeast(1L)
                val t = ((timeMs - a.timeMs).toFloat() / span).coerceIn(0f, 1f)
                val k = if (a.ease == KeyEase.CUSTOM) (a.bezier ?: CurvePresets.entryExit).at(t) else a.ease.apply(t)
                return a.value + (b.value - a.value) * k
            }
        }
        return keys.last().value
    }

    fun keyNear(keys: List<ParamKey>, timeMs: Long): ParamKey? =
        keys.minByOrNull { kotlin.math.abs(it.timeMs - timeMs) }?.takeIf { kotlin.math.abs(it.timeMs - timeMs) <= SNAP_MS }

    /** Adds or replaces the key at [timeMs] (snapping to a key that is already here). */
    fun setKey(keys: List<ParamKey>, timeMs: Long, value: Float, ease: KeyEase? = null, bezier: Bezier? = null): List<ParamKey> {
        val near = keyNear(keys, timeMs)
        val t = near?.timeMs ?: timeMs.coerceAtLeast(0L)
        val chosen = ease ?: near?.ease ?: KeyEase.SMOOTH
        val curve = if (chosen == KeyEase.CUSTOM) (bezier ?: near?.bezier ?: CurvePresets.entryExit).sanitized() else null
        val key = ParamKey(t, value, chosen, curve)
        return (keys.filterNot { it.timeMs == t } + key).sortedBy { it.timeMs }.take(MAX_KEYS)
    }

    /** The segment the playhead is in: its start key and the key that ends it. */
    fun segmentAt(keys: List<ParamKey>, timeMs: Long): Pair<ParamKey, ParamKey>? {
        val i = keys.indexOfLast { it.timeMs <= timeMs }
        if (i < 0 || i >= keys.size - 1) return null
        return keys[i] to keys[i + 1]
    }

    /**
     * Moves the key at [fromMs] to [toMs]. If another key already sits there, the moving key
     * steps 1 ms past it in the drag direction, so it can pass over a neighbour and change
     * which key comes first. Never deletes a neighbour.
     */
    fun moveKey(keys: List<ParamKey>, fromMs: Long, toMs: Long): List<ParamKey> {
        val moving = keys.firstOrNull { it.timeMs == fromMs } ?: return keys
        val dir = if (toMs >= fromMs) 1L else -1L
        var target = toMs.coerceIn(0L, 86_400_000L)
        var guard = 0
        while (keys.any { it.timeMs == target && it.timeMs != fromMs } && guard < MAX_KEYS) {
            target = (target + dir).coerceIn(0L, 86_400_000L)
            guard++
        }
        if (keys.any { it.timeMs == target && it.timeMs != fromMs }) return keys
        return (keys.filterNot { it.timeMs == fromMs } + moving.copy(timeMs = target)).sortedBy { it.timeMs }
    }

    fun removeKeyAt(keys: List<ParamKey>, timeMs: Long): List<ParamKey> = keys.filterNot { it.timeMs == timeMs }

    fun previousKeyTimeOf(keys: List<ParamKey>, timeMs: Long): Long? =
        keys.lastOrNull { it.timeMs < timeMs - 1L }?.timeMs

    fun nextKeyTimeOf(keys: List<ParamKey>, timeMs: Long): Long? =
        keys.firstOrNull { it.timeMs > timeMs + 1L }?.timeMs

    fun removeKey(keys: List<ParamKey>, timeMs: Long): List<ParamKey> {
        val near = keyNear(keys, timeMs) ?: return keys
        return keys.filterNot { it.timeMs == near.timeMs }
    }

    fun sanitize(map: Map<String, List<ParamKey>>): Map<String, List<ParamKey>> =
        map.filterKeys { AnimatableParam.byId(it) != null }.mapValues { (id, keys) ->
            val p = AnimatableParam.byId(id)!!
            keys.filter { it.timeMs in 0..86_400_000L && it.value.isFinite() }
                .map { it.copy(value = it.value.coerceIn(p.min, p.max)) }
                .sortedBy { it.timeMs }.distinctBy { it.timeMs }.take(MAX_KEYS)
        }.filterValues { it.isNotEmpty() }

    fun toJson(map: Map<String, List<ParamKey>>): JSONObject = JSONObject().apply {
        map.forEach { (id, keys) ->
            put(id, JSONArray().apply {
                keys.forEach { k ->
                    val row = JSONArray().put(k.timeMs).put(k.value.toDouble()).put(k.ease.name)
                    k.bezier?.let { b -> listOf(b.x1, b.y1, b.x2, b.y2).forEach { row.put(it.toDouble()) } }
                    put(row)
                }
            })
        }
    }

    fun fromJson(json: JSONObject?): Map<String, List<ParamKey>> {
        if (json == null) return emptyMap()
        val out = HashMap<String, List<ParamKey>>()
        json.keys().forEach { id ->
            val arr = json.optJSONArray(id) ?: return@forEach
            out[id] = (0 until arr.length()).mapNotNull { i ->
                val k = arr.optJSONArray(i) ?: return@mapNotNull null
                val bezier = if (k.length() >= 7) Bezier(k.optDouble(3).toFloat(), k.optDouble(4).toFloat(),
                    k.optDouble(5).toFloat(), k.optDouble(6).toFloat()).sanitized() else null
                ParamKey(k.optLong(0), k.optDouble(1).toFloat(),
                    KeyEase.values().firstOrNull { it.name == k.optString(2) } ?: KeyEase.SMOOTH, bezier)
            }
        }
        return sanitize(out)
    }

    fun forStack(e: StackEffect): AnimatableParam? = AnimatableParam.values().firstOrNull { it.stackEffect == e }

    /** Next key after [timeMs] across all tracks (null at the end). */
    fun nextKeyTime(map: Map<String, List<ParamKey>>, timeMs: Long): Long? =
        allKeyTimes(map).firstOrNull { it > timeMs + SNAP_MS }

    fun previousKeyTime(map: Map<String, List<ParamKey>>, timeMs: Long): Long? =
        allKeyTimes(map).lastOrNull { it < timeMs - SNAP_MS }

    /** Every key time across all tracks (for the timeline marks). */
    fun allKeyTimes(map: Map<String, List<ParamKey>>): List<Long> = map.values.flatten().map { it.timeMs }.distinct().sorted()
}

/** Lyrics text style edit that keeps the lines list (and the glyph atlas) untouched. */
private inline fun VisualizerSettings.withStyle(f: (LyricTextStyle) -> LyricTextStyle) =
    copy(lyrics = lyrics.copy(style = f(lyrics.style)))

/** Settings with every animated parameter evaluated at [timeMs]. */
fun VisualizerSettings.atTime(timeMs: Long): VisualizerSettings {
    if (automation.isEmpty()) return this
    var s = this
    for ((id, keys) in automation) {
        val p = AnimatableParam.byId(id) ?: continue
        val v = Automation.valueAt(keys, timeMs) ?: continue
        s = p.write(s, v)
    }
    return s
}
