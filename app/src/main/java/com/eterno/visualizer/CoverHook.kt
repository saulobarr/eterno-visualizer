package com.eterno.visualizer

import kotlin.math.exp
import kotlin.math.sin

/** First-second hook styles (1.43.0). */
enum class CoverHookStyle(val label: String, val subtitle: String) {
    OFF("Desligado", "Começa direto, sem gancho"),
    PUNCH("Soco do escuro", "Sai do preto com um zoom que recua e um clarão"),
    SLAM("Batida", "Começa bem perto e bate no lugar, com tremida e clarão"),
    FLASH("Clarão", "Começa todo branco e a imagem aparece"),
}

/** Countdown "3, 2, 1" on the beats before a drop (1.43.0). */
enum class CoverCountStyle(val label: String) {
    OFF("Desligada"),
    FIRST("Só no 1º drop"),
    EVERY("Em todo drop"),
}

/** Hook, countdown and loop settings (grouped: CoverStageControls is at the JVM constructor limit). */
data class CoverHookFx(
    val style: CoverHookStyle = CoverHookStyle.OFF,
    /** Length of the hook, seconds. */
    val seconds: Float = .9f,
    val count: CoverCountStyle = CoverCountStyle.OFF,
    /** The end mirrors the hook, so the last frame matches the first (Shorts loop). */
    val loop: Boolean = false,
) {
    val on: Boolean get() = style != CoverHookStyle.OFF || count != CoverCountStyle.OFF || loop

    /** The loop needs a hook to hide the seam: without one it uses the flash. */
    val hookStyle: CoverHookStyle get() = if (style == CoverHookStyle.OFF && loop) CoverHookStyle.FLASH else style

    fun sanitized() = copy(seconds = if (seconds.isFinite()) seconds.coerceIn(CoverHook.MIN_SEC, CoverHook.MAX_SEC) else .9f)
}

internal object CoverHook {
    const val MIN_SEC = .4f
    const val MAX_SEC = 2f
    const val STATE_SIZE = 8
    val NO_TIMES = LongArray(0)
    const val BLACK = 0     // black over the frame, 0..1
    const val WHITE = 1     // white flash, 0..1
    const val ZOOM = 2      // camera zoom multiplier >= 1
    const val SHAKE_X = 3   // UV
    const val SHAKE_Y = 4   // UV
    const val DIGIT = 5     // 3, 2, 1 or 0 (none)
    const val DIGIT_AGE = 6 // seconds since the digit came in
    const val BEAT_SEC = 7  // length of this digit's beat, seconds

    /** Fallback beat when the analysis has no grid and no tempo. */
    private const val DEFAULT_BEAT_US = 500_000L

    /**
     * Hook at the start (and mirrored at the end with the loop) and the countdown, all from
     * media time. [startUs]/[endUs] are the first and last frame of the video: the exported
     * window in an export (so a clip gets its own hook and loop), the whole track in the
     * preview. [gridUs] is the analysed beat grid, [bpm] its tempo (0 = unknown).
     */
    fun evaluate(fx: CoverHookFx, timeUs: Long, startUs: Long, endUs: Long, dropsUs: LongArray, gridUs: LongArray,
                 bpm: Float, out: FloatArray) {
        out.fill(0f)
        out[ZOOM] = 1f
        if (!fx.on) return
        val style = fx.hookStyle
        if (style != CoverHookStyle.OFF) {
            val len = fx.seconds.coerceIn(MIN_SEC, MAX_SEC)
            var u = (timeUs - startUs) / 1_000_000f / len
            // With the loop the last frame plays the first frame's state: the seam disappears.
            if (fx.loop && endUs > startUs) u = minOf(u, (endUs - timeUs) / 1_000_000f / len)
            if (u < 1f) hook(style, u.coerceAtLeast(0f), out)
        }
        if (fx.count != CoverCountStyle.OFF) countdown(fx.count, timeUs, dropsUs, gridUs, bpm, out)
    }

    private fun smooth(e0: Float, e1: Float, x: Float): Float {
        val k = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return k * k * (3f - 2f * k)
    }

    /** u = 0 at the very first (and, with the loop, the very last) frame, 1 = normal picture. */
    private fun hook(style: CoverHookStyle, u: Float, out: FloatArray) {
        when (style) {
            CoverHookStyle.PUNCH -> {
                out[BLACK] = 1f - smooth(0f, .55f, u)
                val e = 1f - smooth(0f, 1f, u)
                out[ZOOM] = 1f + .25f * e * e
                val f = (u - .5f) / .12f
                out[WHITE] = .7f * exp(-f * f)
            }
            CoverHookStyle.SLAM -> {
                out[BLACK] = 1f - smooth(0f, .15f, u)
                val e = 1f - u
                // The zoom covers the shake: the margin per side, (1 - 1/zoom) / 2, stays above it.
                val shake = .02f * e * e
                out[SHAKE_X] = shake * sin(u * 61f)
                out[SHAKE_Y] = shake * sin(u * 47f + 1f)
                out[ZOOM] = 1f + .6f * e * e * e + 2.4f * shake
                val f = (u - .22f) / .08f
                out[WHITE] = .8f * exp(-f * f)
            }
            CoverHookStyle.FLASH -> {
                out[WHITE] = 1f - smooth(0f, 1f, u)
                out[ZOOM] = 1f + .06f * (1f - u)
            }
            CoverHookStyle.OFF -> Unit
        }
    }

