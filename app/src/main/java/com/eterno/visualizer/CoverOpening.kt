package com.eterno.visualizer

import kotlin.math.max

/** Looks of the opening title card (1.30.0). */
enum class CoverOpenStyle(val label: String, val subtitle: String, val shaderValue: Float) {
    CINEMA("Cinema", "Tela preta que abre do meio para as bordas, com o título surgindo do desfoque", 0f),
    GLASS("Vidro", "O vídeo escurecido atrás, o título subindo e uma linha de cor crescendo", 1f),
    NEON("Neon", "O título acende piscando como um letreiro, com brilho na cor escolhida", 2f)
}

/**
 * Opening title card (1.30.0): kicker, title, accent line and subtitle over the first
 * seconds of the video, then it opens onto the stage. Pure maths of the media time, so
 * the preview and the MP4 match; the pass is drawn still over the final frame.
 */
internal object CoverOpening {
    const val MIN_SECONDS = 2f
    const val MAX_SECONDS = 8f
    const val MAX_TEXT = 60
    /** The atlas keeps 40 characters of the kicker row. */
    const val MAX_KICKER = 40
    /** Seconds the card takes to open at the end. */
    const val OUT = .8f
    const val STATE_SIZE = 6

    /**
     * Seconds the stage's intro (and what waits for it: song name, player entrance) is
     * pushed back, so the card opens onto the stage coming in instead of a black one.
     */
    fun delay(c: CoverStageControls): Float =
        if (c.openEnabled) (c.openSeconds.coerceIn(MIN_SECONDS, MAX_SECONDS) - OUT).coerceAtLeast(0f) else 0f

    /** Media second the card is gone (0 when off): the subscribe button waits for it. */
    fun end(c: CoverStageControls): Float =
        if (c.openEnabled) c.openSeconds.coerceIn(MIN_SECONDS, MAX_SECONDS) else 0f

    fun title(c: CoverStageControls, songTitle: String): String =
        c.openTitle.trim().ifEmpty { songTitle.trim() }

    fun subtitle(c: CoverStageControls, songArtist: String): String =
        c.openSubtitle.trim().ifEmpty { songArtist.trim() }

    /**
     * At media second [t]: out[0] kicker, [1] title, [2] line, [3] subtitle (0..1 each,
     * coming in), [4] backdrop (1 closed .. 0 open), [5] opening progress 0..1. Returns
     * false when the card is not on screen.
     */
    fun state(c: CoverStageControls, t: Float, out: FloatArray): Boolean {
        out.fill(0f)
        if (!c.openEnabled) return false
        val len = c.openSeconds.coerceIn(MIN_SECONDS, MAX_SECONDS)
        if (t < 0f || t >= len) return false
        // Short cards squeeze the entrances so the title is in before the card opens.
        val k = ((len - OUT) / 2.7f).coerceIn(.45f, 1f)
        out[0] = smooth((t - .15f * k) / (.5f * k))
        out[1] = smooth((t - .30f * k) / (.8f * k))
        out[2] = smooth((t - .55f * k) / (.6f * k))
        out[3] = smooth((t - .80f * k) / (.5f * k))
        out[5] = smooth((t - (len - OUT)) / OUT)
        out[4] = 1f - out[5]
        return true
    }

    /**
     * Layout for a frame of [aspect] (w/h), as frame-height fractions from the top:
     * out[0] kicker y, [1] kicker h, [2] title y, [3] title h, [4] line y,
     * [5] line half width (frame-width fraction), [6] subtitle y, [7] subtitle h.
     */
    fun layout(aspect: Float, out: FloatArray) {
        if (aspect < 1.2f) {
            val k = max(aspect / (9f / 16f), .6f).coerceAtMost(1.3f)
            out[0] = .405f; out[1] = .018f * k
            out[2] = .462f; out[3] = .052f * k
            out[4] = .505f; out[5] = .20f
            out[6] = .538f; out[7] = .026f * k
        } else {
            val k = (aspect / (16f / 9f)).coerceIn(.7f, 1f)
            out[0] = .350f; out[1] = .034f * k
            out[2] = .465f; out[3] = .11f * k
            out[4] = .552f; out[5] = .09f
            out[6] = .612f; out[7] = .046f * k
        }
    }

