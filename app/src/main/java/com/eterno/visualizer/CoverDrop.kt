package com.eterno.visualizer

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * 1.40.0 drop director: tension builds up in the seconds before every analysed drop
 * (blur, colour drains, rumble, the bars close, the cover shrinks, the light pulses
 * faster), then everything explodes on the drop (flash, shockwave, RGB burst, camera
 * punch, a particle burst and the section's own colour). Pure function of the media
 * time and the analysed drops, so the preview and the MP4 match.
 */
enum class CoverDropStyle(
    val label: String,
    val subtitle: String,
    /** Build-up: colour drain, blur, rumble, bars, cover shrink, fastest pulse (Hz). */
    val drain: Float, val blur: Float, val rumble: Float, val bars: Float, val shrink: Float, val pulseHz: Float,
    /** Drop: flash, shockwave, RGB burst, camera punch, colour of the heavy part. */
    val flash: Float, val shock: Float, val split: Float, val punch: Float,
    val tint: Int,
    /** Particles of the burst when the creator's particles are off. */
    val burst: CoverParticleStyle,
) {
    OFF("Desligado", "Sem subida nem explosão", 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0, CoverParticleStyle.OFF),
    PHONK("Phonk", "Tremida pesada, cores quase somem e explode em vermelho e roxo",
        .85f, .7f, 1f, .7f, .6f, 9f, .65f, 1f, 1f, .9f, 0xD0306A, CoverParticleStyle.EMBERS),
    TRAP("Trap", "Faixas pretas fecham devagar, explode frio em azul",
        .6f, .9f, .45f, 1f, .45f, 6f, .55f, .8f, .55f, .7f, 0x5AA0FF, CoverParticleStyle.SPARKS),
    EDM("EDM", "Luz pulsa cada vez mais rápido e explode em neon com fogos",
        .5f, .6f, .55f, .5f, .7f, 14f, 1f, .9f, .8f, 1f, 0x22F0FF, CoverParticleStyle.FIREWORKS),
    FUNK("Funk", "Capa encolhe e volta num soco forte, explode dourado com confete",
        .45f, .5f, .7f, .4f, 1f, 8f, .7f, .7f, .6f, 1f, 0xFFB43A, CoverParticleStyle.CONFETTI),
}

/** Drop director settings (grouped: CoverStageControls is at the JVM constructor limit). */
data class CoverDropFx(
    val style: CoverDropStyle = CoverDropStyle.OFF,
    /** Overall strength, 0..1. */
    val amount: Float = .75f,
    /** Seconds of build-up before each drop. */
    val buildSec: Float = 4f,
    /** The heavy part keeps the style's colour. */
    val keepColor: Boolean = true,
) {
    val on: Boolean get() = style != CoverDropStyle.OFF && amount > .001f

    fun sanitized() = copy(
        amount = if (amount.isFinite()) amount.coerceIn(0f, 1f) else .75f,
        buildSec = if (buildSec.isFinite()) buildSec.coerceIn(CoverDrop.MIN_BUILD, CoverDrop.MAX_BUILD) else 4f,
    )
}

internal object CoverDrop {
    const val MIN_BUILD = 1.5f
    const val MAX_BUILD = 8f
    /** Seconds the explosion lasts. */
    const val HIT_SEC = 1.4f
    const val STATE_SIZE = 9
    const val BUILD = 0
    const val PULSE = 1
    const val HIT = 2
    const val AGE = 3
    const val COLOR = 4
    const val RUMBLE_X = 5
    const val RUMBLE_Y = 6
    /** Index of the drop that is exploding (for the particle seed), -1 none. */
    const val INDEX = 7
    /** Seconds since the drop while its particle burst can still be in the air (-1 none). */
    const val BURST_AGE = 8

    /**
     * At media time [timeUs]: out[BUILD] 0..1 (accelerating), [PULSE] 0..1 light pulse that
     * speeds up, [HIT] 0..1 explosion envelope, [AGE] seconds since the drop (-1 none),
     * [COLOR] 0..1 heavy-part colour, [RUMBLE_X/Y] frame-height shake, [INDEX] drop index.
     * Everything is 0 when the director is off or there is no analysed drop.
     */
    fun evaluate(fx: CoverDropFx, dropsUs: LongArray, heaviness: Float, timeUs: Long, out: FloatArray) {
        out.fill(0f)
        out[AGE] = -1f
        out[INDEX] = -1f
        out[BURST_AGE] = -1f
        if (!fx.on || dropsUs.isEmpty()) return
        val s = fx.style
        val amt = fx.amount
        val buildUs = (fx.buildSec.coerceIn(MIN_BUILD, MAX_BUILD) * 1_000_000f).toLong()
        val i = MusicEventBus.floor(dropsUs, timeUs)
        // Build-up towards the next drop. A drop too close to the previous one only
        // builds from the end of that explosion.
        val next = i + 1
        if (next < dropsUs.size) {
            val prevEnd = if (i >= 0) dropsUs[i] + (HIT_SEC * 1_000_000f).toLong() else Long.MIN_VALUE
            val start = max(dropsUs[next] - buildUs, prevEnd)
            val span = dropsUs[next] - start
            if (span > 0 && timeUs >= start) {
                val u = ((timeUs - start).toFloat() / span).coerceIn(0f, 1f)
                val b = u * u * (3f - 2f * u)
                out[BUILD] = b * b * amt
                // Pulse whose rate climbs from 1.5 Hz to the style's top rate (closed-form phase).
                val sec = (timeUs - start) / 1_000_000f
                val spanSec = span / 1_000_000f
                val f0 = 1.5f
                val f1 = s.pulseHz
                val phase = f0 * sec + (f1 - f0) * sec * sec / (2f * spanSec)
                val p = .5f + .5f * kotlin.math.cos(phase * 2f * Math.PI.toFloat())
                out[PULSE] = p * b
                // Rumble: two incommensurate sines, small and growing (media time only).
                val r = .010f * s.rumble * out[BUILD]
                out[RUMBLE_X] = r * (sin(sec * 47f) * .6f + sin(sec * 83f + 1.3f) * .4f)
                out[RUMBLE_Y] = r * (sin(sec * 59f + .7f) * .6f + sin(sec * 97f + 2.1f) * .4f)
            }
        }
        // Explosion after the last drop.
        if (i >= 0) {
            val age = (timeUs - dropsUs[i]) / 1_000_000f
            if (age < HIT_SEC) {
                out[HIT] = exp(-age * 4.5f) * (1f - age / HIT_SEC) * amt
                out[AGE] = age
            }
            // The burst keeps flying after the flash is over, up to the longest particle life.
            if (age <= SparkBursts.MAX_LIFE_S) {
                out[BURST_AGE] = age
                out[INDEX] = i.toFloat()
            }
        }
        if (fx.keepColor) out[COLOR] = heaviness.coerceIn(0f, 1f) * amt
    }

    /** Linear RGB of the style's colour, 0..1. */
    fun tint(style: CoverDropStyle, out: FloatArray) {
        out[0] = (style.tint shr 16 and 0xFF) / 255f
        out[1] = (style.tint shr 8 and 0xFF) / 255f
        out[2] = (style.tint and 0xFF) / 255f
    }

    /**
     * Puts the exploding drop in front of the kick bursts (newest first), so the particles
     * fire a big burst on the drop. Returns the new burst count.
     */
    fun injectBurst(state: FloatArray, found: Int, age: FloatArray, strength: FloatArray, seed: FloatArray): Int {
        val a = state[BURST_AGE]
        if (a < 0f || a > SparkBursts.MAX_LIFE_S) return found
        val n = minOf(found, age.size - 1)
        for (k in n downTo 1) { age[k] = age[k - 1]; strength[k] = strength[k - 1]; seed[k] = seed[k - 1] }
        age[0] = a
        strength[0] = 1f
        // Half-integer seeds: kicks use whole numbers, so the drop never repeats a kick's pattern.
        seed[0] = (state[INDEX] * 37f) % 997f + .5f
        return n + 1
    }

    /** Full-frame flash over every layer (the Shorts card too), premultiplied white. */
    const val FLASH_FS = """#version 300 es
precision mediump float;
in vec2 vUv;
out vec4 frag;
uniform vec4 uFlash;   // rgb tint, amount
void main() {
    // A little brighter in the middle, like a real flash.
    vec2 d = vUv - 0.5;
    float a = clamp(uFlash.a * (1.0 - 0.35 * dot(d, d) * 2.0), 0.0, 1.0);
    frag = vec4(uFlash.rgb * a, a);
}
"""
}
