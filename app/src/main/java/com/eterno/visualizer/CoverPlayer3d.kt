package com.eterno.visualizer

import kotlin.math.sin

/**
 * Player 3D (1.42.0): the cover (long videos) and the Shorts player card tilt in depth and
 * breathe with the beat; the card also gets a glass lens over the background, a mirrored
 * floor, a spectrum around its edge and a motion trail. Grouped: CoverStageControls is at
 * the JVM constructor limit.
 */
data class CoverPlayer3dFx(
    /** Tilt in depth: a slow sway plus a nod on each kick, 0..1. */
    val tilt: Float = 0f,
    /** Breathing: grows a little on each kick, 0..1. */
    val breathe: Float = 0f,
    /** Card glass lens: the background bends through the card, 0..1. */
    val refract: Float = 0f,
    /** Mirrored floor under the card (long videos: the cover's glass floor), 0..1. */
    val floor: Float = 0f,
    /** Spectrum bars around the card edge, 0..1. */
    val edge: Float = 0f,
    /** Motion trail: the card smears along fast camera moves. */
    val trail: Boolean = false,
    /**
     * 1.64.0 Player Preto personalização (red bands + whole-template size).
     * Nested in this holder on purpose: CoverStageControls itself is at the
     * JVM constructor limit, so it cannot take even one more field.
     */
    val custom: CoverPlayerCustom = CoverPlayerCustom(),
) {
    val motionOn: Boolean get() = tilt > .001f || breathe > .001f
    val on: Boolean get() = motionOn || refract > .001f || floor > .001f || edge > .001f || trail

    fun sanitized() = copy(
        tilt = clean(tilt), breathe = clean(breathe), refract = clean(refract),
        floor = clean(floor), edge = clean(edge), custom = custom.sanitized(),
    )

    private fun clean(v: Float) = if (v.isFinite()) v.coerceIn(0f, 1f) else 0f
}

internal object CoverPlayer3d {
    const val YAW = 0      // rad
    const val PITCH = 1    // rad
    const val SCALE = 2    // multiplier
    const val STATE_SIZE = 3

    /** Largest tilt either way, rad: the card never turns edge-on. */
    const val MAX_TILT = .34f

    /**
     * Tilt and breath at [mediaSec] (media time only). [kick] is the analysed kick
     * envelope 0..1 (0 before the analysis is ready), never the live FFT.
     */
    fun motion(fx: CoverPlayer3dFx, mediaSec: Float, kick: Float, out: FloatArray) {
        out[YAW] = 0f; out[PITCH] = 0f; out[SCALE] = 1f
        if (!fx.motionOn) return
        val t = mediaSec
        val k = kick.coerceIn(0f, 1f)
        val yaw = fx.tilt * (.20f * sin(t * .42f) + .06f * sin(t * 1.13f + 1.7f))
        // The nod: the top leans away on the kick and comes back with the envelope.
        val pitch = fx.tilt * (.10f * sin(t * .57f + .6f) - .14f * k)
        out[YAW] = yaw.coerceIn(-MAX_TILT, MAX_TILT)
        out[PITCH] = pitch.coerceIn(-MAX_TILT, MAX_TILT)
        out[SCALE] = 1f + fx.breathe * (.035f * k + .012f * sin(t * 1.6f))
    }
}
