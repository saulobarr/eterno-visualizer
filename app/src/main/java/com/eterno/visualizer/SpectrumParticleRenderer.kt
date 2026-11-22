package com.eterno.visualizer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Procedural particles drawn over the Spectrum preview. Time is media time and
 * [kick] is the BeatSync impact level (0..1), so the same frame draws on preview and export.
 */
internal object SpectrumParticleRenderer {
    private const val COUNT = 36

    private enum class Motion { RISE, FALL, DRIFT, BURST, FLICKER }

    private fun motionOf(effect: SpectrumParticleEffect): Motion = when (effect) {
        SpectrumParticleEffect.FIREFLIES, SpectrumParticleEffect.CAMPFIRE,
        SpectrumParticleEffect.TORCH, SpectrumParticleEffect.FOUNTAIN -> Motion.RISE
        SpectrumParticleEffect.CHERRY_BLOSSOMS, SpectrumParticleEffect.CONFETTI -> Motion.FALL
        SpectrumParticleEffect.AURORA, SpectrumParticleEffect.CLOUDS,
        SpectrumParticleEffect.RIPPLES -> Motion.DRIFT
        SpectrumParticleEffect.FIREWORK_BURST -> Motion.BURST
        else -> Motion.FLICKER
    }

    private fun colorOf(effect: SpectrumParticleEffect): Color = Color(
        when (effect) {
            SpectrumParticleEffect.CHAIN_LIGHTNING, SpectrumParticleEffect.PLASMA_BALL -> 0xFF7B68EE
            SpectrumParticleEffect.FIREWORK_BURST, SpectrumParticleEffect.CONFETTI -> 0xFFFFD700
            SpectrumParticleEffect.CAMPFIRE, SpectrumParticleEffect.TORCH -> 0xFFFF6347
            SpectrumParticleEffect.AURORA, SpectrumParticleEffect.FIREFLIES -> 0xFF87CEEB
            SpectrumParticleEffect.FOUNTAIN, SpectrumParticleEffect.RIPPLES -> 0xFF4169E1
            else -> 0xFFFFA500
        }.toInt()
    )

    private fun hash(i: Int, salt: Int): Float {
        var h = i * 374761393 + salt * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
    }

    fun drawEffect(
        scope: DrawScope,
        effect: SpectrumParticleEffect,
        timeMs: Long,
        kick: Float,
        alpha: Float = 1f,
    ) {
        if (effect == SpectrumParticleEffect.NONE || alpha <= 0f) return
        val w = scope.size.width
        val h = scope.size.height
        val minSide = minOf(w, h)
        val color = colorOf(effect)
        val motion = motionOf(effect)
        val k = kick.coerceIn(0f, 1f) * effect.intensity
        val t = timeMs / 1000f

        for (i in 0 until COUNT) {
            val seed = hash(i, 1)
            val baseX = hash(i, 2)
            val baseY = hash(i, 3)
            val speed = 0.04f + hash(i, 4) * 0.08f
            val size = minSide * (0.008f + hash(i, 5) * 0.014f)
            val phase = hash(i, 6) * 2f * PI.toFloat()
            var x: Float
            var y: Float
            var a = alpha * (0.45f + 0.55f * hash(i, 7))
            var r = size
            when (motion) {
                Motion.RISE -> {
                    y = ((baseY - t * speed) % 1f + 1f) % 1f
                    x = baseX + sin(t * 0.8f + phase) * 0.02f
                }
                Motion.FALL -> {
                    y = ((baseY + t * speed) % 1f + 1f) % 1f
                    x = baseX + sin(t * 1.3f + phase) * 0.04f
                }
                Motion.DRIFT -> {
                    x = ((baseX + t * speed * 0.5f) % 1f + 1f) % 1f
                    y = baseY + sin(t * 0.6f + phase) * 0.05f
                }
                Motion.BURST -> {
                    val ang = seed * 2f * PI.toFloat()
                    val age = (t * 1.5f + hash(i, 8)) % 1f
                    val dist = age * (0.25f + seed * 0.25f)
                    x = 0.5f + cos(ang) * dist
                    y = 0.5f + sin(ang) * dist
                    a *= (1f - age) * (0.3f + k)
                }
                Motion.FLICKER -> {
                    x = baseX
                    y = baseY
                    a *= 0.25f + k * 0.75f + 0.1f * sin(t * 6f + phase)
                }
            }
            r *= 1f + k * 0.8f
            if (a <= 0.01f) continue
            scope.drawCircle(
                color = color,
                radius = r,
                center = Offset(x.coerceIn(0f, 1f) * w, y.coerceIn(0f, 1f) * h),
                alpha = a.coerceIn(0f, 1f),
            )
        }
    }
}
