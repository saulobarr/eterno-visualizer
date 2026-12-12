package com.eterno.visualizer

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin

/**
 * 1.58.0: fade in / fade out of a Lyrics video, from media time only (preview = MP4).
 * The same curve drives the picture (cover by the fade colour) and the exported audio
 * (gain), so sound and image arrive and leave together.
 */
internal object LyricFadeMath {
    private fun smooth(x: Float): Float { val c = x.coerceIn(0f, 1f); return c * c * (3f - 2f * c) }

    /**
     * How visible / audible the content is at [posUs] inside a window of [lengthUs]:
     * 0 at the very start (with a fade in) and at the very end (with a fade out), 1 in between.
     */
    fun level(posUs: Long, lengthUs: Long, inUs: Long, outUs: Long): Float {
        var v = 1f
        if (inUs > 0L) v = minOf(v, smooth(posUs.toFloat() / inUs))
        if (outUs > 0L && lengthUs > 0L) v = minOf(v, smooth((lengthUs - posUs).toFloat() / outUs))
        return v
    }

    /** Fade colour coverage (0 = nothing, 1 = only the colour) for a frame at [timeMs]. */
    fun cover(fade: LyricFade, timeMs: Long, startMs: Long, endMs: Long): Float {
        if (!fade.active) return 0f
        val length = if (endMs > startMs) (endMs - startMs) * 1000L else 0L
        return 1f - level((timeMs - startMs) * 1000L, length, (fade.inSec * 1e6f).toLong(), (fade.outSec * 1e6f).toLong())
    }
}

/**
 * The logo's motion at one media time: entrance, exit and continuous animation.
 * Pure math so preview and export (and tests) agree; [LyricsRenderer] only draws it.
 */
internal object LyricLogoMotion {
    const val SCALE = 0
    const val DX = 1        // frame widths
    const val DY = 2        // frame heights
    const val ROT = 3       // radians, added to the logo's rotation
    const val ALPHA = 4     // opacity multiplier
    const val BLUR = 5      // texture LOD (soft focus)
    const val SPLIT = 6     // RGB split 0..1
    const val SHINE = 7     // light band position along the logo (-1 = none)
    const val SIZE = 8

    private fun smooth(x: Float): Float { val c = x.coerceIn(0f, 1f); return c * c * (3f - 2f * c) }
    private fun backOut(x: Float): Float {
        val c = x.coerceIn(0f, 1f) - 1f
        return 1f + c * c * (2.7f * c + 1.7f)
    }

