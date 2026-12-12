package com.eterno.visualizer

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

/**
 * Block 26 (1.26.0): the animated "Inscreva-se" button. A generic pill drawn from
 * scratch (no platform mark): it pops in at a chosen media second, a pointer comes
 * in and taps it, it turns into the "subscribed" state, a bell next to it rings,
 * then it leaves. Optionally it comes back every N seconds.
 *
 * Pure math shared by the renderer and the JVM tests. Everything depends only on
 * media time, so the preview and the MP4 match frame for frame.
 */
internal object CoverSubscribe {
    /** Panel subtitle while the button is on: when it shows and how often it comes back. */
    fun summary(c: CoverStageControls): String =
        "Aos ${formatSubTime(c.subAt)}" + (if (c.subEvery > 0f) " · a cada ${c.subEvery.toInt()} s" else "")
    /** Seconds one appearance lasts, from pop-in to gone. */
    const val LENGTH = 4.6f
    const val MIN_EVERY = 10f
    const val MAX_EVERY = 300f
    const val MAX_AT = 3600f
    const val MAX_TEXT = 24

    /** Ready-made texts (button, after the tap); the user can still edit both. */
    enum class Language(val label: String, val text: String, val done: String) {
        PT("Português", "INSCREVA-SE", "INSCRITO"),
        EN("English", "SUBSCRIBE", "SUBSCRIBED")
    }

    /** The preset whose texts match [c], or null for custom texts. */
    fun languageOf(c: CoverStageControls): Language? =
        Language.values().firstOrNull { it.text == c.subText && it.done == c.subDoneText }

    // Timeline (seconds after the appearance starts).
    private const val POP = .45f
    private const val CURSOR_IN = .35f
    private const val CURSOR_TRAVEL = .60f
    private const val PRESS = 1.05f
    private const val PRESS_LEN = .25f
    private const val SWITCH = 1.15f
    private const val SWITCH_LEN = .12f
    private const val CURSOR_OUT = 1.60f
    private const val BELL_IN = 1.45f
    private const val RING = 1.70f
    private const val OUT_LEN = .40f

    /** Pill height in frame heights for [size] 0..1. */
    fun height(c: CoverStageControls): Float = .045f + .07f * c.subSize.coerceIn(0f, 1f)

    /** Repeat period in seconds, 0 = shown once. */
    fun period(c: CoverStageControls): Float =
        if (c.subEvery <= 0f) 0f else c.subEvery.coerceIn(MIN_EVERY, MAX_EVERY)

    /**
     * Seconds since the current appearance started at [timeSec], or -1 when the button
     * is not on screen. Uses double maths so a long song keeps the cadence exact.
     */
    fun age(c: CoverStageControls, timeSec: Float): Float {
        if (!c.subEnabled) return -1f
        val t = timeSec.toDouble()
        // 1.30.0: never over the opening card.
        val at = max(c.subAt.coerceIn(0f, MAX_AT), CoverOpening.end(c)).toDouble()
        if (t < at) return -1f
        val p = period(c).toDouble()
        val a = if (p <= 0.0) t - at else (t - at) - floor((t - at) / p) * p
        return if (a >= LENGTH) -1f else a.toFloat()
    }

    /**
     * Writes the animation state at [timeSec] into [out] (8 floats):
     * [0] alpha, [1] scale, [2] subscribed (0..1), [3] click ripple (0..1, 0 = none),
     * [4] pointer arrival (0..1), [5] pointer alpha, [6] bell in (0..1), [7] bell angle (rad).
     * Returns the alpha (0 = nothing to draw).
     */
    fun state(c: CoverStageControls, timeSec: Float, out: FloatArray): Float {
        out.fill(0f)
        val a = age(c, timeSec)
        if (a < 0f) return 0f
        val fadeOut = 1f - smooth((a - (LENGTH - OUT_LEN)) / OUT_LEN)
        val alpha = smooth(a / .25f) * fadeOut
        // Pop with a small overshoot, a dip when pressed, a shrink on the way out.
        val pop = backOut((a / POP).coerceIn(0f, 1f))
        val press = bump(a, PRESS, PRESS_LEN)
        out[0] = alpha
        out[1] = max(pop * (1f - .08f * press) * (.85f + .15f * fadeOut), 0f)
        out[2] = smooth((a - SWITCH) / SWITCH_LEN)
        if (c.subCursor) {
            out[3] = if (a >= PRESS && a < PRESS + .5f) (a - PRESS) / .5f else 0f
            out[4] = smooth((a - CURSOR_IN) / CURSOR_TRAVEL)
            out[5] = smooth((a - CURSOR_IN) / .2f) * (1f - smooth((a - CURSOR_OUT) / .4f))
        }
        if (c.subBell) {
            out[6] = backOut(((a - BELL_IN) / .3f).coerceIn(0f, 1f))
            val r = a - RING
            out[7] = if (r > 0f) (.45f * sin(r * 2f * PI.toFloat() * 3.2f) * exp(-r * 2.2f)) else 0f
        }
        return alpha
    }

