package com.eterno.visualizer

import kotlin.math.exp

/** Film colour grades for the Cover Stage (1.35.0). [shaderValue] feeds uGrade.x. */
enum class CoverGrade(val label: String, val subtitle: String, val shaderValue: Float) {
    OFF("Sem grade", "As cores como estão", 0f),
    TEAL_ORANGE("Azul e laranja", "Sombras frias, pele e luz quentes: o visual de blockbuster", 1f),
    BLEACH("Bleach bypass", "Cor lavada e contraste duro, como filme de guerra", 2f),
    NOIR("Noir", "Preto e branco de alto contraste", 3f),
    GOLDEN("Hora dourada", "Luz quente de fim de tarde", 4f),
    NIGHT("Noite fria", "Azul escuro, como cena noturna", 5f)
}

/**
 * After Effects-style cinema layer (1.35.0): colour grade, letterbox bars,
 * anamorphic streak and a speed-ramp zoom at each new section.
 * Everything is a pure function of the media time and the analysed sections.
 */
internal object CoverCinemaFx {
    /** Each bar at 100%: the 2.39:1 frame inside 16:9 (frame-height units). */
    const val BAR_FULL = .128f
    /** Zoom added at the peak of the ramp at 100%. */
    const val RAMP_PEAK = .16f
    private const val RAMP_RISE_SEC = .09f
    private const val RAMP_FALL_SEC = .65f

    fun active(c: CoverStageControls) = (c.cineGrade != CoverGrade.OFF && c.cineGradeAmount > 0f) ||
        c.cineBars > 0f || c.cineStreak > 0f || c.cineRamp > 0f

    /** Height of each letterbox bar; with [CoverStageControls.cineBarsOpen] the drops open the frame. */
    fun barHeight(c: CoverStageControls, sections: SectionMap, timeUs: Long): Float {
        val amount = c.cineBars.coerceIn(0f, 1f)
        if (amount <= 0f) return 0f
        val open = if (c.cineBarsOpen) 1f - .8f * sections.heaviness(timeUs) else 1f
        return BAR_FULL * amount * open
    }

    /**
     * Speed ramp: a quick push-in at the start of each section that settles
     * slowly. Starts at zero on the boundary, so nothing jumps.
     */
    fun ramp(c: CoverStageControls, sections: SectionMap, timeUs: Long): Float {
        val amount = c.cineRamp.coerceIn(0f, 1f)
        if (amount <= 0f || sections.boundariesUs.isEmpty()) return 0f
        val i = MusicEventBus.floor(sections.boundariesUs, timeUs)
        if (i < 0) return 0f
        // Two close sections: the previous push keeps settling under the new one (no jump).
        var shape = shapeAt(timeUs - sections.boundariesUs[i])
        if (i > 0) shape = maxOf(shape, shapeAt(timeUs - sections.boundariesUs[i - 1]))
        // The product peaks below 1; scale so the peak reaches RAMP_PEAK.
        return RAMP_PEAK * amount * shape / RAMP_SHAPE_PEAK
    }

    private fun shapeAt(ageUs: Long): Float {
        val age = ageUs / 1_000_000f
        if (age < 0f) return 0f
        return (1f - exp(-age / RAMP_RISE_SEC)) * exp(-age / RAMP_FALL_SEC)
    }

    private val RAMP_SHAPE_PEAK: Float by lazy {
        var best = 0f
        var a = 0f
        while (a < 1f) {
            best = maxOf(best, (1f - exp(-a / RAMP_RISE_SEC)) * exp(-a / RAMP_FALL_SEC))
            a += .001f
        }
        best
    }
}
