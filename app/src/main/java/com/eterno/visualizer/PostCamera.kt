package com.eterno.visualizer

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Per-frame camera of the Feline/Phonk POST pass, computed once on the CPU.
 *
 * The shader used to rebuild all of this (hashes, exp, sin, the previous
 * frame's shake for 521) for every pixel, although it is the same for the
 * whole frame. Same formulas as before; the shader now only samples.
 */
internal object PostCamera {
    /** out: shake.xy, roll, zoom, amount, split.xy, vel.xy */
    const val SIZE = 9

    private fun hashU(x0: Int, y0: Int): UInt {
        var x = x0.toUInt() * 1664525u + 1013904223u
        var y = y0.toUInt() * 1664525u + 1013904223u
        x += y * 1664525u; y += x * 1664525u
        x = x xor (x shr 16); y = y xor (y shr 16)
        x += y * 1664525u; y += x * 1664525u
        x = x xor (x shr 16); y = y xor (y shr 16)
        return x xor y
    }

    /** Same as the GLSL hash21 (0..1). */
    fun hash21(a: Float, b: Float): Float =
        (hashU(floor(a).toInt() + 32768, floor(b).toInt() + 32768).toDouble() / 4294967295.0).toFloat()

    private fun hitEnv(age: Float, release: Float): Float =
        if (age < 0f) 0f else (1f - exp(-age / .008f)) * exp(-age / release)

    private fun dir(sec: Float, smooth: Float, out: FloatArray, at: Int) {
        val sd = floor(sec * 30f)
        val jx = hash21(sd, 11f) * 2f - 1f
        val jy = hash21(sd, 23f) * 2f - 1f
        val sx = (sin(sec * 6.1f) + .5f * sin(sec * 13.7f + 1.3f)) / 1.5f
        val sy = (cos(sec * 5.3f) + .5f * sin(sec * 11.9f + 2.1f)) / 1.5f
        out[at] = jx + (sx - jx) * smooth
        out[at + 1] = jy + (sy - jy) * smooth
    }

    private val tmp = FloatArray(4)

    fun compute(mediaSec: Float, time: Float, beatIn: Float, kick: Float, kickAge: Float,
                snare: Float, impact: Float, motion: Float, preset: CameraShakePreset,
                out: FloatArray, stack: EffectStack = EffectStack()) {
        val gShake = stack.gain(StackEffect.SHAKE)
        val gZoom = stack.gain(StackEffect.ZOOM)
        val gSplit = stack.gain(StackEffect.SPLIT)
        val gBlur = stack.gain(StackEffect.MOTION_BLUR)
        val beat = beatIn * impact
        val ks = (if (kickAge >= 0f) (kick * exp(kickAge / .125f)).coerceIn(0f, 1f) else 0f) * impact
        val zoomHit = ks * hitEnv(kickAge, .26f) *
            (1f + .25f * sin(kickAge * 21f) * exp(-kickAge / .10f))
        val shakeHit = ks * hitEnv(kickAge, .15f)
        dir(mediaSec, preset.smooth, tmp, 0)
        val dx = tmp[0]; val dy = tmp[1]
        val shakeAmt = (.013f * shakeHit + .008f * beat) * preset.amp
        val roll = dx * (.6f * shakeHit + .25f * beat) * .035f * preset.rotation
        val driftX = sin(time * .21f) * .004f * motion
        val driftY = cos(time * .17f) * .004f * motion
        out[0] = dx * shakeAmt * gShake + driftX
        out[1] = dy * shakeAmt * gShake + driftY
        out[2] = roll * gShake
        out[3] = 1f + (.070f * zoomHit + .035f * beat) * preset.zoom * gZoom
        out[4] = (.10f * zoomHit + .04f * beat) * preset.zoom * gZoom
        // 527: kicks split along the jolt, snares vertically.
        val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-4f)
        val kickW = (.006f * shakeHit + .003f * beat) * .8f
        val snareW = .005f * snare.coerceIn(0f, 1f) * impact
        out[5] = dx / len * kickW * preset.amp * gSplit
        out[6] = (dy / len * kickW + snareW) * preset.amp * gSplit
        // 521: velocity since the previous video frame (180-degree shutter).
        val prevSec = mediaSec - 1f / 30f
        val prevAge = if (kickAge >= 1f / 30f) kickAge - 1f / 30f else -1f
        dir(prevSec, preset.smooth, tmp, 2)
        // Only the kick jolt smears: the small continuous-beat jitter would keep
        // the multi-tap path running on every frame for no visible gain.
        val kickAmt = .013f * shakeHit * preset.amp
        val prevAmt = .013f * ks * hitEnv(prevAge, .15f) * preset.amp
        var vx = (dx * kickAmt - tmp[2] * prevAmt) * .5f
        var vy = (dy * kickAmt - tmp[3] * prevAmt) * .5f
        val vlen = sqrt(vx * vx + vy * vy)
        if (vlen > .02f) { vx *= .02f / vlen; vy *= .02f / vlen }
        // The smear follows the camera that is actually shown (shake gain).
        out[7] = vx * gBlur * gShake; out[8] = vy * gBlur * gShake
    }
}