    /**
     * Estimated box of the button (frame units, centre origin, y up: x0, y0, x1, y1),
     * used by the safe-zone guide. The real width needs the text texture, so the text
     * is estimated at .62 of the pill height per character, generous like the others.
     */
    fun box(c: CoverStageControls, aspect: Float): FloatArray {
        val h = height(c)
        val chars = max(c.subText.length, c.subDoneText.length + 2).coerceAtLeast(4)
        var w = h * (.40f * chars + .9f)
        if (c.subBell) w += h * 1.2f
        val cx = (c.subX.coerceIn(0f, 1f) - .5f) * aspect
        val cy = .5f - c.subY.coerceIn(0f, 1f)
        val hh = h * .5f + h * .12f
        return floatArrayOf(cx - w * .5f, cy - hh, cx + w * .5f, cy + hh)
    }

    /**
     * Pixel rect (left, top, right, bottom; y down) that holds everything the shader
     * can draw, for a scissor: the same layout as the shader from the real text widths
     * ([rowA] = atlas width/height of rows 0 and 1), plus the pop overshoot, the
     * shadow, the pointer's path and the click ripple.
     */
    fun scissor(c: CoverStageControls, w: Int, h: Int, rowA0: Float, rowA1: Float, out: IntArray) {
        val h0 = height(c) * h
        val th = h0 * .60f
        val pillW = max(max(rowA0 * th, rowA1 * th + h0 * .42f) + h0 * .55f, h0 * 2.2f)
        val groupW = pillW + (if (c.subBell) h0 * 1.22f else 0f)
        val cx = c.subX.coerceIn(0f, 1f) * w
        val cy = c.subY.coerceIn(0f, 1f) * h
        val k = 1.15f // backOut overshoot and slack
        val half = groupW * .5f * k
        out[0] = (cx - half - h0 * .6f).toInt().coerceIn(0, w)
        out[2] = (cx + half + h0 * 2.8f).toInt().coerceIn(0, w)
        out[1] = (cy - h0 * 1.3f).toInt().coerceIn(0, h)
        out[3] = (cy + h0 * 3.4f).toInt().coerceIn(0, h)
    }

    private fun smooth(x: Float): Float {
        val k = x.coerceIn(0f, 1f)
        return k * k * (3f - 2f * k)
    }

    /** Ease out with a light overshoot (back easing), 0 -> 1. */
    private fun backOut(x: Float): Float {
        val s = 1.70158f
        val t = x - 1f
        return 1f + t * t * ((s + 1f) * t + s)
    }

    /** 0 -> 1 -> 0 over [len] seconds starting at [start]. */
    private fun bump(a: Float, start: Float, len: Float): Float {
        val x = (a - start) / len
        return if (x <= 0f || x >= 1f) 0f else sin(x * PI.toFloat())
    }
}

/**
 * Subscribe button pass: drawn over the finished frame, after the end screen, still
 * (no camera shake), premultiplied (blend ONE, ONE_MINUS_SRC_ALPHA). Distances are in
 * frame pixels with one-pixel edges; no derivatives.
 */
internal object CoverSubscribeShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;

uniform sampler2D uText;   // CoverPlayerText atlas: row 0 button text, row 1 subscribed text
uniform vec2 uRes;         // target size in pixels
uniform vec4 uStateA;      // alpha, scale, subscribed 0..1, click ripple 0..1
uniform vec4 uStateB;      // pointer arrival, pointer alpha, bell in, bell angle (rad)
uniform vec3 uPos;         // centre x, centre y (frame fractions, y from top), pill height (frame heights)
uniform vec3 uColor;       // button colour
uniform vec2 uFlags;       // bell on, pointer on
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

