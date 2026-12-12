package com.eterno.visualizer

import org.json.JSONObject

/**
 * 1.67.0: a second background world for the chorus. It crossfades in as the chorus
 * starts and out as it ends; particles, logo, beat and fade stay those of the main
 * background (only the look of the backdrop changes).
 */
data class LyricSectionBg(
    val enabled: Boolean = false,
    val background: LyricBackground = LyricBackground(mode = LyricBackgroundMode.PLASMA,
        color1 = 0xFF120B2E.toInt(), color2 = 0xFFE0389E.toInt(), color3 = 0xFF22D3EE.toInt()),
    /** Crossfade time, seconds. */
    val fadeSec: Float = .8f,
) {
    val active: Boolean get() = enabled

    fun sanitized() = copy(background = background.sanitized().copy(particles = emptyList(), logo = LyricLogo(),
        beat = BgBeat(), fade = LyricFade()), fadeSec = if (fadeSec.isFinite()) fadeSec.coerceIn(MIN_FADE, MAX_FADE) else .8f)

    fun toJson(): JSONObject = JSONObject().apply {
        put("on", enabled); put("bg", background.toJson()); put("fade", fadeSec.toDouble())
    }

    companion object {
        const val MIN_FADE = .1f
        const val MAX_FADE = 3f

        fun fromJson(j: JSONObject?): LyricSectionBg {
            if (j == null) return LyricSectionBg()
            val d = LyricSectionBg()
            return LyricSectionBg(j.optBoolean("on", false),
                j.optJSONObject("bg")?.let { LyricBackground.fromJson(it) } ?: d.background,
                j.optDouble("fade", d.fadeSec.toDouble()).toFloat()).sanitized()
        }
    }
}

/** Shared timing of the chorus-driven effects (pure; preview and export agree). */
internal object LyricSectionMath {
    /**
     * How much of the chorus effect shows at [timeMs] (0..1): it finishes coming in as a
     * chorus run of [spans] (start, end pairs) starts and starts leaving as the run ends,
     * over [rampMs], with a smoothstep.
     */
    fun amount(spans: LongArray, timeMs: Long, rampMs: Float): Float {
        val ramp = rampMs.coerceAtLeast(1f)
        var best = 0f
        var k = 0
        while (k + 1 < spans.size) {
            val inT = ((timeMs - (spans[k] - ramp)) / ramp).coerceIn(0f, 1f)
            val outT = ((spans[k + 1] + ramp - timeMs) / ramp).coerceIn(0f, 1f)
            val x = minOf(inT, outT)
            best = maxOf(best, x * x * (3f - 2f * x))
            k += 2
        }
        return best
    }

    /** Clip pre-roll before a swap: the hidden background starts decoding this early. */
    const val WARM_MS = 700L

    /**
     * True shortly before and during a crossfade of [spans] (ramp [rampMs]), when the
     * background about to show should already be decoding.
     */
    fun nearSwap(spans: LongArray, timeMs: Long, rampMs: Float): Boolean {
        val ramp = rampMs.coerceAtLeast(1f).toLong()
        var k = 0
        while (k + 1 < spans.size) {
            if (timeMs in (spans[k] - ramp - WARM_MS)..spans[k] || timeMs in (spans[k + 1] - WARM_MS)..(spans[k + 1] + ramp)) return true
            k += 2
        }
        return false
    }
}
