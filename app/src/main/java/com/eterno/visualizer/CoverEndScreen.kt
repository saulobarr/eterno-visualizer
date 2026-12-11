package com.eterno.visualizer

import kotlin.math.max
import kotlin.math.min

/** Arrangements of the YouTube end screen (1.14.0). */
enum class CoverEndLayout(val label: String, val subtitle: String) {
    TWO_VIDEOS("2 vídeos + inscrever", "Dois quadros de vídeo lado a lado e o botão de inscrição embaixo"),
    ONE_VIDEO("1 vídeo + inscrever", "Inscrição à esquerda, um vídeo grande à direita"),
    SUBSCRIBE("Só inscrever", "Só o círculo de inscrição no meio, com os textos")
}

/**
 * Pure end screen math, shared by the renderer and the JVM tests.
 *
 * Coordinates are frame fractions with y from the TOP (as YouTube Studio shows them):
 * a video box is (centre x, centre y, width / frame width, height / frame height);
 * the subscribe circle is (centre x, centre y, radius / frame height).
 * Everything depends only on media time, so the preview and the MP4 match.
 */
internal object CoverEndScreen {
    const val MIN_SECONDS = 5f
    const val MAX_SECONDS = 20f
    const val MAX_TEXT = 60
    /** The song must play at least this long before the end screen starts. */
    const val MIN_LEAD = 5f
    /** Seconds each element takes to come in. */
    const val RAMP = .7f
    /** Element delays: texts and dim, video A, video B, subscribe. */
    private val DELAY = floatArrayOf(0f, .25f, .40f, .55f)

    /** Frames taller than this aspect (w/h) use the stacked arrangement. */
    fun stacked(aspect: Float): Boolean = aspect < 1.2f

    /** Media second the end screen starts, or -1 when it is off or the song is too short. */
    fun start(c: CoverStageControls, durationSec: Float): Float {
        if (!c.endEnabled) return -1f
        val len = c.endSeconds.coerceIn(MIN_SECONDS, MAX_SECONDS)
        if (durationSec < len + MIN_LEAD) return -1f
        return durationSec - len
    }

    /**
     * Writes the four element fades (0..1) into [out]: texts and dim, video A, video B,
     * subscribe. Returns the largest, 0 when nothing of the end screen is on screen.
     */
    fun fades(c: CoverStageControls, timeSec: Float, durationSec: Float, out: FloatArray): Float {
        val s = start(c, durationSec)
        var top = 0f
        for (i in 0 until 4) {
            val v = if (s < 0f) 0f else smooth((timeSec - s - DELAY[i]) / RAMP)
            out[i] = v
            top = max(top, v)
        }
        return top
    }

    /**
     * Layout for [layout] in a frame of [aspect] (w/h). Writes 16 floats into [out]:
     * [0..3] video A, [4..7] video B (width 0 = none), [8..10] subscribe circle,
     * [11] unused, [12..13] title centre and height, [14..15] subtitle centre y and height
     * (text heights are frame-height fractions; both texts are centred on x = .5 + [12]).
     */
    fun layout(layout: CoverEndLayout, aspect: Float, out: FloatArray) {
        out.fill(0f)
        val a = aspect.coerceIn(.3f, 4f)
        // A 16:9 video box of frame-width fraction w is w * a * 9/16 of the frame height.
        fun video(i: Int, cx: Float, cy: Float, w: Float) {
            out[i] = cx; out[i + 1] = cy; out[i + 2] = w; out[i + 3] = w * a * 9f / 16f
        }
        fun sub(cx: Float, cy: Float, r: Float) { out[8] = cx; out[9] = cy; out[10] = r }
        fun texts(titleY: Float, titleH: Float, subY: Float, subH: Float) {
            out[12] = titleY; out[13] = titleH; out[14] = subY; out[15] = subH
        }
        if (!stacked(a)) {
            // Narrower than 16:9 landscape keeps the boxes inside the frame.
            val k = min(a / (16f / 9f), 1f)
            when (layout) {
                CoverEndLayout.TWO_VIDEOS -> {
                    video(0, .29f, .52f, .36f); video(4, .71f, .52f, .36f)
                    sub(.5f, .85f, .085f * k)
                    texts(.15f, .075f * k, .225f, .042f * k)
                }
                CoverEndLayout.ONE_VIDEO -> {
                    video(0, .64f, .55f, .46f)
                    sub(.25f, .55f, .13f * k)
                    texts(.14f, .075f * k, .215f, .042f * k)
                }
                CoverEndLayout.SUBSCRIBE -> {
                    sub(.5f, .56f, .15f * k)
                    texts(.22f, .085f * k, .82f, .046f * k)
                }
            }
        } else {
            // Tall frames: everything stacked, sized from the frame width but never taller
            // than their slot (square frames).
            val k = min(a / (9f / 16f), 1.3f)
            fun wide(w: Float, maxH: Float) = min(w, maxH * 16f / (9f * a))
            when (layout) {
                CoverEndLayout.TWO_VIDEOS -> {
                    val w = wide(.80f, .25f)
                    video(0, .5f, .385f, w); video(4, .5f, .655f, w)
                    sub(.5f, .875f, .06f * k)
                    texts(.16f, .040f * k, .205f, .024f * k)
                }
                CoverEndLayout.ONE_VIDEO -> {
                    video(0, .5f, .45f, wide(.84f, .34f))
                    sub(.5f, .76f, .085f * k)
                    texts(.20f, .040f * k, .245f, .024f * k)
                }
                CoverEndLayout.SUBSCRIBE -> {
                    sub(.5f, .50f, .11f * k)
                    texts(.30f, .044f * k, .69f, .026f * k)
                }
            }
        }
    }