    private fun countdown(count: CoverCountStyle, timeUs: Long, dropsUs: LongArray, gridUs: LongArray,
                          bpm: Float, out: FloatArray) {
        if (dropsUs.isEmpty()) return
        // The drop this countdown leads into: the next one (or only the first).
        val next = MusicEventBus.floor(dropsUs, timeUs) + 1
        if (next >= dropsUs.size || (count == CoverCountStyle.FIRST && next != 0)) return
        val drop = dropsUs[next]
        val beatUs = if (bpm in 40f..240f) (60_000_000f / bpm).toLong() else DEFAULT_BEAT_US
        // The three beats before the drop: from the grid when it has them, else the tempo.
        var b1 = drop - beatUs; var b2 = drop - 2 * beatUs; var b3 = drop - 3 * beatUs
        val j = MusicEventBus.floor(gridUs, drop - beatUs / 4)
        // A grid with a hole before the drop would stretch the "1": then the tempo wins.
        if (j >= 2 && drop - gridUs[j] <= 2 * beatUs) { b1 = gridUs[j]; b2 = gridUs[j - 1]; b3 = gridUs[j - 2] }
        // The previous drop's explosion keeps the screen; never count over it.
        if (next > 0 && b3 < dropsUs[next - 1] + 1_500_000L) return
        if (b3 < 0L || timeUs < b3 || timeUs >= drop) return
        // No Triple: this runs every frame of the countdown.
        val start = if (timeUs < b2) b3 else if (timeUs < b1) b2 else b1
        val end = if (timeUs < b2) b2 else if (timeUs < b1) b1 else drop
        out[DIGIT] = if (timeUs < b2) 3f else if (timeUs < b1) 2f else 1f
        out[DIGIT_AGE] = (timeUs - start) / 1_000_000f
        out[BEAT_SEC] = ((end - start) / 1_000_000f).coerceAtLeast(.05f)
    }

    /**
     * Premultiplied overlay: black, then the white flash, then the countdown digit drawn as
     * strokes (no font needed), all over every layer.
     */
    const val FS = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;
uniform vec2 uRes;           // target size, px
uniform vec2 uLayer;         // black, white
uniform vec3 uDigit;         // digit (0 none), seconds since it came in, its beat length
uniform vec3 uAccent;
float seg(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a, ba = b - a;
    float h = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
    return length(pa - ba * h);
}
// Arc of radius r round c, from angle a0 turning counter-clockwise by span (radians).
float arc(vec2 p, vec2 c, float r, float a0, float span) {
    vec2 d = p - c;
    float t = mod(atan(d.y, d.x) - a0 + 12.5663706, 6.2831853);
    if (t <= span) return abs(length(d) - r);
    vec2 e0 = c + r * vec2(cos(a0), sin(a0));
    vec2 e1 = c + r * vec2(cos(a0 + span), sin(a0 + span));
    return min(length(p - e0), length(p - e1));
}
float digitDist(vec2 p, float n) {
    if (n < 1.5) {
        float d = seg(p, vec2(0.0, -0.5), vec2(0.0, 0.5));
        d = min(d, seg(p, vec2(0.0, 0.5), vec2(-0.18, 0.33)));
        return min(d, seg(p, vec2(-0.2, -0.5), vec2(0.2, -0.5)));
    }
    if (n < 2.5) {
        float d = arc(p, vec2(0.0, 0.22), 0.25, -0.698, 3.491);
        d = min(d, seg(p, vec2(0.1915, 0.0593), vec2(-0.26, -0.5)));
        return min(d, seg(p, vec2(-0.26, -0.5), vec2(0.27, -0.5)));
    }
    float d = arc(p, vec2(0.0, 0.255), 0.225, -1.5708, 4.1888);
    return min(d, arc(p, vec2(0.0, -0.235), 0.265, -2.618, 4.1888));
}
void main() {
    vec4 o = vec4(0.0, 0.0, 0.0, clamp(uLayer.x, 0.0, 1.0));
    float w = clamp(uLayer.y, 0.0, 1.0);
    o = vec4(mix(o.rgb, vec3(1.0), w), w + o.a * (1.0 - w));
    if (uDigit.x > 0.5) {
        float ar = uRes.x / max(uRes.y, 1.0);
        float beat = max(uDigit.z, 0.05);
        float age = uDigit.y;
        float scale = 1.0 + 0.55 * exp(-age * 9.0);
        float fade = (1.0 - smoothstep(0.55, 1.0, age / beat)) * smoothstep(0.0, 0.04, age);
        float size = 0.30 * scale;
        vec2 p = (vUv - 0.5) * vec2(ar, 1.0) / size;
        float px = 1.0 / max(uRes.y, 1.0) / size;
        float d = digitDist(p, uDigit.x) - 0.075;
        float core = clamp(0.5 - d / px, 0.0, 1.0);
        float glow = exp(-max(d, 0.0) * 9.0) * 0.55;
        // The ring never runs past the frame sides (9:16 is narrow).
        float ringR = min(0.78 * (0.9 + 0.25 * age / beat), 0.46 * ar / size);
        float ring = clamp(0.5 - abs(length(p) - ringR) / px / 6.0, 0.0, 1.0) * 0.6;
        vec3 col = mix(uAccent, vec3(1.0), core);
        float a = clamp(max(core, max(glow, ring)), 0.0, 1.0) * fade;
        o = vec4(mix(o.rgb, col, a), a + o.a * (1.0 - a));
    }
    // Every layer above is composited premultiplied already.
    frag = o;
}
"""
}
