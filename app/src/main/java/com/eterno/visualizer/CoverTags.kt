package com.eterno.visualizer

import kotlin.math.max
import kotlin.math.roundToInt

/** Looks of the Cover Stage progress bar (1.27.0). */
enum class CoverProgressStyle(val label: String, val subtitle: String, val shaderValue: Float) {
    LINE("Linha", "A linha fina de sempre, com a bolinha na ponta", 0f),
    WAVE("Onda", "A parte tocada ondula e cresce no kick", 1f),
    NEON("Neon", "Barra grossa com brilho que pulsa na batida", 2f),
    BLOCKS("Blocos", "Blocos que acendem um a um; o atual pisca no ritmo", 3f),
    SPECTRUM("Espectro", "A barra é feita das barras do som, mais fortes na parte tocada", 4f)
}

/**
 * Block 27 (1.27.0): the BPM / key tag and the progress timer, drawn still over the
 * finished frame (like the end screen). Pure layout maths shared with the tests and
 * the safe-zone guide; the values come from the song's analysis.
 */
internal object CoverTags {
    /** Gap from the frame edges, in frame heights. */
    const val MARGIN = .04f
    /** How far "Afastar da borda" pushes the tag inwards at 1.0 (frame heights). */
    const val PUSH = .35f

    /** Tag height in frame heights. */
    fun height(c: CoverStageControls): Float = .028f + .04f * c.tagSize.coerceIn(0f, 1f)

    /** "128 BPM · Am" from what the analysis found and what is switched on; "" = no tag. */
    fun text(c: CoverStageControls, bpm: Float, key: Int): String {
        val parts = ArrayList<String>(2)
        if (c.tagBpm && bpm.isFinite() && bpm in 40f..250f) parts += "${bpm.roundToInt()} BPM"
        if (c.tagKey) MusicalKey.name(key, c.tagNotation).takeIf { it.isNotEmpty() }?.let { parts += it }
        return parts.joinToString("  ·  ")
    }

    /** Everything [text] depends on, packed, so the renderer rebuilds the string only on change. */
    fun stateKey(c: CoverStageControls, bpm: Float, key: Int): Long {
        val b = if (bpm.isFinite()) bpm.roundToInt().coerceIn(0, 999) else 0
        return b.toLong() or ((key + 1).toLong() shl 10) or
            ((if (c.tagBpm) 1L else 0L) shl 16) or ((if (c.tagKey) 1L else 0L) shl 17) or
            (c.tagNotation.ordinal.toLong() shl 18)
    }

    /** "m:ss" digits for the shader: minute tens (-1 under 10 min), minute ones, second tens and ones. */
    fun clockDigits(seconds: Float, out: FloatArray) {
        val t = if (seconds.isFinite()) seconds.coerceIn(0f, 5999f).toInt() else 0
        val m = t / 60
        val sec = t % 60
        out[0] = if (m >= 10) (m / 10).toFloat() else -1f
        out[1] = (m % 10).toFloat()
        out[2] = (sec / 10).toFloat()
        out[3] = (sec % 10).toFloat()
    }

    /** Centre of the tag in frame fractions (x, y from the top) for a tag of [wFrac] width. */
    fun center(c: CoverStageControls, aspect: Float, wFrac: Float, out: FloatArray) {
        val h = height(c)
        val mx = MARGIN / aspect
        val my = MARGIN + c.tagOffsetY.coerceIn(0f, 1f) * PUSH
        out[0] = if (c.tagCorner.left) mx + wFrac * .5f else 1f - mx - wFrac * .5f
        out[1] = if (c.tagCorner.top) my + h * .5f else 1f - my - h * .5f
    }

    /**
     * Estimated box (frame units, centre origin, y up) for the safe-zone guide: the
     * real width needs the text texture, so ".. BPM · F#m" length is assumed.
     */
    fun box(c: CoverStageControls, aspect: Float): FloatArray {
        val h = height(c)
        val chars = (if (c.tagBpm) 7 else 0) + (if (c.tagKey) 9 else 0)
        val w = h * (.62f * .60f * max(chars, 4) + .9f)
        val ctr = FloatArray(2)
        center(c, aspect, w / aspect, ctr)
        val cx = (ctr[0] - .5f) * aspect
        val cy = .5f - ctr[1]
        return floatArrayOf(cx - w * .5f, cy - h * .5f, cx + w * .5f, cy + h * .5f)
    }

    /** Push (0..1) that puts the tag's outer side [distance] frame units from its frame edge. */
    fun pushFor(@Suppress("UNUSED_PARAMETER") c: CoverStageControls, distance: Float): Float =
        ((distance - MARGIN) / PUSH).coerceIn(0f, 1f)
}

/**
 * Tag and timer pass: premultiplied, still, after the final composite and before the
 * end screen. Distances in frame pixels; no derivatives.
 */
internal object CoverTagsShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;

