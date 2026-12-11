package com.eterno.visualizer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.opengl.GLES30
import android.opengl.GLUtils
import kotlin.math.abs
import kotlin.math.max

/**
 * Track list for mixes and playlists (1.31.0).
 *
 * The creator types one track per line ("3:25 Title"); the list is drawn still in a
 * corner with the playing track highlighted, and the same lines become the YouTube
 * chapters for the description. Which track is playing, the scroll and the highlight
 * all come from the media time, so the preview and the MP4 match.
 */
internal object CoverTrackList {
    const val MAX_TRACKS = 40
    const val MAX_TITLE = 60
    const val MAX_TEXT = 4000
    const val MIN_ROWS = 3
    const val MAX_ROWS = 8
    /** Atlas slots: the visible rows plus one for the scroll. */
    const val SLOTS = MAX_ROWS + 1
    const val MARGIN = .04f
    const val PUSH = .35f
    /** Seconds the list takes to scroll and the highlight to move. */
    const val MOVE = .6f
    /** YouTube's rules for description chapters. */
    const val YT_MIN_CHAPTERS = 3
    const val YT_MIN_SECONDS = 10f
    const val STATE_SIZE = 8

    data class Track(val startSec: Float, val title: String)

    private val LINE = Regex("""^(?:(\d{1,2}):)?(\d{1,3}):(\d{2})\s*(?:[-–—|•.]\s*)?(.*)$""")

    /** Parses one track per line; lines without a time are skipped. Sorted by start, one per second. */
    fun parse(text: String): List<Track> {
        val out = ArrayList<Track>()
        for (raw in text.take(MAX_TEXT).lineSequence()) {
            val m = LINE.find(raw.trim()) ?: continue
            val h = m.groupValues[1].toIntOrNull() ?: 0
            val mm = m.groupValues[2].toInt()
            val ss = m.groupValues[3].toInt()
            if (ss >= 60 || (m.groupValues[1].isNotEmpty() && mm >= 60)) continue
            val title = m.groupValues[4].trim().take(MAX_TITLE).ifEmpty { "Faixa ${out.size + 1}" }
            out += Track((h * 3600 + mm * 60 + ss).toFloat(), title)
        }
        return out.sortedBy { it.startSec }.distinctBy { it.startSec }.take(MAX_TRACKS)
    }

    /** Index of the track playing at [t] (the first one before it starts). */
    fun current(tracks: List<Track>, t: Float): Int {
        var i = 0
        while (i + 1 < tracks.size && tracks[i + 1].startSec <= t) i++
        return i
    }

    fun rows(c: CoverStageControls): Int = c.trackRows.coerceIn(MIN_ROWS, MAX_ROWS)

    /** First visible row so [cur] sits second from the top (first at the start, last rows at the end). */
    fun firstRow(count: Int, cur: Int, n: Int): Int = (cur - 1).coerceIn(0, max(0, count - n))

    /**
     * State at media second [t]: out[0] scroll (rows, from the atlas start), [1] current
     * row, [2] previous row (-1 = none), [3] highlight move 0..1, [4] progress inside the
     * current track, [5] atlas start (track index), [6] atlas rows, [7] 1 when the first
     * track has started. [durationSec] ends the last track.
     */
    fun state(tracks: List<Track>, n: Int, t: Float, durationSec: Float, out: FloatArray) {
        out.fill(0f)
        if (tracks.isEmpty()) return
        val cur = current(tracks, t)
        val started = t >= tracks[cur].startSec
        val move = if (started && cur > 0) smooth((t - tracks[cur].startSec) / MOVE) else 1f
        val now = firstRow(tracks.size, cur, n)
        val before = if (cur > 0) firstRow(tracks.size, cur - 1, n) else now
        // A seek or a jump of more than one row does not animate.
        val from = if (abs(now - before) == 1) before else now
        val start = minOf(from, now)
        out[5] = start.toFloat()
        out[6] = minOf(tracks.size - start, n + 1).toFloat()
        out[0] = (from + (now - from) * move) - start
        out[1] = (cur - start).toFloat()
        out[2] = if (cur > 0 && started && move < 1f) (cur - 1 - start).toFloat() else -1f
        out[3] = move
        val end = if (cur + 1 < tracks.size) tracks[cur + 1].startSec
            else if (durationSec > tracks[cur].startSec) durationSec else tracks[cur].startSec + 1f
        out[4] = if (started) ((t - tracks[cur].startSec) / (end - tracks[cur].startSec)).coerceIn(0f, 1f) else 0f
        out[7] = if (started) 1f else 0f
    }

