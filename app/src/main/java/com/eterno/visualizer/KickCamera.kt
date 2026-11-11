package com.eterno.visualizer

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.cos

/** Deterministic response: same song timestamp => same impact phase. Safe for preview/export. */
internal object KickCamera {
    internal data class Sample(val x: Float, val y: Float, val rotation: Float, val zoom: Float)

    fun evaluate(ageMs: Float, impulse: Float, strength: Float, frequencyHz: Float,
                 decayMs: Float, rotate: Float, chaos: Boolean): Sample {
        if (ageMs < 0f || impulse <= 0f || strength <= 0f) return Sample(0f, 0f, 0f, 0f)
        val t = ageMs.coerceAtMost(2000f) / 1000f
        val damping = exp((-ageMs / decayMs.coerceIn(40f, 400f)).toDouble()).toFloat()
        val amplitude = strength.coerceIn(0f, 5f) * impulse.coerceIn(0f, 1f) * damping
        val phase = 2.0 * PI * frequencyHz.coerceIn(2f, 20f) * t
        val x = sin(phase).toFloat() * amplitude * (if (chaos) .018f else .010f)
        val y = (sin(phase * .71 + 1.1) - sin(1.1)).toFloat() * amplitude * (if (chaos) .015f else .008f)
        val spin = sin(phase * .38).toFloat() * amplitude * .034f * rotate.coerceIn(0f, 1f)
        val zoom = (amplitude * if (chaos) .065f else .032f).coerceIn(0f, .25f)
        return Sample(x.coerceIn(-.11f,.11f), y.coerceIn(-.11f,.11f), spin, zoom)
    }
}
