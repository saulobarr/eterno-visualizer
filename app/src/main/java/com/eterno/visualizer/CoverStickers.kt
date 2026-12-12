package com.eterno.visualizer

import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

/**
 * Engagement stickers (1.49.0), made for Shorts but usable in long videos:
 * - "Ative o som": a pill with a speaker whose waves pulse, in the first seconds, for the
 *   viewers who start with the sound off;
 * - a question in a speech bubble ("Nota de 0 a 10? Comenta") that pops in at a chosen
 *   second and nudges the viewer to comment, optionally coming back every N seconds.
 * Drawn from scratch (no platform marks), still over the finished frame. Pure maths shared
 * by the renderer and the JVM tests; everything from media time and the analysed kick.
 */
internal object CoverStickers {
    const val MAX_TEXT = 32
    const val ASK_LENGTH = 5.5f
    const val MIN_SOUND_SEC = 1.5f
    const val MAX_SOUND_SEC = 8f
    const val MIN_EVERY = 10f
    const val MAX_EVERY = 300f
    const val MAX_AT = 3600f
    const val STATE_SIZE = 4
    /** Sticker height in frame heights. */
    const val SOUND_HEIGHT = .052f
    const val ASK_HEIGHT = .062f
    /** Where the sound badge sits (frame fraction from the top). */
    const val SOUND_Y = .17f
    private const val FADE_IN = .25f
    private const val FADE_OUT = .40f
    private const val POP = .45f

    enum class Language(val label: String, val sound: String, val ask: String) {
        PT("Português", "ATIVE O SOM", "NOTA DE 0 A 10? COMENTA"),
        EN("English", "TURN THE SOUND ON", "RATE IT 0-10 IN THE COMMENTS")
    }

    /**
     * Seconds since the sound badge came in at [timeSec], or -1 when it is not on screen.
     * [startSec] is the video's first frame on the song's clock: the exported window's
     * start (a Shorts cut around the drop), 0 in the preview. The badge counts from it.
     */
    fun soundAge(fx: CoverStageFx, c: CoverStageControls, timeSec: Float, startSec: Float = 0f): Float {
        if (!fx.soundBadge) return -1f
        // Never over the opening card (which lives on the song's clock).
        val start = max(startSec.coerceAtLeast(0f) + .2f, CoverOpening.end(c))
        val a = timeSec - start
        return if (a < 0f || a >= soundLength(fx)) -1f else a
    }

    fun soundLength(fx: CoverStageFx): Float =
        if (fx.soundSec.isFinite()) fx.soundSec.coerceIn(MIN_SOUND_SEC, MAX_SOUND_SEC) else 3.5f

    /** Repeat period of the question in seconds, 0 = shown once. */
    fun period(fx: CoverStageFx): Float =
        if (!(fx.askEvery > 0f)) 0f else fx.askEvery.coerceIn(MIN_EVERY, MAX_EVERY)

    /**
     * Seconds since the current question appearance started, or -1 when it is not on screen.
     * "Aparece em" counts from [startSec], the video's first frame (see [soundAge]).
     */
    fun askAge(fx: CoverStageFx, c: CoverStageControls, timeSec: Float, startSec: Float = 0f): Float {
        if (!fx.askEnabled) return -1f
        val t = timeSec.toDouble()
        val at = max(startSec.coerceAtLeast(0f) + fx.askAt.coerceIn(0f, MAX_AT), CoverOpening.end(c)).toDouble()
        if (t < at) return -1f
        val p = period(fx).toDouble()
        val a = if (p <= 0.0) t - at else (t - at) - floor((t - at) / p) * p
        return if (a >= ASK_LENGTH) -1f else a.toFloat()
    }

    /**
     * Animation at [age] of an appearance lasting [length] seconds into [out]:
     * [0] alpha, [1] scale (pop with overshoot, a beat on the kick), [2] tilt (rad),
     * [3] seconds since it came in (the speaker's waves). Returns the alpha.
     */
    fun state(age: Float, length: Float, kick: Float, out: FloatArray): Float {
        out.fill(0f)
        if (age < 0f || age >= length) return 0f
        val fadeOut = 1f - smooth((age - (length - FADE_OUT)) / FADE_OUT)
        val alpha = smooth(age / FADE_IN) * fadeOut
        val pop = backOut((age / POP).coerceIn(0f, 1f))
        val k = kick.coerceIn(0f, 1.4f)
        out[0] = alpha
        out[1] = max(pop * (.85f + .15f * fadeOut) * (1f + .06f * k), 0f)
        // A sticker's slight tilt, with a small wobble after the pop.
        out[2] = -.035f + .05f * sin(age * 2f * PI.toFloat() * 1.6f) * kotlin.math.exp(-age * 3f)
        out[3] = age
        return alpha
    }