    fun hash(n: Int): Float {
        var h = n * 374761393 + 668265263
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFF) / 65535f
    }

    /**
     * [timeMs], [startMs] and [endMs] are media times; [endMs] <= [startMs] means the end is
     * unknown (no exit). [kick] is the analysed kick envelope (0..~1.5).
     */
    fun compute(logo: LyricLogo, timeMs: Long, startMs: Long, endMs: Long, kick: Float, out: FloatArray) {
        out.fill(0f); out[SCALE] = 1f; out[ALPHA] = 1f; out[SHINE] = -1f
        val t = (timeMs - startMs) / 1000f
        val shown = t - logo.delaySec
        if (shown < 0f) { out[ALPHA] = 0f; return }
        val len = logo.introSec
        // Entrance (p rises 0 → 1) and, reversed, the exit before the end.
        if (logo.intro != LogoIntro.NONE && shown < len) apply(logo.intro, shown / len, timeMs, out)
        if (logo.outro != LogoIntro.NONE && endMs > startMs) {
            val left = (endMs - timeMs) / 1000f
            if (left < len) apply(logo.outro, left / len, timeMs, out)
        }
        val a = logo.animAmount
        val k = kick.coerceIn(0f, 1.5f)
        val sec = timeMs / 1000f
        when (logo.anim) {
            LogoAnim.NONE -> Unit
            LogoAnim.FLOAT -> out[DY] += sin(sec * 1.6f) * .012f * a
            LogoAnim.GLITCH -> {
                val step = floor(sec * 12f).toInt()
                if (hash(step) < .3f * a.coerceAtMost(1.5f)) { out[DX] += (hash(step + 7) - .5f) * .06f * a; out[ALPHA] *= .6f }
            }
            LogoAnim.PULSE -> out[SCALE] *= 1f + .16f * a * k
            LogoAnim.BREATHE -> out[SCALE] *= 1f + .05f * a * sin(sec * 2f * PI.toFloat() / 4f)
            // Kept in 0..2π: huge angles lose precision in cos/sin on some mobile drivers.
            LogoAnim.SPIN -> out[ROT] += (sec * .9f * a) % (2f * PI.toFloat())
            LogoAnim.SWING -> out[ROT] += .14f * a * sin(sec * 2f * PI.toFloat() / 2.6f)
            LogoAnim.SHAKE -> {
                val step = floor(sec * 30f).toInt()
                out[DX] += (hash(step) - .5f) * .02f * a * k
                out[DY] += (hash(step + 3) - .5f) * .02f * a * k
            }
            LogoAnim.HEARTBEAT -> {
                // Two quick beats every 1.2 s.
                val ph = (sec % 1.2f) / 1.2f
                val beat = exp(-((ph - .08f) * 28f).let { it * it }) + .7f * exp(-((ph - .3f) * 28f).let { it * it })
                out[SCALE] *= 1f + .09f * a * beat
            }
            LogoAnim.RGB_KICK -> out[SPLIT] = maxOf(out[SPLIT], (a * k).coerceAtMost(1f))
            LogoAnim.NEON_FLICKER -> {
                val step = floor(sec * 15f).toInt()
                val r = hash(step * 3 + 1)
                if (r < .12f * a.coerceAtMost(1.5f)) out[ALPHA] *= .25f + .5f * hash(step + 11)
            }
        }
        if (logo.shine > 0f) {
            // One sweep of 0.9 s every 3.5 s, from left (-.2) to right (1.2).
            val ph = (sec % 3.5f) / .9f
            if (ph < 1f) out[SHINE] = -.2f + 1.4f * ph
        }
    }

    private fun apply(kind: LogoIntro, p: Float, timeMs: Long, out: FloatArray) {
        val e = smooth(p)
        when (kind) {
            LogoIntro.NONE -> Unit
            LogoIntro.FADE -> out[ALPHA] *= e
            LogoIntro.POP -> { out[SCALE] *= backOut(p).coerceAtLeast(0f); out[ALPHA] *= smooth(p * 3f) }
            LogoIntro.SLIDE_DOWN -> { out[DY] -= (1f - e) * .12f; out[ALPHA] *= e }
            LogoIntro.SLIDE_UP -> { out[DY] += (1f - e) * .12f; out[ALPHA] *= e }
            LogoIntro.ZOOM_OUT -> { out[SCALE] *= 1f + 1.6f * (1f - e); out[ALPHA] *= e }
            LogoIntro.SPIN_IN -> { out[ROT] += (1f - e) * PI.toFloat() * 2f; out[SCALE] *= e; out[ALPHA] *= smooth(p * 2f) }
            LogoIntro.BLUR_IN -> { out[BLUR] = maxOf(out[BLUR], (1f - e) * 5f); out[ALPHA] *= e }
            LogoIntro.GLITCH_IN -> {
                val step = floor(timeMs / 1000f * 24f).toInt()
                val on = hash(step) < .25f + .75f * p
                out[ALPHA] *= if (on) e.coerceAtLeast(.35f) else 0f
                out[SPLIT] = maxOf(out[SPLIT], 1f - p)
                out[DX] += (hash(step + 5) - .5f) * .05f * (1f - p)
            }
        }
    }

    /** True when the logo needs the kick envelope this frame. */
    fun needsKick(logo: LyricLogo): Boolean = logo.anim.kick

    /** Quad margin (fraction of the logo half-size) so glow and shadow are not cut. */
    fun pad(logo: LyricLogo): Float = if (logo.glow > 0f || logo.shadow > 0f) .35f else 0f

}
