package com.eterno.visualizer

import kotlin.math.exp

/**
 * Item 526: flash on the beat with a comfort limit. Only medium/strong kicks
 * flash, and never more than ~3 per second (WCAG 2.3.1 general flash threshold),
 * so dense rolls never strobe. Pure and deterministic: preview and export agree.
 */
internal class FlashPlan(val timesUs: LongArray, val strengths: FloatArray) {
    /** 1 during the first [holdMs] after a planned hit, else 0 (impact frames). */
    fun held(timeUs: Long, holdMs: Float): Float {
        if (timesUs.isEmpty() || timeUs < timesUs[0]) return 0f
        var lo = 0; var hi = timesUs.size - 1
        while (lo < hi) { val mid = (lo + hi + 1) / 2; if (timesUs[mid] <= timeUs) lo = mid else hi = mid - 1 }
        return if ((timeUs - timesUs[lo]) / 1000f < holdMs) 1f else 0f
    }

    /** 0..1 flash amount at [timeUs]: instant, then ~120 ms decay. */
    fun sample(timeUs: Long): Float {
        if (timesUs.isEmpty()) return 0f
        var lo = 0; var hi = timesUs.size - 1
        if (timeUs < timesUs[0]) return 0f
        while (lo < hi) { val mid = (lo + hi + 1) / 2; if (timesUs[mid] <= timeUs) lo = mid else hi = mid - 1 }
        val ageMs = (timeUs - timesUs[lo]) / 1000f
        if (ageMs > 600f) return 0f
        return strengths[lo] * exp(-ageMs / 120f)
    }

    companion object {
        const val MIN_GAP_US = 350_000L
        const val MIN_STRENGTH = .5f
        /** Hard ceiling on how white the screen may get, whatever the setting. */
        const val COMFORT_MAX = .45f

        fun from(kickTimesUs: LongArray, kickStrengths: FloatArray): FlashPlan {
            val t = ArrayList<Long>()
            val s = ArrayList<Float>()
            var last = Long.MIN_VALUE / 2
            for (i in kickTimesUs.indices) {
                val strength = kickStrengths.getOrElse(i) { 0f }
                if (strength < MIN_STRENGTH) continue
                if (kickTimesUs[i] - last < MIN_GAP_US) continue
                t.add(kickTimesUs[i]); s.add(strength)
                last = kickTimesUs[i]
            }
            return FlashPlan(t.toLongArray(), s.toFloatArray())
        }
        val EMPTY = FlashPlan(LongArray(0), FloatArray(0))

        /** Item 528 impact frames: only the hardest kicks, at most one per 1.5 s. */
        const val IMPACT_MIN_GAP_US = 1_500_000L
        const val IMPACT_MIN_STRENGTH = .85f
        /** Impact lasts ~2 frames at 30 fps. */
        const val IMPACT_HOLD_MS = 60f

        fun impacts(kickTimesUs: LongArray, kickStrengths: FloatArray): FlashPlan {
            val t = ArrayList<Long>(); val s = ArrayList<Float>()
            var last = Long.MIN_VALUE / 2
            for (i in kickTimesUs.indices) {
                val strength = kickStrengths.getOrElse(i) { 0f }
                if (strength < IMPACT_MIN_STRENGTH || kickTimesUs[i] - last < IMPACT_MIN_GAP_US) continue
                t.add(kickTimesUs[i]); s.add(strength); last = kickTimesUs[i]
            }
            return FlashPlan(t.toLongArray(), s.toFloatArray())
        }
    }
}
