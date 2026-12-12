package com.eterno.visualizer

import kotlin.math.max
import kotlin.math.min

/**
 * "Agora tocando / A seguir" toast for mixes (1.51.0), made from the track list
 * ([CoverTrackList]) even when the corner list is off: a card slides in from the left when a
 * track starts ("AGORA TOCANDO" + its title) and, a few seconds before the next one, says
 * what comes next ("A SEGUIR"). A track typed "Artist - Title" shows the artist on its own
 * line. Pure maths shared by the renderer and the JVM tests; everything from media time.
 */
internal object CoverNowPlaying {
    const val MIN_SEC = 3f
    const val MAX_SEC = 10f
    const val MAX_LABEL = 24
    const val STATE_SIZE = 4
    /** Card height in frame heights. */
    const val HEIGHT = .085f
    /** Gap between the "next" card leaving and the track starting. */
    const val GAP = .6f
    /** Shortest "now" card (slide in and out). */
    const val MIN_NOW = 1.5f
    /** A card leaves this long before the exported window ends. */
    const val END_GAP = .2f
    private const val SLIDE = .45f

    enum class Kind { NOW, NEXT }

    /** What is on screen: [track] index, [kind], seconds since it came in, its length. */
    data class Show(val track: Int, val kind: Kind, val age: Float, val length: Float)

    fun length(fx: CoverStageFx): Float =
        if (fx.nowSec.isFinite()) fx.nowSec.coerceIn(MIN_SEC, MAX_SEC) else 5f

    /**
     * The card at song second [t], or null. [startSec] is the video's first frame on the song's
     * clock (the exported window's start, 0 in the preview): a track already playing there is
     * announced from it. [notBefore] keeps it off the opening card. [endSec] is the exported
     * window's end: a card leaves before it, and a track after it is not announced.
     * Before the first listed track starts, its "next" card plays over the intro.
     */
    fun show(
        tracks: List<CoverTrackList.Track>, fx: CoverStageFx, t: Float, startSec: Float = 0f,
        notBefore: Float = 0f, endSec: Float = Float.POSITIVE_INFINITY,
    ): Show? {
        if (!fx.nowPlaying || tracks.isEmpty() || !t.isFinite()) return null
        val len = length(fx)
        val first = max(max(startSec, 0f) + .3f, notBefore)
        val cur = CoverTrackList.current(tracks, t)
        val started = t >= tracks[cur].startSec
        val stop = if (endSec.isFinite() && endSec > first) endSec - END_GAP else Float.POSITIVE_INFINITY
        var nowEnd = Float.NEGATIVE_INFINITY
        if (started) {
            val end = if (cur + 1 < tracks.size) tracks[cur + 1].startSec else Float.POSITIVE_INFINITY
            val s = max(tracks[cur].startSec, first)
            val e = min(min(s + len, end - GAP), stop)
            // Too short to slide in and out (a track nearly over when the video starts): skipped.
            if (e - s >= MIN_NOW) {
                nowEnd = e
                if (t >= s && t < e) return Show(cur, Kind.NOW, t - s, e - s)
            }
        }
        if (!fx.nowNext) return null
        val next = if (started) cur + 1 else cur
        if (next >= tracks.size) return null
        val off = tracks[next].startSec - GAP
        // A track after the video's end is not announced.
        if (off > stop) return null
        // Shortened to fit after the "now" card; skipped when too short to read.
        val s = max(max(off - len, first), nowEnd + GAP)
        if (off - s < MIN_SEC) return null
        return if (t >= s && t < off) Show(next, Kind.NEXT, t - s, off - s) else null
    }