float sdSegment(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a;
    vec2 ba = b - a;
    float h = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
    return length(pa - ba * h);
}

float sdTriangle(vec2 p, vec2 p0, vec2 p1, vec2 p2) {
    vec2 e0 = p1 - p0, e1 = p2 - p1, e2 = p0 - p2;
    vec2 v0 = p - p0, v1 = p - p1, v2 = p - p2;
    vec2 pq0 = v0 - e0 * clamp(dot(v0, e0) / dot(e0, e0), 0.0, 1.0);
    vec2 pq1 = v1 - e1 * clamp(dot(v1, e1) / dot(e1, e1), 0.0, 1.0);
    vec2 pq2 = v2 - e2 * clamp(dot(v2, e2) / dot(e2, e2), 0.0, 1.0);
    float s = sign(e0.x * e2.y - e0.y * e2.x);
    vec2 d = min(min(vec2(dot(pq0, pq0), s * (v0.x * e0.y - v0.y * e0.x)),
                     vec2(dot(pq1, pq1), s * (v1.x * e1.y - v1.y * e1.x))),
                     vec2(dot(pq2, pq2), s * (v2.x * e2.y - v2.y * e2.x)));
    return -sqrt(d.x) * sign(d.y);
}

// One atlas row with its left edge at x0 and vertical centre cy (pixels, y down).
float textRow(int row, vec2 px, float x0, float cy, float h) {
    float a = uRowA[row];
    if (a <= 0.0 || h <= 0.0) return 0.0;
    float w = h * a;
    vec2 l = (px - vec2(x0, cy - h * 0.5)) / vec2(w, h);
    if (l.x < 0.0 || l.y < 0.0 || l.x > 1.0 || l.y > 1.0) return 0.0;
    vec2 uv = vec2(l.x * uRowW[row], (float(row) + l.y) * 0.25);
    // Mip from the on-screen height (the pop scales the text).
    return textureLod(uText, uv, max(log2(160.0 / max(h * uStateA.y, 1.0)), 0.0)).a;
}

// Bell in units of its size (y down, origin at the bell's centre), signed distance.
float sdBell(vec2 q) {
    float dome = length(q - vec2(0.0, -0.12)) - 0.36;
    float k = clamp((q.y + 0.12) / 0.50, 0.0, 1.0);
    float body = max(abs(q.x) - mix(0.36, 0.50, k), abs(q.y - 0.13) - 0.25) * 0.94;
    float rim = sdBox(q - vec2(0.0, 0.40), vec2(0.58, 0.05), 0.05);
    float knob = length(q - vec2(0.0, -0.53)) - 0.08;
    float clap = length(q - vec2(0.0, 0.56)) - 0.11;
    return min(min(min(dome, body), min(rim, knob)), clap);
}