    /** "1:02:03" or "3:25". */
    fun clock(sec: Float): String {
        val s = sec.toInt().coerceAtLeast(0)
        val h = s / 3600
        val m = (s / 60) % 60
        val r = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, r) else "%d:%02d".format(m, r)
    }

    /** Lines for the YouTube description. */
    fun chapters(tracks: List<Track>): String =
        tracks.joinToString("\n") { "${clock(it.startSec)} ${it.title}" }

    /** What keeps YouTube from turning the lines into chapters ([durationSec] 0 = unknown). */
    fun chapterIssues(tracks: List<Track>, durationSec: Float): List<String> {
        val out = ArrayList<String>()
        if (tracks.isEmpty()) return out
        if (tracks[0].startSec != 0f) out += "O primeiro capítulo precisa começar em 0:00."
        if (tracks.size < YT_MIN_CHAPTERS) out += "O YouTube pede pelo menos $YT_MIN_CHAPTERS capítulos."
        for (i in tracks.indices) {
            val end = if (i + 1 < tracks.size) tracks[i + 1].startSec else durationSec
            if (end <= 0f) continue
            if (end - tracks[i].startSec < YT_MIN_SECONDS) {
                out += "\"${tracks[i].title}\" tem menos de ${YT_MIN_SECONDS.toInt()} s."
                break
            }
        }
        if (durationSec > 0f && tracks.last().startSec >= durationSec)
            out += "Há faixas depois do fim do áudio."
        return out
    }

    /** Row text in the atlas: number and title. */
    fun label(tracks: List<Track>, i: Int): String = "%02d   %s".format(i + 1, tracks[i].title)

    /** Width / height of the widest label, estimated without the atlas (safe-zone guide). */
    fun estimateAspect(tracks: List<Track>): Float {
        var n = 0
        for (i in tracks.indices) n = max(n, label(tracks, i).length)
        return n * .55f
    }

    /** Panel box in frame units (centre origin, y up) for the safe-zone guide; null when empty. */
    fun frameBox(c: CoverStageControls, aspect: Float): FloatArray? {
        val tracks = parse(c.trackList)
        if (tracks.isEmpty()) return null
        val b = FloatArray(4)
        box(c, aspect, estimateAspect(tracks), b)
        val x0 = (b[0] - .5f) * aspect
        return floatArrayOf(x0, .5f - b[1] - b[3], x0 + b[2] * aspect, .5f - b[1])
    }

    /** Push (0..1) that puts the panel's outer side [distance] frame units from its frame edge. */
    fun pushFor(distance: Float): Float = ((distance - MARGIN) / PUSH).coerceIn(0f, 1f)

    /** Row height in frame heights. */
    fun rowHeight(c: CoverStageControls): Float = .032f + .032f * c.trackSize.coerceIn(0f, 1f)

    /**
     * Panel box as frame fractions (left, top, width, height; y from the top) for a list
     * whose widest row is [maxAspect] text widths per text height.
     */
    fun box(c: CoverStageControls, aspect: Float, maxAspect: Float, out: FloatArray) {
        val rh = rowHeight(c)
        val pad = rh * .55f
        val textH = rh * .62f
        // Tall frames (Shorts) have no room beside the stage: the list may take most of the width.
        val cap = if (aspect < 1.2f) .88f else .45f
        val wFrames = (pad * 2f + rh * .35f + max(maxAspect, 4f) * textH).coerceAtMost(cap * aspect)
        val h = rows(c) * rh + pad * 2f
        val mx = MARGIN / aspect
        val my = MARGIN + c.trackOffsetY.coerceIn(0f, 1f) * PUSH
        val w = wFrames / aspect
        out[0] = if (c.trackCorner.left) mx else 1f - mx - w
        out[1] = if (c.trackCorner.top) my else 1f - my - h
        out[2] = w
        out[3] = h
    }

    private fun smooth(x: Float): Float {
        val k = x.coerceIn(0f, 1f)
        return k * k * (3f - 2f * k)
    }
}

