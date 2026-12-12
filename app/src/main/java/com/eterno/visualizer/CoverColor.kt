package com.eterno.visualizer

import kotlin.math.floor

/** Where the colour change applies (1.36.0). */
enum class CoverTintTarget(val label: String, val subtitle: String) {
    ORIGINAL("Original", "As cores como estão, sem mudança"),
    BACKGROUND("Fundo", "Só o fundo muda de cor; a capa fica original"),
    COVER("Capa", "Só a capa muda de cor; o fundo fica original"),
    BOTH("Fundo e capa", "O fundo e a capa na mesma cor; efeitos e textos originais"),
    ALL("Geral", "A imagem inteira na mesma cor: fundo, capa, efeitos e textos")
}

internal object CoverTint {
    /** Background, cover (0/1) for the stage pass; ALL goes to the POST instead. */
    fun stageTargets(c: CoverStageControls, out: FloatArray) {
        val on = c.tintAmount > 0f
        out[0] = if (on && (c.tintTarget == CoverTintTarget.BACKGROUND || c.tintTarget == CoverTintTarget.BOTH)) 1f else 0f
        out[1] = if (on && (c.tintTarget == CoverTintTarget.COVER || c.tintTarget == CoverTintTarget.BOTH)) 1f else 0f
    }

    fun general(c: CoverStageControls) = c.tintTarget == CoverTintTarget.ALL && c.tintAmount > 0f
}

/**
 * The light passing over the cover (1.36.0). Its position is a phase that only
 * moves forward: a steady pass, plus (when it reacts to the beat) a little extra
 * travel eased in after each kick. A pure function of the media time and the
 * analysed kicks, so the preview and the MP4 match, and it never runs backwards.
 */
internal class CoverSheenTrack private constructor(
    private val timesUs: LongArray,
    private val gains: FloatArray,
    /** Sum of the gains of kicks 0 until i. */
    private val prefix: FloatArray
) {
    /** Passes since the start (unbounded, never decreasing in time). */
    fun phase(timeUs: Long, react: Boolean): Double {
        val t = timeUs.coerceAtLeast(0L) / 1_000_000.0
        var p = t / PERIOD_SEC
        if (!react || timesUs.isEmpty()) return p
        val windowUs = (EASE_SEC * 1_000_000).toLong()
        // Kicks whose push has fully landed count whole; the last few count in part.
        val last = MusicEventBus.floor(timesUs, timeUs)
        if (last < 0) return p
        val done = MusicEventBus.floor(timesUs, timeUs - windowUs)
        var extra = if (done >= 0) prefix[done + 1].toDouble() else 0.0
        for (i in done + 1..last) {
            val k = ((timeUs - timesUs[i]) / windowUs.toDouble()).coerceIn(0.0, 1.0)
            extra += gains[i] * k * k * (3 - 2 * k)
        }
        p += BOOST * extra
        return p
    }

    /** Position of the band, 0..1 across the cover. */
    fun position(timeUs: Long, react: Boolean): Float {
        val p = phase(timeUs, react)
        return (p - floor(p)).toFloat()
    }

    companion object {
        const val PERIOD_SEC = 6.5
        /** Extra passes per full-strength kick. */
        const val BOOST = .10
        const val EASE_SEC = .45

        val EMPTY = CoverSheenTrack(LongArray(0), FloatArray(0), FloatArray(1))

        fun from(hits: CoverShakeHits): CoverSheenTrack {
            val n = hits.size
            val prefix = FloatArray(n + 1)
            for (i in 0 until n) prefix[i + 1] = prefix[i] + hits.gains[i]
            return CoverSheenTrack(hits.timesUs.copyOf(), hits.gains.copyOf(), prefix)
        }

        fun build(bus: MusicEventBus?): CoverSheenTrack =
            if (bus == null) EMPTY else from(CoverShakeHits.build(bus, CoverShakeTrigger.KICK, 0f, 1))
    }
}