    /**
     * Pixel rect (left, top, right, bottom; y down) around everything the shader can draw for
     * a sticker of [kind] (0 sound, 1 question), for a scissor: the shader's layout from the
     * real text width ([rowA] of its atlas row), turned any way, at [scale].
     */
    fun scissor(kind: Int, rowA: Float, cx: Float, cy: Float, height: Float, scale: Float, w: Int, h: Int, out: IntArray) {
        val h0 = height * h
        val th = h0 * .60f
        val (hx, hy) = if (kind == 0) {
            val wid = h0 * .95f + rowA * th + h0 * .70f
            (wid * .5f + h0) to (h0 * 1.2f)
        } else {
            val wid = rowA * th + h0 * .95f
            (wid * .5f + h0) to (h0 * 1.25f + h0)
        }
        val r = kotlin.math.hypot(hx, hy) * max(scale, 0f) + 2f
        val px = cx * w
        val py = cy * h
        out[0] = (px - r).toInt().coerceIn(0, w)
        out[1] = (py - r).toInt().coerceIn(0, h)
        out[2] = kotlin.math.ceil(px + r).toInt().coerceIn(0, w)
        out[3] = kotlin.math.ceil(py + r).toInt().coerceIn(0, h)
    }

    private fun smooth(x: Float): Float {
        val k = x.coerceIn(0f, 1f)
        return k * k * (3f - 2f * k)
    }

    private fun backOut(x: Float): Float {
        val s = 1.70158f
        val t = x - 1f
        return 1f + t * t * ((s + 1f) * t + s)
    }
}

/**
 * Sticker pass: still over the finished frame, premultiplied (ONE, ONE_MINUS_SRC_ALPHA).
 * Distances in frame pixels with one-pixel edges; no derivatives.
 */
internal object CoverStickerShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;

uniform sampler2D uText;   // CoverPlayerText atlas: row 0 sound text, row 1 question
uniform vec2 uRes;         // target size in pixels
uniform int uKind;         // 0 sound badge, 1 question bubble
uniform vec4 uState;       // alpha, scale, tilt (rad), seconds since it came in
uniform vec3 uPos;         // centre x, centre y (frame fractions, y from top), height (frame heights)
uniform vec3 uColor;       // accent colour
uniform vec4 uRowA;        // text width / height per atlas row
uniform vec4 uRowW;        // share of the atlas width per row

void over(inout vec4 o, vec3 c, float a) {
    a = clamp(a, 0.0, 1.0);
    o = vec4(c * a, a) + o * (1.0 - a);
}

float fill(float d) { return clamp(0.5 - d, 0.0, 1.0); }