    /**
     * Animation into [out]: [0] alpha, [1] slide 0..1 (1 = in place), [2] share of the time
     * left (the card's line), [3] seconds since it came in. Returns the alpha.
     */
    fun state(age: Float, length: Float, out: FloatArray): Float {
        out.fill(0f)
        if (age < 0f || age >= length || length <= 0f) return 0f
        val inK = easeOut(age / SLIDE)
        val outK = easeOut((length - age) / SLIDE)
        val slide = min(inK, outK)
        out[0] = min(smooth(age / .2f), smooth((length - age) / .3f))
        out[1] = slide
        out[2] = (1f - age / length).coerceIn(0f, 1f)
        out[3] = age
        return out[0]
    }

    /** "Artist - Title" into (title, artist); a plain title has no artist. */
    fun split(title: String): Pair<String, String> {
        for (sep in SEPARATORS) {
            val i = title.indexOf(sep)
            if (i <= 0) continue
            val song = title.substring(i + sep.length).trim()
            val artist = title.substring(0, i).trim()
            if (song.isNotEmpty() && artist.isNotEmpty()) return song to artist
        }
        return title.trim() to ""
    }

    private val SEPARATORS = arrayOf(" - ", " – ", " — ")

    /**
     * Card layout in pixels for a [w]x[h] frame: out[0] left, [1] centre y, [2] height,
     * [3] width, [4] text scale (1 or less, so a long title fits). [rowA] are the atlas
     * rows' text width / height (title, artist, label). [y] is the centre (frame fraction
     * from the top).
     */
    fun layout(rowA: FloatArray, y: Float, w: Int, h: Int, out: FloatArray) {
        val H = HEIGHT * h
        val textW = max(max(rowA[0] * H * TITLE, rowA[1] * H * ARTIST), rowA[2] * H * LABEL)
        val left = MARGIN * h
        val maxW = w - 2f * left
        val fixed = H * 1.25f
        val k = if (fixed + textW > maxW && textW > 0f) ((maxW - fixed) / textW).coerceIn(.3f, 1f) else 1f
        out[0] = left
        out[1] = y * h
        out[2] = H
        out[3] = min(fixed + textW * k, maxW)
        out[4] = k
    }

    /** Pixel rect (left, top, right, bottom; y down) around the card and its shadow. */
    fun scissor(box: FloatArray, w: Int, h: Int, out: IntArray) {
        val H = box[2]
        out[0] = 0
        out[1] = (box[1] - H).toInt().coerceIn(0, h)
        out[2] = kotlin.math.ceil(box[0] + box[3] + H * .5f).toInt().coerceIn(0, w)
        out[3] = kotlin.math.ceil(box[1] + H).toInt().coerceIn(0, h)
    }

    /** Text heights as shares of the card height (shared with the shader). */
    const val TITLE = .34f
    const val ARTIST = .24f
    const val LABEL = .20f
    const val MARGIN = .04f

    private fun smooth(x: Float): Float {
        val k = x.coerceIn(0f, 1f)
        return k * k * (3f - 2f * k)
    }

    private fun easeOut(x: Float): Float {
        val k = 1f - x.coerceIn(0f, 1f)
        return 1f - k * k * k
    }
}

/**
 * Toast pass: still over the finished frame, premultiplied (ONE, ONE_MINUS_SRC_ALPHA).
 * Distances in frame pixels with one-pixel edges; no derivatives.
 */
internal object CoverNowPlayingShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;

uniform sampler2D uText;   // CoverPlayerText atlas: row 0 title, 1 artist, 2 label
uniform vec2 uRes;         // target size in pixels
uniform vec4 uState;       // alpha, slide 0..1, time left 0..1, seconds since it came in
uniform vec4 uBox;         // left, centre y, height, width (pixels, y down)
uniform float uTextK;      // text scale so a long title fits
uniform float uKick;       // analysed kick 0..1.4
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

float textRow(int row, vec2 px, float x0, float cy, float h) {
    float a = uRowA[row];
    if (a <= 0.0 || h <= 0.0) return 0.0;
    float w = h * a;
    vec2 l = (px - vec2(x0, cy - h * 0.5)) / vec2(w, h);
    if (l.x < 0.0 || l.y < 0.0 || l.x > 1.0 || l.y > 1.0) return 0.0;
    vec2 uv = vec2(l.x * uRowW[row], (float(row) + l.y) * 0.25);
    return textureLod(uText, uv, max(log2(160.0 / max(h, 1.0)), 0.0)).a;
}