    private fun smooth(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

/**
 * End screen pass: drawn over the finished frame (after the camera POST and the lyrics),
 * so it stays still for lining up the YouTube Studio elements. Premultiplied output
 * (blend ONE, ONE_MINUS_SRC_ALPHA). No derivatives; edges use one frame pixel.
 */
internal object CoverEndScreenShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;

uniform sampler2D uText;   // CoverPlayerText atlas: row 0 title, row 1 subtitle
uniform vec2 uRes;         // target size in pixels
uniform float uDim;        // scene darkening 0..1
uniform vec4 uFade;        // texts+dim, video A, video B, subscribe (0..1)
uniform vec4 uVideoA;      // centre x, centre y (from top), width, height (frame fractions)
uniform vec4 uVideoB;      // width 0 = none
uniform vec3 uSub;         // centre x, centre y, radius (frame heights)
uniform vec4 uTexts;       // title y, title h, subtitle y, subtitle h (frame heights)
uniform float uGuides;     // 1 = draw the placeholder frames
uniform vec3 uAccent;
uniform float uTime;       // media seconds
uniform vec4 uRowA;        // text width / height per atlas row
uniform vec4 uRowW;        // share of the atlas width per row

void over(inout vec4 o, vec3 c, float a) {
    a = clamp(a, 0.0, 1.0);
    o = vec4(c * a, a) + o * (1.0 - a);
}

float sdBox(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

// One atlas row centred at c (pixels, y down), line height h pixels.
float textAt(int row, vec2 px, vec2 c, float h) {
    float a = uRowA[row];
    if (a <= 0.0 || h <= 0.0) return 0.0;
    h = min(h, uRes.x * 0.9 / a);
    float w = h * a;
    vec2 l = (px - (c - vec2(w, h) * 0.5)) / vec2(w, h);
    if (l.x < 0.0 || l.y < 0.0 || l.x > 1.0 || l.y > 1.0) return 0.0;
    vec2 uv = vec2(l.x * uRowW[row], (float(row) + l.y) * 0.25);
    return textureLod(uText, uv, max(log2(160.0 / h), 0.0)).a;
}

void videoBox(inout vec4 o, vec2 px, vec4 v, float f) {
    if (v.z <= 0.0 || f <= 0.0) return;
    vec2 c = v.xy * uRes + vec2(0.0, (1.0 - f) * 0.035 * uRes.y);
    vec2 hs = v.zw * uRes * 0.5;
    float r = 0.06 * min(hs.x, hs.y);
    float d = sdBox(px - c, hs, r);
    float inside = clamp(0.5 - d, 0.0, 1.0);
    over(o, vec3(0.03), 0.42 * inside * f);
    float bw = max(0.0035 * uRes.y, 1.5);
    over(o, uAccent, clamp(bw - abs(d), 0.0, 1.0) * 0.85 * f);
    // A play triangle in the middle.
    float s = 0.13 * hs.y;
    vec2 q = (px - c) / s;
    float tri = max(-q.x - 0.6, abs(q.y) * 1.15 + q.x * 0.66 - 0.66);
    over(o, uAccent, clamp(0.5 - tri * s, 0.0, 1.0) * 0.55 * f);
}

void main() {
    vec2 px = vec2(vUv.x, 1.0 - vUv.y) * uRes;   // pixels, y down
    vec4 o = vec4(0.0);
    // Dim with a soft vignette.
    vec2 cv = vUv - 0.5;
    over(o, vec3(0.0), uDim * uFade.x * (0.85 + 0.6 * dot(cv, cv)));

    if (uGuides > 0.5) {
        videoBox(o, px, uVideoA, uFade.y);
        videoBox(o, px, uVideoB, uFade.z);
    }
    // Subscribe circle: placeholder disc and ring, plus a pulse ring from media time.
    float fs = uFade.w;
    if (uSub.z > 0.0 && fs > 0.0) {
        float R = uSub.z * uRes.y * (0.85 + 0.15 * fs);
        float d = length(px - uSub.xy * uRes) - R;
        float bw = max(0.005 * uRes.y, 1.5);
        if (uGuides > 0.5) {
            over(o, vec3(0.03), 0.45 * clamp(0.5 - d, 0.0, 1.0) * fs);
            over(o, uAccent, clamp(bw - abs(d), 0.0, 1.0) * 0.9 * fs);
        }
        float ph = fract(uTime / 1.6);
        float dr = abs(d - ph * 0.35 * R);
        over(o, uAccent, clamp(bw * 0.8 - dr, 0.0, 1.0) * (1.0 - ph) * 0.55 * fs);
    }
    // Texts, with a soft drop shadow.
    float ft = uFade.x;
    if (ft > 0.0) {
        float rise = (1.0 - ft) * 0.025 * uRes.y;
        vec2 tc = vec2(0.5 * uRes.x, uTexts.x * uRes.y + rise);
        vec2 sc = vec2(0.5 * uRes.x, uTexts.z * uRes.y + rise);
        float th = uTexts.y * uRes.y, sh = uTexts.w * uRes.y;
        vec2 off = vec2(0.03, 0.05) * th;
        float shadow = max(textAt(0, px - off, tc, th), textAt(1, px - off * 0.6, sc, sh));
        over(o, vec3(0.0), shadow * 0.55 * ft);
        over(o, vec3(1.0), textAt(0, px, tc, th) * ft);
        over(o, mix(vec3(1.0), uAccent, 0.6), textAt(1, px, sc, sh) * 0.9 * ft);
    }
    frag = o;
}
"""
}