/**
 * Track rows in one mipmapped atlas of [CoverTrackList.SLOTS] rows, rebuilt only when
 * the visible window or the list changes (once per track at most). GL thread only.
 */
internal class CoverTrackText(private val context: Context?, private val unit: Int) {
    var id = 0
        private set
    val rowAspect = FloatArray(CoverTrackList.SLOTS)
    val rowWidth = FloatArray(CoverTrackList.SLOTS)
    /** Widest row of the whole list (text width / height), for the panel width. */
    var maxAspect = 0f
        private set
    private var lastTracks: List<CoverTrackList.Track>? = null
    private var lastStart = -1
    private var lastRows = -1
    // Kept between rebuilds so a track change only redraws and re-uploads (no new 7 MB bitmap).
    private var paint: TextPaint? = null
    private var bitmap: Bitmap? = null
    private var allocated = false

    fun resetContext() { id = 0; allocated = false; lastTracks = null; lastStart = -1; lastRows = -1 }

    fun release() {
        if (id != 0) GLES30.glDeleteTextures(1, intArrayOf(id), 0)
        bitmap?.recycle()
        bitmap = null
        resetContext()
    }

    private fun paint(): TextPaint = paint ?: TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context?.let { runCatching { it.resources.getFont(R.font.inter_semibold) }.getOrNull() }
            ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textSize = TEXT; color = 0xFFFFFFFF.toInt(); fontFeatureSettings = "tnum"
    }.also { paint = it }

    /** The row's label, cut with "…" to the atlas width. */
    private fun fitted(p: TextPaint, text: String): String =
        TextUtils.ellipsize(text, p, W - 2 * PAD, TextUtils.TruncateAt.END).toString()

    fun ensure(tracks: List<CoverTrackList.Track>, start: Int, rows: Int) {
        if (id != 0 && tracks === lastTracks && start == lastStart && rows == lastRows) return
        val p = paint()
        if (tracks !== lastTracks) {
            var widest = 0f
            for (i in tracks.indices) widest = max(widest, min(p.measureText(CoverTrackList.label(tracks, i)), W - 2 * PAD))
            maxAspect = widest / (TEXT * 1.0f)
        }
        val bmp = bitmap ?: Bitmap.createBitmap(W, ROW * CoverTrackList.SLOTS, Bitmap.Config.ARGB_8888).also { bitmap = it }
        bmp.eraseColor(0)
        val canvas = Canvas(bmp)
        rowAspect.fill(0f); rowWidth.fill(0f)
        for (r in 0 until rows.coerceAtMost(CoverTrackList.SLOTS)) {
            val i = start + r
            if (i !in tracks.indices) break
            val text = fitted(p, CoverTrackList.label(tracks, i))
            val w = p.measureText(text).coerceAtMost(W - 2 * PAD)
            val y = r * ROW + ROW * .5f - (p.descent() + p.ascent()) * .5f
            canvas.save()
            canvas.clipRect(0f, (r * ROW).toFloat(), W.toFloat(), ((r + 1) * ROW).toFloat())
            canvas.drawText(text, PAD, y, p)
            canvas.restore()
            // The shader reads a BOX-px band centred in the row (accents and descenders fit).
            rowWidth[r] = (w + 2 * PAD) / W
            rowAspect[r] = (w + 2 * PAD) / BOX
        }
        upload(bmp)
        lastTracks = tracks; lastStart = start; lastRows = rows
    }

    private fun upload(bitmap: Bitmap) {
        if (id == 0) {
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            id = ids[0]
        }
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        if (allocated) GLUtils.texSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, bitmap)
        else { GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0); allocated = true }
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    }

    private fun min(a: Float, b: Float) = if (a < b) a else b

    companion object {
        const val W = 2048
        const val ROW = 96
        const val TEXT = 62f
        const val PAD = 16f
        /** Band of the row the shader reads: the font plus room for accents and descenders. */
        const val BOX = 84f
    }
}

/**
 * Track list pass: premultiplied, still, over the finished frame. Pixels y down; one
 * atlas row per pixel (no loop); explicit LODs only.
 */
internal object CoverTrackListShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;