    private fun smooth(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

/**
 * Opening card pass: drawn over the finished frame, still, premultiplied (blend ONE,
 * ONE_MINUS_SRC_ALPHA). Text from a CoverPlayerText atlas: row 0 title, 1 subtitle,
 * 2 kicker (upper case, spaced). Explicit LODs only, no derivatives.
 */
internal object CoverOpeningShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;

uniform sampler2D uText;
uniform vec2 uRes;          // target size in pixels
uniform vec4 uIn;           // kicker, title, line, subtitle (0..1)
uniform vec2 uOut;          // backdrop (1 closed), opening progress
uniform float uStyle;       // 0 cinema, 1 glass, 2 neon
uniform vec3 uAccent;
uniform float uTime;        // media seconds
uniform vec4 uLayA;         // kicker y, kicker h, title y, title h (frame heights, from top)
uniform vec4 uLayB;         // line y, line half width (frame widths), subtitle y, subtitle h
uniform vec4 uRowA;         // text width / height per atlas row
uniform vec4 uRowW;         // share of the atlas width per row

void over(inout vec4 o, vec3 c, float a) {
    a = clamp(a, 0.0, 1.0);
    o = vec4(c * a, a) + o * (1.0 - a);
}

float hash(float n) { return fract(sin(n * 12.9898) * 43758.5453); }

// One atlas row centred at c (pixels, y down), line height h pixels, extra blur in mip
// levels. A blurred read reaches past the text box by the blur's own width, clamped to
// the row so it never picks up the next atlas row.
float textAt(int row, vec2 px, vec2 c, float h, float blur) {
    float a = uRowA[row];
    if (a <= 0.0 || h <= 0.0) return 0.0;
    h = min(h, uRes.x * 0.86 / a);
    float w = h * a;
    vec2 l = (px - (c - vec2(w, h) * 0.5)) / vec2(w, h);
    float lod = max(log2(160.0 / h), 0.0);
    float m = blur > 0.0 ? exp2(lod + blur) * 0.6 / 160.0 : 0.0;
    if (l.x < -m / a || l.y < -m || l.x > 1.0 + m / a || l.y > 1.0 + m) return 0.0;
    float hv = 0.5 / 640.0;
    vec2 uv = vec2(clamp(l.x * uRowW[row], 0.0, uRowW[row]),
                   clamp((float(row) + l.y) * 0.25, float(row) * 0.25 + hv, float(row + 1) * 0.25 - hv));
    // Outside the box the blurred read fades to nothing at the margin (no hard edge).
    float beyond = max(max(-l.x, l.x - 1.0) * a, max(-l.y, l.y - 1.0));
    float keep = m > 0.0 ? 1.0 - smoothstep(0.0, m, beyond) : 1.0;
    return textureLod(uText, uv, lod + blur).a * keep;
}

void main() {
    vec2 px = vec2(vUv.x, 1.0 - vUv.y) * uRes;   // pixels, y down
    vec4 o = vec4(0.0);
    float op = uOut.y;
    float fade = 1.0 - op;
    vec2 cv = vUv - 0.5;
    // Backdrop.
    if (uStyle < 0.5) {
        // Cinema: black that opens from the middle to the top and bottom edges.
        float dy = abs(px.y - 0.5 * uRes.y) - op * op * 0.5 * uRes.y * 1.04;
        over(o, vec3(0.0), clamp(dy + 0.5, 0.0, 1.0));
    } else {
        over(o, vec3(0.0), (0.70 + 0.5 * dot(cv, cv)) * uOut.x);
        over(o, uAccent, 0.10 * exp(-dot(cv, cv) * 7.0) * uOut.x);
    }
    float grow = 1.0 + 0.06 * op;
    vec2 mid = vec2(0.5 * uRes.x, 0.0);
    // Kicker: small, spaced, in the accent colour.
    float fk = uIn.x * fade;
    if (fk > 0.0) {
        vec2 c = mid + vec2(0.0, uLayA.x * uRes.y + (1.0 - uIn.x) * 0.012 * uRes.y);
        over(o, mix(uAccent, vec3(1.0), 0.25), textAt(2, px, c, uLayA.y * uRes.y * grow, 0.0) * fk);
    }
    // Title.
    float ft = uIn.y * fade;
    if (ft > 0.0) {
        float th = uLayA.w * uRes.y * grow;
        vec2 c = mid + vec2(0.0, uLayA.z * uRes.y);
        float blur = 0.0;
        float alpha = ft;
        if (uStyle < 0.5) {
            blur = (1.0 - uIn.y) * 3.5;
        } else if (uStyle < 1.5) {
            c.y += (1.0 - uIn.y) * 0.03 * uRes.y;
        } else {
            // Neon: flickers on (from media time only), then holds.
            float f = step(0.35, hash(floor(uTime * 22.0)));
            alpha = (uIn.y < 0.999 ? mix(0.15, 1.0, f) * uIn.y : 1.0) * fade;
            float glow = textAt(0, px, c, th, 3.0) + 0.6 * textAt(0, px, c, th, 4.5);
            over(o, uAccent, glow * 0.85 * alpha);
        }
        vec2 off = vec2(0.03, 0.05) * th;
        if (uStyle < 1.5) over(o, vec3(0.0), textAt(0, px - off, c, th, blur + 1.5) * 0.5 * alpha);
        vec3 tc = uStyle > 1.5 ? mix(vec3(1.0), uAccent, 0.18) : vec3(1.0);
        over(o, tc, textAt(0, px, c, th, blur) * alpha);
    }
    // Accent line growing from the centre.
    float fl = uIn.z * fade;
    if (fl > 0.0) {
        float hw = uLayB.y * uRes.x * uIn.z;
        float y = uLayB.x * uRes.y;
        float thick = max(0.0028 * uRes.y, 1.5);
        float dx = abs(px.x - 0.5 * uRes.x) - hw;
        float dy = abs(px.y - y) - thick * 0.5;
        float a = clamp(0.5 - dx, 0.0, 1.0) * clamp(0.5 - dy, 0.0, 1.0);
        over(o, uAccent, a * fl);
        if (uStyle > 1.5) over(o, uAccent, exp(-max(dy, 0.0) / thick * 0.9) * clamp(0.5 - dx, 0.0, 1.0) * 0.35 * fl);
    }
    // Subtitle.
    float fs = uIn.w * fade;
    if (fs > 0.0) {
        vec2 c = mid + vec2(0.0, uLayB.z * uRes.y + (1.0 - uIn.w) * 0.015 * uRes.y);
        float sh = uLayB.w * uRes.y * grow;
        over(o, mix(vec3(1.0), uAccent, 0.35), textAt(1, px, c, sh, 0.0) * 0.92 * fs);
    }
    frag = o;
}
"""
}
