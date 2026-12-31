package com.eterno.visualizer

import kotlin.math.max
import kotlin.math.pow

/**
 * What the Cover Stage's reactions (pulse, beat colour, VHS hit, glow, logo,
 * ring — and, since block 84, the shake) follow. DIRECT reads the sound itself;
 * the shake takes the attacks of that same signal, so it lands with the lines.
 */
enum class CoverReactMode(val label: String, val subtitle: String) {
    // Block 85: the AveePlayer way, side by side with the beat/kick
    // customization for A/B testing on the same stretch. No kick analysis
    // in the path: every effect follows the direct spectrum/envelope at
    // media time, shake included (attack flux, all bands). Default for
    // new projects; saved projects keep the mode they were saved with.
    AVEE("Avee · sem análise", "Coloca o áudio e tá pronto: segue o espectro direto, sem depender da análise de kicks"),
    DIRECT("Tempo real", "Análise em tempo real com as opções de áudio padrão: banda, golpe, soltura e ganho"),
    EVENTS("Kicks detectados", "Só reage aos kicks que a análise encontrou (o modo de antes)"),
    MIXED("Misto", "O mais forte dos dois: som direto mais os kicks detectados")
}

internal object CoverReact {
    /** Release of the direct signal: 50 ms (snappy) .. 450 ms (smooth). */
    fun releaseSec(c: CoverStageControls) = .05f + .40f * c.reactRelease

    /** 0.5x .. 2x, 1x at the middle. */
    fun gain(c: CoverStageControls) = 2f.pow((c.reactGain - .5f) * 2f)

    /** The direct reading of the chosen band, with the user's hit, release and gain. */
    fun direct(c: CoverStageControls, signal: PunchSignal, timeUs: Long, releaseSec: Float = releaseSec(c)): Float =
        (signal.level(band(c), timeUs, releaseSec, c.reactHit) * gain(c)).coerceIn(0f, 1.5f)

    /** AVEE listens to the whole spectrum; DIRECT/MIXED to the chosen band. */
    fun band(c: CoverStageControls): PunchBand =
        if (c.reactMode == CoverReactMode.AVEE) PunchBand.FULL else c.reactBand

    /**
     * The drive for the pulse, glow, texts and logo. [kickEnv] is the detected-kick
     * envelope; without the direct signal (an old analysis) every mode falls back to it.
     */
    fun drive(c: CoverStageControls, signal: PunchSignal?, timeUs: Long, kickEnv: Float): Float {
        if (AveeSyncTest.enabled)
            return if (signal == null || !signal.available) 0f else direct(c, signal, timeUs)
        if (signal == null || !signal.available || c.reactMode == CoverReactMode.EVENTS) return kickEnv
        val d = direct(c, signal, timeUs)
        return if (c.reactMode == CoverReactMode.MIXED) max(d, kickEnv) else d
    }

    /**
     * Beat colour [1] and screen hit [2] of [CoverFx.drives] from the direct signal:
     * the colour keeps its own smoothing, the hit its short release and sensitivity gate.
     */
    fun fxDrives(c: CoverStageControls, signal: PunchSignal?, timeUs: Long, out: FloatArray) {
        if (AveeSyncTest.enabled && (signal == null || !signal.available)) {
            out.fill(0f); return
        }
        if (signal == null || !signal.available || c.reactMode == CoverReactMode.EVENTS) return
        val colour = direct(c, signal, timeUs, max(releaseSec(c), .14f + .56f * c.beatColorSmooth)).coerceAtMost(1f)
        val gate = .45f * (1f - c.beatSensitivity)
        val hitRaw = direct(c, signal, timeUs, .14f).coerceAtMost(1f)
        val hit = ((hitRaw - gate) / (1f - gate)).coerceIn(0f, 1f)
        // Block 84: the vignette sustain reads the same signal too (long
        // release = slow follower), never a second clock.
        val run = direct(c, signal, timeUs, .35f + 1.25f * c.beatVignetteSmooth).coerceAtMost(1f)
        val lo = .62f - .30f * c.beatSensitivity
        val x = ((run - lo) / .50f).coerceIn(0f, 1f)
        val vignette = x * x * (3f - 2f * x)
        if (c.reactMode == CoverReactMode.MIXED) {
            out[0] = max(out[0], vignette)
            out[1] = max(out[1], colour); out[2] = max(out[2], hit)
        } else {
            out[0] = vignette; out[1] = colour; out[2] = hit
        }
    }
}
