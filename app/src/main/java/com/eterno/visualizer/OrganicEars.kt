package com.eterno.visualizer

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Feline ears: the approved Avee-style bump (default) or the organic rebuild (P0, 0.9.9.1). */
enum class FelineEarStyle(val label: String, val subtitle: String) {
    CLASSIC("Clássicas", "O formato aprovado: sobem e voltam no kick"),
    ORGANIC("Orgânicas", "Crescem em curva, se inclinam e voltam com mola"),
}

/**
 * P0 "orelhas orgânicas": the side ears are no longer a fixed-width bump that rises
 * straight out. Each kick launches an ear that
 *  1. is born low on the side of the disc, narrow,
 *  2. travels up along the circle with an underdamped spring (overshoots, settles),
 *  3. widens as it grows, with a sharper leading edge (towards the top) and a softer
 *     trailing edge, so it reads as a teardrop, not a symmetric hill,
 *  4. leans: the further out, the more the shape curves towards the top (a horn),
 *     and the tip whips a little after the hit (follow-through),
 *  5. gets pointier on strong hits,
 *  6. scales with the kick's strength (weak kick = small ear, none below the gate),
 *  7. recovers with a soft damped return, never a snap.
 * Overlapping kicks blend (soft sum of heights, height-weighted shape), so a new hit
 * during the recovery grows out of the current ear instead of jumping.
 *
 * Everything is a pure function of media time and the kick list: preview = MP4.
 * Computed once per frame on the CPU; the shader only evaluates the profile.
 */
internal object OrganicEars {
    const val LAYERS = 4
    const val STRIDE = 6
    const val SIZE = LAYERS * STRIDE

    // Output layout per layer.
    const val CENTRE = 0      // angle from the top, radians (0 = top, PI/2 = side)
    const val HEIGHT = 1      // 0..~1.15, multiplied by the ear level in the shader
    const val SIGMA_LEAD = 2  // angular half-width towards the top
    const val SIGMA_TRAIL = 3 // angular half-width towards the bottom
    const val LEAN = 4        // radians of shift per unit of normalised extension
    const val SHARP = 5       // profile exponent: 2 = round, lower = pointier

    /** Rest pose when nothing plays: ears tucked low on the side, zero height. */
    private const val REST_CENTRE = 1.42f
    private const val GATE_LO = .18f
    private const val GATE_HI = .55f
    /** Each layer follows the previous one a little later (the white/black ribbon). */
    const val LAYER_DELAY_S = .022f

    /** Kick strength after the soft gate: weak hits fade to nothing, never a step. */
    fun gated(strength: Float): Float {
        val s = strength.coerceIn(0f, 1f)
        val t = ((s - GATE_LO) / (GATE_HI - GATE_LO)).coerceIn(0f, 1f)
        return s * t * t * (3f - 2f * t)
    }

    /** Height envelope of one hit: quick attack, slow damped return, one soft rebound. */
    fun heightResponse(ageS: Float, s: Float): Float {
        if (ageS < 0f || s <= 0f) return 0f
        val tauA = .016f + .022f * (1f - s)       // strong hits arrive faster
        val tauD = .20f + .14f * s                // and linger longer
        val peakT = tauA * ln((tauA + tauD) / tauA)
        val peak = (1f - exp(-peakT / tauA)) * exp(-peakT / tauD)
        val base = (1f - exp(-ageS / tauA)) * exp(-ageS / tauD) / peak
        val rebound = 1f + .16f * sin(2f * PI.toFloat() * 4.2f * ageS) * exp(-ageS / .18f)
        return (s.pow(1.2f) * base * rebound).coerceAtLeast(0f)
    }

    /** Underdamped spring step 0 → 1 (overshoot ~10%), the ear's climb along the circle. */
    fun climb(ageS: Float): Float {
        if (ageS <= 0f) return 0f
        val w = 2f * PI.toFloat() * 3.0f
        val z = .58f
        val wd = w * sqrt(1f - z * z)
        return 1f - exp(-z * w * ageS) * (cos(wd * ageS) + (z * w / wd) * sin(wd * ageS))
    }