uniform sampler2D uText;
uniform vec2 uRes;          // target size in pixels
uniform vec4 uBox;          // left, top, width, height (pixels, y down)
uniform float uRowH;        // row height in pixels
uniform vec4 uState;        // scroll, current row, previous row (-1 none), highlight move
uniform vec2 uProg;         // progress in the current track, 1 = the first track has started
uniform vec3 uAccent;
uniform float uPanel;       // backdrop opacity 0..1
uniform float uShow;        // the stage's intro/outro (and the opening card), 0..1
uniform float uSlots;       // atlas rows
uniform float uRowA[9];     // text width / font size per atlas row
uniform float uRowW[9];     // share of the atlas width per row

void over(inout vec4 o, vec3 c, float a) {
    a = clamp(a, 0.0, 1.0);
    o = vec4(c * a, a) + o * (1.0 - a);
}

float sdBox(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

void main() {
    vec2 px = vec2(vUv.x, 1.0 - vUv.y) * uRes;
    vec2 lp = px - uBox.xy;
    vec4 o = vec4(0.0);
    vec2 hs = uBox.zw * 0.5;
    float d = sdBox(lp - hs, hs, min(uRowH * 0.35, hs.y));
    if (d > 1.0 || uShow <= 0.0) { frag = o; return; }
    over(o, vec3(0.02, 0.02, 0.03), clamp(0.5 - d, 0.0, 1.0) * uPanel * 0.62);
    float pad = uRowH * 0.55;
    float top = lp.y - pad;
    float bottom = uBox.w - pad - lp.y;
    // Rows that scroll past the panel's top and bottom fade out.
    float edge = smoothstep(-0.05, 0.45, top / uRowH) * smoothstep(-0.05, 0.45, bottom / uRowH);
    if (edge <= 0.0) { frag = o * uShow; return; }
    float ry = top / uRowH + uState.x;
    float rowF = floor(ry);
    if (rowF < 0.0 || rowF >= uSlots) { frag = o * uShow; return; }
    int row = int(rowF);
    float fy = ry - rowF;
    float cur = uState.y;
    float hl = (rowF == cur ? uState.w : 0.0) + (rowF == uState.z ? 1.0 - uState.w : 0.0);
    hl *= uProg.y;
    // Text: bigger and white on the playing track, dimmer on the others (more on past ones).
    // th is the read band (84 of the 96 px row); the font itself is 62/84 of it.
    float th = uRowH * mix(0.70, 0.86, hl);
    float x0 = pad + uRowH * 0.35;
    float avail = uBox.z - x0 - pad;
    float a = uRowA[row];
    if (a > 0.0) {
        float tw = th * a;
        vec2 l = vec2((lp.x - x0) / tw, (fy * uRowH - (uRowH - th) * 0.5) / th);
        if (l.x >= 0.0 && l.x <= 1.0 && l.y >= 0.0 && l.y <= 1.0) {
            // The atlas row is 96 px with an 84 px band (62 px font, accents, descenders) centred.
            float v = (rowF + 0.5 + (l.y - 0.5) * (84.0 / 96.0)) / uSlots;
            float lod = max(log2(84.0 / th), 0.0);
            float ta = textureLod(uText, vec2(l.x * uRowW[row], v), lod).a;
            float fadeR = smoothstep(avail, avail - th * 1.2, l.x * tw);
            float dim = rowF < cur ? 0.38 : 0.58;
            over(o, vec3(1.0), ta * fadeR * edge * mix(dim, 1.0, hl));
        }
    }
    if (hl > 0.0) {
        // Accent bar on the left and the track's progress under it.
        float yc = (fy - 0.5) * uRowH;
        float bar = clamp(0.5 - sdBox(vec2(lp.x - pad - uRowH * 0.06, yc), vec2(uRowH * 0.06, uRowH * 0.30), uRowH * 0.06), 0.0, 1.0);
        over(o, uAccent, bar * hl * edge);
        float ly = (fy - 0.86) * uRowH;
        float lw = max(uRowH * 0.035, 1.0);
        float base = clamp(lw * 0.5 + 0.5 - abs(ly), 0.0, 1.0) * clamp(lp.x - x0 + 0.5, 0.0, 1.0) * clamp(x0 + avail - lp.x + 0.5, 0.0, 1.0);
        over(o, vec3(1.0), base * 0.18 * hl * edge);
        float done = clamp(x0 + avail * uProg.x - lp.x + 0.5, 0.0, 1.0);
        over(o, uAccent, base * done * hl * edge);
    }
    frag = o * uShow;
}
"""
}