uniform sampler2D uText;   // CoverPlayerText atlas: row 0 tag text, row 3 clock glyphs
uniform vec2 uRes;         // target size in pixels
uniform vec4 uTag;         // centre x, centre y (frame fractions, y from top), height (frame heights), alpha
uniform vec3 uTagColor;
uniform float uBeat;       // 0..1 beat pulse from the analysis
uniform vec4 uTimer;       // -, -, alpha, text height (frame heights)
uniform vec4 uClockA;      // elapsed digits: minute tens (-1 = none), minute ones, second tens, second ones
uniform vec4 uClockB;      // total digits, same layout
uniform vec2 uTimerY;      // timer centre y (frame fractions from top), side margin (frame heights)
uniform vec4 uRowA;        // text width / height per atlas row (row 3 = one glyph cell)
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

float textLod(float h) { return clamp(log2(160.0 / max(h, 1.0)), 0.0, 4.0); }

float textRow(int row, vec2 px, float x0, float cy, float h) {
    float a = uRowA[row];
    if (a <= 0.0 || h <= 0.0) return 0.0;
    vec2 l = (px - vec2(x0, cy - h * 0.5)) / vec2(h * a, h);
    if (l.x < 0.0 || l.y < 0.0 || l.x > 1.0 || l.y > 1.0) return 0.0;
    return textureLod(uText, vec2(l.x * uRowW[row], (float(row) + l.y) * 0.25), textLod(h)).a;
}

const float ADV = 0.52;
float glyph(int g, vec2 l, float h) {
    float cx = 0.5 + (l.x - 0.5) * (ADV / 0.75);
    // Pixels here are y down, so the row is read top to bottom (the player's is y up).
    vec2 uv = vec2((float(g) + cx) * uRowW.w, (3.0 + l.y) * 0.25);
    return textureLod(uText, uv, textLod(h)).a;
}

// "m:ss" with its left (align 0) or right (align 1) edge at pos. The digits come from
// the CPU (exact integers), so no division here can round into "0:60".
float clockMask(vec2 p, vec2 pos, float h, vec4 dg, float align) {
    float nm = dg.x >= 0.0 ? 2.0 : 1.0;
    float n = nm + 3.0;
    float adv = h * ADV;
    float fx = (p.x - (pos.x - n * adv * align)) / adv;
    if (fx < 0.0 || fx >= n || abs(p.y - pos.y) > h * 0.5) return 0.0;
    float k = floor(fx);
    float g;
    if (k < nm - 0.5) g = (nm > 1.5 && k < 0.5) ? dg.x : dg.y;
    else if (k < nm + 0.5) g = 10.0;
    else if (k < nm + 1.5) g = dg.z;
    else g = dg.w;
    return glyph(int(g + 0.5), vec2(fx - k, (p.y - pos.y) / h + 0.5), h);
}

void main() {
    vec2 px = vec2(vUv.x, 1.0 - vUv.y) * uRes;   // pixels, y down
    vec4 o = vec4(0.0);

    // BPM / key tag: dark glass pill, a dot that pulses on the beat, the text.
    if (uTag.w > 0.0 && uRowA.x > 0.0) {
        float H = uTag.z * uRes.y;
        float th = H * 0.62;
        float tw = uRowA.x * th;
        float W = tw + H * 0.95;
        vec2 c = uTag.xy * uRes;
        float d = sdBox(px - c, vec2(W, H) * 0.5, H * 0.5);
        over(o, vec3(0.0), (1.0 - smoothstep(-H * 0.1, H * 0.3, d)) * 0.25 * uTag.w);
        over(o, vec3(0.05, 0.05, 0.06), fill(d) * 0.62 * uTag.w);
        over(o, uTagColor, clamp(1.2 - abs(d + 0.6), 0.0, 1.0) * 0.35 * uTag.w);
        vec2 dc = vec2(c.x - W * 0.5 + H * 0.45, c.y);
        float dr = H * (0.11 + 0.05 * uBeat);
        over(o, uTagColor, fill(length(px - dc) - dr) * (0.55 + 0.45 * uBeat) * uTag.w);
        float t = textRow(0, px, c.x - W * 0.5 + H * 0.70, c.y, th);
        over(o, uTagColor, t * uTag.w);
    }

    // Timer above the progress line: elapsed on the left, total on the right.
    if (uTimer.z > 0.0 && uRowA.w > 0.0) {
        float h = uTimer.w * uRes.y;
        float y = uTimerY.x * uRes.y;
        float m = uTimerY.y * uRes.y;
        vec2 off = vec2(0.0, h * 0.06);
        float sh = max(clockMask(px - off, vec2(m, y), h, uClockA, 0.0),
                       clockMask(px - off, vec2(uRes.x - m, y), h, uClockB, 1.0));
        over(o, vec3(0.0), sh * 0.5 * uTimer.z);
        float a = clockMask(px, vec2(m, y), h, uClockA, 0.0);
        float b = clockMask(px, vec2(uRes.x - m, y), h, uClockB, 1.0);
        over(o, vec3(1.0), a * 0.95 * uTimer.z);
        over(o, vec3(1.0), b * 0.70 * uTimer.z);
    }
    frag = o;
}
"""
}