    /**
     * Fills [out] (size [SIZE]) for every layer.
     * [agesMs]/[strengths]: recent kicks (newest first), [count] valid entries.
     */
    fun compute(agesMs: FloatArray, strengths: FloatArray, count: Int, out: FloatArray) {
        require(out.size >= SIZE)
        for (layer in 0 until LAYERS) {
            var keep = 1f            // soft sum: 1 - Π(1 - h)
            var wSum = 0f
            var maxH = 0f
            var centre = 0f; var sLead = 0f; var sTrail = 0f; var lean = 0f; var sharp = 0f
            for (k in 0 until count.coerceAtMost(agesMs.size).coerceAtMost(strengths.size)) {
                val s = gated(strengths[k])
                if (s <= 0f) continue
                val age = agesMs[k] / 1000f - layer * LAYER_DELAY_S
                val h = heightResponse(age, s).coerceIn(0f, 1.2f)
                if (h <= 1e-4f) continue
                val q = climb(age)
                // Born low on the side, climbs to the shoulders (higher on harder hits), never
                // to the very top, where the mirrored pair would merge into one spike.
                val target = 1.18f - .26f * s
                val c = REST_CENTRE + (target - REST_CENTRE) * q
                // Born already full (founder 19/11: "mais grossas"), widens a little as it
                // climbs; teardrop: firmer lead, softer trail.
                val sigma = .20f + (.07f + .04f * s) * q.coerceIn(0f, 1.1f)
                // Horn curvature grows with the climb; the tip whips after the hit.
                val whip = .12f * s * sin(2f * PI.toFloat() * 6.5f * age) * exp(-age / .13f)
                val l = (.30f + .26f * s) * q + whip
                // Pointier on strong hits while the energy is up.
                val p = 2f - .42f * s * (1f - exp(-age / .03f)) * exp(-age / .32f)
                keep *= 1f - h.coerceAtMost(1f)
                wSum += h
                maxH = max(maxH, h)
                centre += c * h; sLead += sigma * .78f * h; sTrail += sigma * 1.35f * h
                lean += l * h; sharp += p * h
            }
            val o = layer * STRIDE
            if (wSum <= 1e-4f) {
                out[o + CENTRE] = REST_CENTRE; out[o + HEIGHT] = 0f
                out[o + SIGMA_LEAD] = .20f * .78f; out[o + SIGMA_TRAIL] = .20f * 1.35f
                out[o + LEAN] = 0f; out[o + SHARP] = 2f
            } else {
                // Soft sum, so overlapping hits never stack past ~1; a single hit keeps its
                // small rebound above 1.
                out[o + HEIGHT] = (1f - keep) + (maxH - 1f).coerceAtLeast(0f)
                out[o + CENTRE] = centre / wSum
                out[o + SIGMA_LEAD] = sLead / wSum
                out[o + SIGMA_TRAIL] = sTrail / wSum
                out[o + LEAN] = lean / wSum
                out[o + SHARP] = (sharp / wSum).coerceIn(1.25f, 2f)
            }
        }
    }

    /**
     * Shader twin (for tests and the doc): the ear's height at angle [phi] (0 top, PI
     * bottom) and normalised extension [e] (0 at the disc rim, 1 at a full ear).
     */
    fun profile(params: FloatArray, layer: Int, phi: Float, e: Float): Float {
        val o = layer * STRIDE
        val x = phi + params[o + LEAN] * e - params[o + CENTRE]
        val sigma = if (x < 0f) params[o + SIGMA_LEAD] else params[o + SIGMA_TRAIL]
        return params[o + HEIGHT] * exp(-(abs(x) / sigma).pow(params[o + SHARP]))
    }
}