void main() {
    vec2 px = vec2(vUv.x, 1.0 - vUv.y) * uRes;   // pixels, y down
    vec4 o = vec4(0.0);
    float alpha = uStateA.x;
    float scale = uStateA.y;
    float done = uStateA.z;
    float H0 = uPos.z * uRes.y;
    float H = H0 * scale;
    if (alpha <= 0.0 || H < 1.0) { frag = o; return; }

    // Layout (unscaled pill height H0, then scaled about the group centre).
    float th = H0 * 0.60;                          // atlas row height (glyphs ~.65 of it)
    float wA = uRowA.x * th;
    float wB = uRowA.y * th + H0 * 0.42;           // check mark room
    float pillW = max(max(wA, wB) + H0 * 0.55, H0 * 2.2);
    float bellOn = uFlags.x;
    float gap = H0 * 0.22;
    float groupW = pillW + bellOn * (gap + H0);
    vec2 C = uPos.xy * uRes;
    vec2 p = (px - C) / scale + C;                 // unscaled pixel
    float left = C.x - groupW * 0.5;
    vec2 pc = vec2(left + pillW * 0.5, C.y);       // pill centre
    vec2 bc = vec2(left + pillW + gap + H0 * 0.5, C.y);
    float aa = 1.0 / scale;                        // one frame pixel in unscaled units

    // Soft shadow.
    float ds = sdBox(p - pc - vec2(0.0, H0 * 0.10), vec2(pillW, H0) * 0.5, H0 * 0.5);
    over(o, vec3(0.0), (1.0 - smoothstep(-H0 * 0.1, H0 * 0.35, ds)) * 0.35 * alpha);

    // Pill: colour, then dark grey once subscribed.
    float d = sdBox(p - pc, vec2(pillW, H0) * 0.5, H0 * 0.5) / aa;
    vec3 grey = vec3(0.16, 0.16, 0.17);
    vec3 body = mix(uColor, grey, done);
    over(o, body, fill(d) * alpha * mix(1.0, 0.92, done));
    // A light top sheen.
    float sheen = (1.0 - smoothstep(pc.y - H0 * 0.5, pc.y, p.y)) * 0.10 * (1.0 - done);
    over(o, vec3(1.0), sheen * fill(d) * alpha);

    // Texts: the button text, then the check mark and the subscribed text.
    float tA = textRow(0, p, pc.x - wA * 0.5, pc.y, th);
    over(o, vec3(1.0), tA * (1.0 - done) * alpha);
    float x0 = pc.x - wB * 0.5;
    vec2 ck = vec2(x0 + H0 * 0.16, pc.y);
    float s = H0 * 0.13;
    float dc = min(sdSegment(p, ck + vec2(-1.0, 0.0) * s, ck + vec2(-0.2, 0.8) * s),
                   sdSegment(p, ck + vec2(-0.2, 0.8) * s, ck + vec2(1.3, -0.9) * s)) - H0 * 0.035;
    vec3 soft = vec3(0.86);
    over(o, soft, fill(dc / aa) * done * alpha);
    float tB = textRow(1, p, x0 + H0 * 0.42, pc.y, th);
    over(o, soft, tB * done * alpha);

    // Bell button: dark disc, the bell swinging from its top, two ring marks while ringing.
    if (bellOn > 0.5 && uStateB.z > 0.0) {
        float bin = uStateB.z;
        float r = H0 * 0.5 * bin;
        float db = (length(p - bc) - r) / aa;
        over(o, vec3(0.12, 0.12, 0.13), fill(db) * 0.92 * alpha);
        float bs = H0 * 0.48 * bin;
        if (bs > 0.5) {
            vec2 q = (p - bc) / bs;
            vec2 piv = vec2(0.0, -0.55);
            float ang = uStateB.w;
            float cs = cos(ang), sn = sin(ang);
            vec2 v = q - piv;
            vec2 qr = vec2(cs * v.x + sn * v.y, -sn * v.x + cs * v.y) + piv;
            float dbell = sdBell(qr) * bs / aa;
            over(o, vec3(1.0), fill(dbell) * alpha);
            float ringing = clamp(abs(ang) * 4.0, 0.0, 1.0);
            vec2 m = vec2(abs(q.x), q.y);
            float arc = abs(length(m - vec2(0.0, -0.05)) - 0.80) * bs - H0 * 0.022;
            float wedge = smoothstep(0.55, 0.85, m.x / max(length(m - vec2(0.0, -0.05)), 1e-4));
            over(o, vec3(1.0), fill(arc / aa) * wedge * ringing * 0.9 * alpha);
        }
    }

    // Pointer: an arrow that glides in to the pill and taps it, with a click ripple.
    if (uFlags.y > 0.5 && uStateB.y > 0.0) {
        vec2 tip = pc + vec2(pillW * 0.18, H0 * 0.12);
        float arrive = uStateB.x;
        tip += vec2(1.6, 1.9) * H0 * (1.0 - arrive);
        float press = uStateA.w > 0.0 ? sin(min(uStateA.w * 2.0, 1.0) * 3.14159) : 0.0;
        float u = H0 * 0.62 * (1.0 - 0.12 * press);
        vec2 q = (p - tip) / u;
        float da = min(sdTriangle(q, vec2(0.0), vec2(0.0, 1.0), vec2(0.70, 0.72)),
                       sdBox(q - vec2(0.36, 0.95), vec2(0.07, 0.24), 0.03) * 1.0);
        float dpx = da * u / aa;
        float pa = uStateB.y * alpha;
        over(o, vec3(0.0), fill(dpx - 1.6) * 0.85 * pa);
        over(o, vec3(1.0), fill(dpx) * pa);
        if (uStateA.w > 0.0) {
            float ph = uStateA.w;
            float rr = abs(length(p - tip) - H0 * (0.15 + 0.55 * ph)) - H0 * 0.03 * (1.0 - ph);
            over(o, vec3(1.0), fill(rr / aa) * (1.0 - ph) * 0.8 * alpha);
        }
    }
    frag = o;
}
"""
}
