package com.eterno.visualizer

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Studio-grade cinema post-processing modes for Feline / Reborn / Phonk / Cyber Reactor.
 * OFF keeps legacy pixels untouched.
 */
enum class CinemaMode(val label: String, val subtitle: String) {
    OFF("Desligado", "Caminho original sem grading cinematográfico"),
    NOCTURNE_AMBER("Âmbar Noturno", "Estúdio Noturno (#F8910E), flare anamórfico e filme ACES"),
    PHONK_OVERDRIVE("Phonk Overdrive", "Sub-grave agressivo, CA radial nas bordas e impacto no drop"),
    ANAMORPHIC_EDM("EDM Anamórfico", "Feixes ciano/âmbar largos, respiração no drop e brilho profundo");
}

/**
 * Deterministic per-frame cinema optics & sub-bass camera engine computed once
 * on the CPU (zero per-frame allocations). Every output is a pure function of
 * media time (`mediaSec`) and analyzed musical events (`kick`, `kickAge`,
 * `beat`, `dropEnv`), guaranteeing Preview = MP4.
 */
internal object CinemaEngine {
    /**
     * Output layout:
     * 0: flareGain, 1..3: flareColor (r,g,b),
     * 4..5: subShake (x,y), 6: dropBreathZoom,
     * 7: radialCa, 8: filmicGrade, 9: letterbox
     */
    const val SIZE = 10

    fun compute(
        mediaSec: Float,
        beat: Float,
        kick: Float,
        kickAge: Float,
        dropEnv: Float,
        mode: CinemaMode,
        flareLevel: Float,
        barsEnabled: Boolean,
        quality: RenderQuality,
        out: FloatArray
    ) {
        if (mode == CinemaMode.OFF) {
            for (i in 0 until SIZE) out[i] = 0f
            return
        }
        val k = kick.coerceIn(0f, 1f)
        val b = beat.coerceIn(0f, 1f)
        val drop = dropEnv.coerceIn(0f, 1f)
        val ecoScale = if (quality == RenderQuality.ECO) 0.72f else 1f
        val kickEnv = if (kickAge >= 0f) {
            (1f - exp(-kickAge / 0.009f)) * exp(-kickAge / 0.24f) * k
        } else 0f

        // Damped sub-bass micro-tremor driven purely by media time and kick/drop energy.
        val shakeDrive = when (mode) {
            CinemaMode.NOCTURNE_AMBER -> (0.0028f * kickEnv + 0.0022f * drop)
            CinemaMode.PHONK_OVERDRIVE -> (0.0052f * kickEnv + 0.0038f * drop)
            CinemaMode.ANAMORPHIC_EDM -> (0.0034f * kickEnv + 0.0030f * drop)
            CinemaMode.OFF -> 0f
        } * ecoScale
        val subShakeX = sin(mediaSec * 41.0f + 0.7f) * shakeDrive
        val subShakeY = cos(mediaSec * 37.0f + 1.9f) * shakeDrive

        // Drop camera breath: smooth swell when an analyzed drop lands.
        val dropBreathZoom = when (mode) {
            CinemaMode.NOCTURNE_AMBER -> 0.028f * drop
            CinemaMode.PHONK_OVERDRIVE -> 0.048f * drop
            CinemaMode.ANAMORPHIC_EDM -> 0.040f * drop
            CinemaMode.OFF -> 0f
        }

        // Anamorphic horizontal flare intensity and optical tint.
        val flareScale = flareLevel.coerceIn(0f, 1.5f) * ecoScale
        val flareBase = when (mode) {
            CinemaMode.NOCTURNE_AMBER -> 0.14f + 0.62f * kickEnv + 0.38f * drop + 0.12f * b
            CinemaMode.PHONK_OVERDRIVE -> 0.10f + 0.74f * kickEnv + 0.45f * drop + 0.10f * b
            CinemaMode.ANAMORPHIC_EDM -> 0.18f + 0.68f * kickEnv + 0.50f * drop + 0.16f * b
            CinemaMode.OFF -> 0f
        }
        val flareGain = (flareBase * flareScale).coerceIn(0f, 1.5f)

        // Estúdio Noturno palette tints: #F8910E amber, warm crimson-amber, audio-cyan #58E5ED.
        val fr: Float
        val fg: Float
        val fb: Float
        when (mode) {
            CinemaMode.NOCTURNE_AMBER -> {
                fr = 0.973f; fg = 0.569f; fb = 0.055f // #F8910E
            }
            CinemaMode.PHONK_OVERDRIVE -> {
                fr = 1.000f; fg = 0.340f; fb = 0.120f
            }
            CinemaMode.ANAMORPHIC_EDM -> {
                val blend = (0.35f + 0.55f * drop).coerceIn(0f, 1f)
                fr = 0.345f + (0.973f - 0.345f) * blend
                fg = 0.898f + (0.569f - 0.898f) * blend
                fb = 0.929f + (0.055f - 0.929f) * blend
            }
            CinemaMode.OFF -> {
                fr = 0f; fg = 0f; fb = 0f
            }
        }

        // Radial edge chromatic aberration: crisp at center, prismatic at corners on impacts.
        val radialCa = when (mode) {
            CinemaMode.NOCTURNE_AMBER -> (0.18f + 0.45f * kickEnv + 0.35f * drop)
            CinemaMode.PHONK_OVERDRIVE -> (0.28f + 0.68f * kickEnv + 0.50f * drop)
            CinemaMode.ANAMORPHIC_EDM -> (0.22f + 0.55f * kickEnv + 0.45f * drop)
            CinemaMode.OFF -> 0f
        } * ecoScale

        // ACES-inspired filmic highlight roll-off prevents white bloom clipping over the disc logo.
        val filmicGrade = when (mode) {
            CinemaMode.NOCTURNE_AMBER -> 0.78f
            CinemaMode.PHONK_OVERDRIVE -> 0.88f
            CinemaMode.ANAMORPHIC_EDM -> 0.72f
            CinemaMode.OFF -> 0f
        }

        // Cinemascope 2.35:1 letterbox that subtly breathes open on drops.
        val letterbox = if (barsEnabled) {
            (0.078f * (1f - 0.32f * drop)).coerceIn(0.03f, 0.10f)
        } else 0f

        out[0] = flareGain
        out[1] = fr
        out[2] = fg
        out[3] = fb
        out[4] = subShakeX
        out[5] = subShakeY
        out[6] = dropBreathZoom
        out[7] = radialCa.coerceIn(0f, 1.2f)
        out[8] = filmicGrade
        out[9] = letterbox
    }
}