float sdBox(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float sdTri(vec2 p, vec2 a, vec2 b, vec2 c) {
    vec2 e0 = b - a, e1 = c - b, e2 = a - c;
    vec2 v0 = p - a, v1 = p - b, v2 = p - c;
    vec2 q0 = v0 - e0 * clamp(dot(v0, e0) / dot(e0, e0), 0.0, 1.0);
    vec2 q1 = v1 - e1 * clamp(dot(v1, e1) / dot(e1, e1), 0.0, 1.0);
    vec2 q2 = v2 - e2 * clamp(dot(v2, e2) / dot(e2, e2), 0.0, 1.0);
    float s = sign(e0.x * e2.y - e0.y * e2.x);
    vec2 d = min(min(vec2(dot(q0, q0), s * (v0.x * e0.y - v0.y * e0.x)),
                     vec2(dot(q1, q1), s * (v1.x * e1.y - v1.y * e1.x))),
                     vec2(dot(q2, q2), s * (v2.x * e2.y - v2.y * e2.x)));
    return -sqrt(d.x) * sign(d.y);
}

float textRow(int row, vec2 px, float x0, float cy, float h, float scale) {
    float a = uRowA[row];
    if (a <= 0.0 || h <= 0.0) return 0.0;
    float w = h * a;
    vec2 l = (px - vec2(x0, cy - h * 0.5)) / vec2(w, h);
    if (l.x < 0.0 || l.y < 0.0 || l.x > 1.0 || l.y > 1.0) return 0.0;
    vec2 uv = vec2(l.x * uRowW[row], (float(row) + l.y) * 0.25);
    return textureLod(uText, uv, max(log2(160.0 / max(h * scale, 1.0)), 0.0)).a;
}

void main() {
    vec2 px = vec2(vUv.x, 1.0 - vUv.y) * uRes;   // pixels, y down
    vec4 o = vec4(0.0);
    float alpha = uState.x;
    float scale = max(uState.y, 1e-3);
    float H0 = uPos.z * uRes.y;
    if (alpha <= 0.0 || H0 * scale < 1.0) { frag = o; return; }
    vec2 C = uPos.xy * uRes;
    // Unscaled, untilted pixel around the sticker's centre.
    float cs = cos(uState.z), sn = sin(uState.z);
    vec2 v = (px - C) / scale;
    vec2 p = vec2(cs * v.x + sn * v.y, -sn * v.x + cs * v.y);
    float aa = 1.0 / scale;
    float th = H0 * 0.60;
    if (uKind == 0) {
        // Sound badge: dark pill, accent rim, a speaker with waves lighting one by one.
        float iconW = H0 * 0.95;
        float wT = uRowA.x * th;
        float W = iconW + wT + H0 * 0.70;
        if (abs(p.x) > W * 0.5 + H0 || abs(p.y) > H0 * 1.2) { frag = o; return; }
        float ds = sdBox(p - vec2(0.0, H0 * 0.10), vec2(W, H0) * 0.5, H0 * 0.5);
        over(o, vec3(0.0), (1.0 - smoothstep(-H0 * 0.1, H0 * 0.35, ds)) * 0.35 * alpha);
        float d = sdBox(p, vec2(W, H0) * 0.5, H0 * 0.5) / aa;
        over(o, vec3(0.06, 0.06, 0.07), fill(d) * 0.90 * alpha);
        over(o, uColor, fill(abs(d + 1.5) - 1.2) * alpha);
        float x0 = -W * 0.5 + H0 * 0.38;
        vec2 sc = vec2(x0 + H0 * 0.18, 0.0);
        float u = H0 * 0.20;
        float dsp = min(sdBox(p - sc, vec2(0.30, 0.34) * u, 0.05 * u),
                        sdTri(p, sc + vec2(0.10, -0.34) * u, sc + vec2(1.05, -0.95) * u, sc + vec2(1.05, 0.95) * u));
        dsp = min(dsp, sdBox(p - sc - vec2(0.75 * u, 0.0), vec2(0.30, 0.95) * u, 0.0));
        over(o, vec3(1.0), fill(dsp / aa) * alpha);
        // Three waves, each lighting in turn (media time since the badge came in).
        vec2 wc = sc + vec2(1.15 * u, 0.0);
        vec2 q = p - wc;
        float cosA = q.x / max(length(q), 1e-4);   // cos of the angle from the speaker's axis
        for (int i = 0; i < 3; i++) {
            float fi = float(i);
            float r = (0.75 + 0.55 * fi) * u;
            float dw = abs(length(q) - r) - 0.11 * u;
            float lit = 0.35 + 0.65 * smoothstep(0.0, 0.15, fract(uState.w * 1.4 - fi * 0.22)) *
                (1.0 - smoothstep(0.35, 0.6, fract(uState.w * 1.4 - fi * 0.22)));
            float wedge = step(q.x, r + 2.0) * smoothstep(0.58, 0.70, cosA);
            over(o, vec3(1.0), fill(dw / aa) * wedge * step(0.0, q.x) * lit * alpha);
        }
        float tx = x0 + iconW;
        over(o, vec3(1.0), textRow(0, p + vec2(0.0, 0.0), tx, 0.0, th, scale) * alpha);
    } else {
        // Question bubble: white rounded box with a tail and an accent bar, dark text.
        float wT = uRowA.y * th;
        float W = wT + H0 * 0.95;
        float Hb = H0 * 1.25;
        if (abs(p.x) > W * 0.5 + H0 || abs(p.y) > Hb + H0) { frag = o; return; }
        vec2 tail0 = vec2(-W * 0.5 + H0 * 0.55, Hb * 0.5 - H0 * 0.05);
        float dbox = sdBox(p, vec2(W, Hb) * 0.5, H0 * 0.32);
        float dtail = sdTri(p, tail0, tail0 + vec2(H0 * 0.55, 0.0), tail0 + vec2(H0 * 0.05, H0 * 0.55));
        float d = min(dbox, dtail);
        over(o, vec3(0.0), (1.0 - smoothstep(-H0 * 0.1, H0 * 0.40, d - H0 * 0.08)) * 0.35 * alpha);
        over(o, vec3(0.98), fill(d / aa) * alpha);
        float bar = sdBox(p - vec2(-W * 0.5 + H0 * 0.30, 0.0), vec2(H0 * 0.07, Hb * 0.30), H0 * 0.07);
        over(o, uColor, fill(bar / aa) * alpha);
        over(o, vec3(0.06, 0.06, 0.08), textRow(1, p, -W * 0.5 + H0 * 0.55, 0.0, th, scale) * alpha);
    }
    frag = o;
}
"""
}
