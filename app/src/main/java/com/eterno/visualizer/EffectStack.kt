package com.eterno.visualizer

import org.json.JSONArray
import org.json.JSONObject

/** Item 540: the effects of the GPU templates, each with on/off, solo and its own amount. */
enum class StackEffect(val label: String, val maxLevel: Float = EffectStack.MAX_LEVEL,
                       /** Its amount lives in the effect's own setting (one value, two places). */
                       val ownAmount: Boolean = false) {
    SHAKE("Tranco da câmera"),
    ZOOM("Zoom no kick"),
    SPLIT("RGB split"),
    MOTION_BLUR("Motion blur"),
    FLASH("Flash no beat", ownAmount = true),        // amount = beatFlash
    IMPACT("Quadro de impacto", maxLevel = 1f),      // strength of the inverted frame, 0..100%
    SPARKS("Faíscas", ownAmount = true),             // amount = sparkDensity
}

data class EffectStack(
    val levels: Map<StackEffect, Float> = emptyMap(),
    val muted: Set<StackEffect> = emptySet(),
    val solo: StackEffect? = null,
) {
    fun level(e: StackEffect): Float = (levels[e] ?: 1f).coerceAtMost(e.maxLevel)

    /** What the renderer multiplies the effect by: solo wins, then mute, then the amount. */
    fun gain(e: StackEffect): Float = when {
        !active(e) -> 0f
        e.ownAmount -> 1f   // the amount is applied by the effect's own setting
        else -> level(e)
    }

    /** True when the stack changes what the camera preset alone would show. */
    fun cameraCustomized(): Boolean = solo != null ||
        listOf(StackEffect.SHAKE, StackEffect.ZOOM, StackEffect.SPLIT, StackEffect.MOTION_BLUR)
            .any { it in muted || kotlin.math.abs(level(it) - 1f) > 1e-3f }

    /** On/off after solo and mute. */
    fun active(e: StackEffect): Boolean = if (solo != null) e == solo else e !in muted

    fun withLevel(e: StackEffect, v: Float) = copy(levels = levels + (e to v.coerceIn(0f, e.maxLevel)))
    fun withMuted(e: StackEffect, on: Boolean) = copy(muted = if (on) muted + e else muted - e)
    fun toggleSolo(e: StackEffect) = copy(solo = if (solo == e) null else e)

    fun toJson(): JSONObject = JSONObject().apply {
        put("levels", JSONObject().apply { levels.forEach { (k, v) -> put(k.name, v.toDouble()) } })
        put("muted", JSONArray().apply { muted.forEach { put(it.name) } })
        solo?.let { put("solo", it.name) }
    }

    companion object {
        const val MAX_LEVEL = 2f
        private fun parse(name: String?) = StackEffect.values().firstOrNull { it.name == name }

        fun fromJson(json: JSONObject?): EffectStack {
            if (json == null) return EffectStack()
            val levels = HashMap<StackEffect, Float>()
            json.optJSONObject("levels")?.let { o ->
                o.keys().forEach { k -> parse(k)?.let { levels[it] = o.optDouble(k, 1.0).toFloat().coerceIn(0f, MAX_LEVEL) } }
            }
            val muted = HashSet<StackEffect>()
            json.optJSONArray("muted")?.let { a -> for (i in 0 until a.length()) parse(a.optString(i))?.let { muted.add(it) } }
            return EffectStack(levels, muted, parse(json.optString("solo", "")))
        }
    }
}

/** Phase 3: parses a typed slider value (percent or plain), clamped to the slider's range. */
internal object CompactLevelInput {
    fun parse(text: String, percent: Boolean, range: ClosedFloatingPointRange<Float>): Float? {
        val v = text.trim().removeSuffix("%").trim().replace(',', '.').toFloatOrNull() ?: return null
        if (!v.isFinite()) return null
        return (if (percent) v / 100f else v).coerceIn(range.start, range.endInclusive)
    }
}
