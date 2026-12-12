package com.eterno.visualizer

import kotlin.math.floor

/**
 * Cover Stage screen effects (1.5.0): VHS, lens, CRT and beat effects, with a
 * layer choice. Everything here is computed from media time and from the analysed
 * events, so the preview and the MP4 match frame for frame.
 */
enum class CoverFxLayer(val label: String, val shaderValue: Float) {
    ALL("Fundo e capa", 1f),
    BACKGROUND("Só no fundo", 0f)
}

/** Colour that appears on the beat. */
enum class CoverBeatColorMode(val label: String) {
    COVER("Cor da capa"),
    CUSTOM("Cor escolhida"),
    RAINBOW("Arco-íris"),
    SATURATE("Saturar")
}

internal object CoverFx {
    /** out: vignette drive, colour drive, VHS/mosaic hit (each 0..1). */
    const val DRIVES = 3

    /**
     * Envelope shapes for one set of controls. Built once when the controls change,
     * never per frame.
     */
    class Plan(c: CoverStageControls) {
        /** Slow follower of the kicks: builds up while the beat is strong, fades when it stops. */
        val sustain = MusicEventBus.Response(attackMs = 900f,
            releaseMs = 350f + 1250f * c.beatVignetteSmooth, minStrength = kickFloor(c))
        val color = MusicEventBus.Response(attackMs = 22f,
            releaseMs = 140f + 560f * c.beatColorSmooth, minStrength = kickFloor(c))
        val hit = MusicEventBus.Response(attackMs = 5f, releaseMs = 140f, minStrength = kickFloor(c))
    }

    /** Kicks weaker than this never trigger a beat effect (sensitivity 1 = all kicks). */
    fun kickFloor(c: CoverStageControls): Float = .45f * (1f - c.beatSensitivity)

    /**
     * Beat drives at [timeUs]. [intensity] is the analysed section loudness (slow).
     * The vignette needs both a run of kicks and a loud section, with a soft knee,
     * so it appears only when the beat is really strong and leaves gently.
     */
    fun drives(bus: MusicEventBus, plan: Plan, c: CoverStageControls, timeUs: Long,
               intensity: Float, out: FloatArray) {
        out.fill(0f, 0, DRIVES)
        val beatOn = c.beatVignette > 0f || c.beatColor > 0f || vhsUsesBeat(c) || c.fxMosaic > 0f
        if (!beatOn || bus.count(MusicEventKind.KICK) == 0) return
        if (c.beatVignette > 0f) {
            val run = bus.envelope(MusicEventKind.KICK, timeUs, plan.sustain).coerceIn(0f, 1f)
            val x = .70f * run + .30f * intensity.coerceIn(0f, 1f)
            val lo = .62f - .30f * c.beatSensitivity
            out[0] = smooth((x - lo) / .50f)
        }
        if (c.beatColor > 0f) out[1] = bus.envelope(MusicEventKind.KICK, timeUs, plan.color).coerceIn(0f, 1f)
        if (vhsUsesBeat(c) || c.fxMosaic > 0f)
            out[2] = bus.envelope(MusicEventKind.KICK, timeUs, plan.hit).coerceIn(0f, 1f)
    }

    private fun vhsUsesBeat(c: CoverStageControls) = c.vhsBeat > 0f &&
        (c.vhsTracking > 0f || c.vhsJitter > 0f || c.vhsChroma > 0f)

    /** VHS amounts after the beat boost: tracking, jitter, chroma (0..~2). */
    fun vhs(c: CoverStageControls, hit: Float, out: FloatArray, at: Int = 0) {
        val boost = 1f + 1.5f * c.vhsBeat * hit
        out[at] = c.vhsTracking * boost
        out[at + 1] = c.vhsJitter * boost
        out[at + 2] = c.vhsChroma * boost
    }

    /** Mosaic amount: only right after a kick. */
    fun mosaic(c: CoverStageControls, hit: Float): Float {
        val m = c.fxMosaic * hit
        return if (m < .08f) 0f else m
    }

    /**
     * Beat colour as (r, g, b, mode) for the shader. Mode 0 = the cover's own tint
     * (computed on the GPU), 1 = the given rgb, 2 = saturation boost.
     */
    fun beatColor(c: CoverStageControls, custom: FloatArray, timeSec: Float, out: FloatArray) {
        when (c.beatColorMode) {
            CoverBeatColorMode.COVER -> { out[0] = 1f; out[1] = 1f; out[2] = 1f; out[3] = 0f }
            CoverBeatColorMode.CUSTOM -> { out[0] = custom[0]; out[1] = custom[1]; out[2] = custom[2]; out[3] = 1f }
            CoverBeatColorMode.RAINBOW -> {
                // A slow, continuous hue wheel (one turn in 24 s): no jump between kicks.
                hue(timeSec / 24f, out)
                out[3] = 1f
            }
            CoverBeatColorMode.SATURATE -> { out[0] = 1f; out[1] = 1f; out[2] = 1f; out[3] = 2f }
        }
    }

    /** Fully saturated colour for a hue turn [h] (any real number). */
    fun hue(h: Float, out: FloatArray) {
        val x = (h - floor(h)) * 6f
        // HSV with s = v = 1: n = 5, 3, 1 for r, g, b.
        for (i in 0..2) {
            val k = (x + (5 - 2 * i).toFloat()) % 6f
            out[i] = 1f - minOf(k, 4f - k, 1f).coerceAtLeast(0f)
        }
    }

    private fun smooth(x: Float): Float {
        val k = x.coerceIn(0f, 1f)
        return k * k * (3f - 2f * k)
    }
}

/**
 * 1.47.0: this frame's screen effects, as the stage pass and the after-card pass read
 * them: 0..3 tracking, jitter, chroma bleed, scanlines; 4..7 noise, tape colour, lens,
 * CRT; 8..11 tape sway, interference bar, bloom, halftone; 12 duotone; 13 mosaic;
 * 14 beat colour amount.
 */
internal object CoverScreenFx {
    const val SIZE = 15

    /** Something on screen to draw (the after-card pass is skipped otherwise). */
    fun active(fx: FloatArray): Boolean {
        for (i in 0 until SIZE) if (fx[i] > .001f) return true
        return false
    }
}