void main() {
    vec2 px = vec2(vUv.x, 1.0 - vUv.y) * uRes;   // pixels, y down
    vec4 o = vec4(0.0);
    float alpha = uState.x;
    float H = uBox.z;
    float W = uBox.w;
    if (alpha <= 0.0 || H < 1.0) { frag = o; return; }
    // Slides in from beyond the left edge.
    float x0 = uBox.x - (W + uBox.x + H * 0.5) * (1.0 - uState.y);
    vec2 c = vec2(x0 + W * 0.5, uBox.y);
    vec2 p = px - c;
    if (abs(p.x) > W * 0.5 + H * 0.5 || abs(p.y) > H) { frag = o; return; }
    float r = H * 0.22;
    // Soft shadow, dark glass card, accent rim.
    float ds = sdBox(p - vec2(0.0, H * 0.08), vec2(W, H) * 0.5, r);
    over(o, vec3(0.0), (1.0 - smoothstep(-H * 0.1, H * 0.4, ds)) * 0.40 * alpha);
    float d = sdBox(p, vec2(W, H) * 0.5, r);
    over(o, vec3(0.05, 0.05, 0.07), fill(d) * 0.86 * alpha);
    over(o, uColor * 0.8 + 0.2, fill(abs(d + 1.0) - 0.6) * 0.55 * alpha);
    // Accent tile with four equaliser bars (media time, a push on the kick).
    float tile = H * 0.74;
    vec2 tc = vec2(-W * 0.5 + H * 0.13 + tile * 0.5, 0.0);
    float dt = sdBox(p - tc, vec2(tile) * 0.5, H * 0.14);
    over(o, uColor, fill(dt) * alpha);
    float k = clamp(uKick, 0.0, 1.4);
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        float lv = 0.35 + 0.30 * (0.5 + 0.5 * sin(uState.w * (5.0 + 1.7 * fi) + fi * 2.1)) + 0.25 * k;
        float bh = tile * 0.62 * clamp(lv, 0.2, 1.0);
        float bx = tc.x + (fi - 1.5) * tile * 0.17;
        vec2 bc = vec2(bx, tc.y + tile * 0.31 - bh * 0.5);
        float db = sdBox(p - bc, vec2(tile * 0.10, bh * 0.5), tile * 0.03);
        over(o, vec3(0.05, 0.05, 0.07), fill(db) * alpha);
    }
    // Texts: label (accent), title, artist under it when there is one.
    float tx = tc.x + tile * 0.5 + H * 0.16;
    float kT = uTextK;
    bool artist = uRowA.y > 0.0;
    float yLabel = artist ? -H * 0.27 : -H * 0.17;
    float yTitle = artist ? H * 0.02 : H * 0.12;
    over(o, uColor * 0.85 + 0.15, textRow(2, p, tx, yLabel, H * 0.20 * kT) * alpha);
    over(o, vec3(1.0), textRow(0, p, tx, yTitle, H * 0.34 * kT) * alpha);
    if (artist) over(o, vec3(0.72, 0.72, 0.76), textRow(1, p, tx, H * 0.29, H * 0.24 * kT) * alpha);
    // Time left: a thin accent line along the bottom inside the card.
    float lineW = (W - r * 2.0) * uState.z;
    vec2 lc = vec2(-W * 0.5 + r + lineW * 0.5, H * 0.5 - H * 0.06);
    float dl = sdBox(p - lc, vec2(lineW * 0.5, H * 0.018), H * 0.018);
    if (lineW > 0.5) over(o, uColor, fill(dl) * 0.9 * alpha);
    frag = o;
}
"""
}
