package com.eterno.visualizer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.opengl.GLES30
import android.opengl.GLUtils
import kotlin.math.min

/**
 * Shorts player (1.13.0): the song shown as a music player card over the Cover Stage.
 * Three styles studied from the founder's references, redrawn in Eterno's own way:
 * nothing is a copy of a real app (no brand marks, the channel logo is the creator's).
 */
/**
 * Player Preto personalização (1.64.0): the two accent bands of the Prévia player
 * (the progress line with its spectrum needles and the waveform tape whose window
 * fills) and the size of the whole template. Grouped in one holder:
 * CoverStageControls is near the JVM constructor limit, so no loose fields.
 * Both are multipliers and 1 = the approved look, so old projects open unchanged.
 */
data class CoverPlayerCustom(
    /** Thickness/height of the two red bands and how far apart they sit (.5 fechado .. 1.6 aberto). */
    val redBars: Float = 1f,
    /** Whole-template zoom: cover, title, bands and tape together (.4 .. 1.35). */
    val templateScale: Float = 1f,
    /**
     * 1.78.0: the "30" digits inside the progress ring, ON and
     * steady by default in every player template (the founder:
     * removing it was not the fix; the flicker was). The toggle
     * still turns it off.
     */
    val badge30: Boolean = true,
    /** 1.78.0: number inside the ring, founder-editable (30 by default, 0..999). */
    val badgeNumber: Int = 30,
    /** Badge digit size multiplier (0.5..1.6, 1 = approved look). */
    val badgeSize: Float = 1f,
    /** Badge digit colour HEX; empty = white (approved look). */
    val badgeColorHex: String = "",
    /** Block 81: border lines Infinito (default) or Circular. */
    val borderLineMode: CoverBorderLineMode = CoverBorderLineMode.INFINITO,
    /** Teste Sync lab: which shake sync to compare (ignored in the official app). */
    val syncLabMode: SyncLabMode = SyncLabMode.AVEE_PUNCH,
) {
    fun sanitized() = copy(
        redBars = clean(redBars, MIN_RED_BARS, MAX_RED_BARS),
        templateScale = clean(templateScale, MIN_TEMPLATE_SCALE, MAX_TEMPLATE_SCALE),
        badgeNumber = badgeNumber.coerceIn(0, 999),
        badgeSize = clean(badgeSize, 0.5f, 1.6f),
    )

    companion object {
        const val MIN_RED_BARS = .5f
        const val MAX_RED_BARS = 1.6f
        const val MIN_TEMPLATE_SCALE = .4f
        const val MAX_TEMPLATE_SCALE = 1.35f
        private fun clean(v: Float, min: Float, max: Float) =
            if (v.isFinite()) v.coerceIn(min, max) else 1f
    }
}

enum class CoverPlayerStyle(val label: String, val subtitle: String, val shaderValue: Int) {
    OFF("Desligado", "Só a capa, sem player", 0),
    PREVIEW("Prévia 30s", "Fundo preto, capa pequena e a forma de onda da música correndo", 1),
    GLASS("Player de vidro", "Cartão de vidro sobre o fundo girando, glitch e RGB no golpe", 2),
    CAPSULE("Cápsula de ondas", "Pílula com fita de linhas ondulando, contorno neon e botões", 3)
}

/** Pure player math, shared by the renderer and the JVM tests. */
internal object CoverPlayerMath {
    /** Bars in the Prévia 30s tape (the shader's uTape array). */
    const val TAPE_BARS = 48
    /** Media time one tape bar stands for. */
    const val TAPE_STEP_US = 110_000L

    /** Design box (width, height in frame heights) of each style; COMPACT for tall frames. */
    private fun design(style: CoverPlayerStyle, compact: Boolean): Pair<Float, Float> = when (style) {
        CoverPlayerStyle.PREVIEW -> if (compact) 1.00f to 1.02f else 1.62f to .74f
        CoverPlayerStyle.GLASS -> .90f to .84f
        CoverPlayerStyle.CAPSULE -> 1.22f to .66f
        CoverPlayerStyle.OFF -> 1f to 1f
    }

    /** Frames narrower than this use the compact (Shorts 9:16, square) arrangement. */
    fun compact(aspect: Float): Boolean = aspect < 1.2f

    /**
     * Size of a design unit in frame heights: the card fits the frame, then the slider
     * (-0.5..1 since 1.20.0: 0.40x .. 1.30x of the fitted card; 0..1 is unchanged).
     */
    fun scale(style: CoverPlayerStyle, aspect: Float, size: Float): Float {
        val (w, h) = design(style, compact(aspect))
        val fit = min(aspect.coerceAtLeast(.2f) * .94f / w, .94f / h)
        return fit * (.70f + .60f * size.coerceIn(-.5f, 1f))
    }

    /** Card size factor shown in the panel (1 = the fitted card). */
    fun sizeFactor(size: Float): Float = .70f + .60f * size.coerceIn(-.5f, 1f)

    /**
     * 1.64.0: the scale the renderer actually uses. The Prévia player (Player Preto,
     * Shorts and YouTube) follows [CoverPlayerCustom.templateScale] — the whole
     * template grows/shrinks together, so it can be pulled in until nothing is cut
     * by the frame edge. The other styles keep the old card-size slider. Projects
     * saved before 1.64.0 migrate their old card size into templateScale on read
     * (see CoverStageJson), so their picture does not change.
     */
    fun effectiveScale(style: CoverPlayerStyle, aspect: Float, size: Float,
                       custom: CoverPlayerCustom): Float {
        val (w, h) = design(style, compact(aspect))
        val fit = min(aspect.coerceAtLeast(.2f) * .94f / w, .94f / h)
        val factor = if (style == CoverPlayerStyle.PREVIEW)
            custom.sanitized().templateScale else sizeFactor(size)
        return fit * factor
    }

    /** Vertical position of the card centre in frame heights (slider -1..1). */
    fun offsetY(y: Float): Float = y.coerceIn(-1f, 1f) * .25f

    /** Song progress 0..1 (0 without a known duration). */
    fun progress(mediaSec: Float, durationSec: Float): Float =
        if (durationSec > 0f) (mediaSec / durationSec).coerceIn(0f, 1f) else 0f

    /** "m:ss" as the player shows it (the shader draws the same digits). */
    fun clock(seconds: Float): String {
        val s = seconds.coerceAtLeast(0f).toInt()
        return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }

    /** Indices of [ringBox]'s output. */
    const val BOX_X = 0
    const val BOX_Y = 1
    const val BOX_HW = 2
    const val BOX_HH = 3
    const val BOX_R = 4
    const val BOX_SIZE = 5

    /**
     * 1.47.0: the card's box on the stage (frame heights, stage frame: x right, y up from
     * the centre) so the ring visualizer can run round it. Mirrors cardBox() and breath()
     * of [CoverPlayerShader]; the 3D tilt is left out (the ring stays on the stage plane).
     * Writes centre x, centre y, half width, half height and corner radius into [out].
     */
    fun ringBox(style: CoverPlayerStyle, aspect: Float, size: Float, y: Float, breath: Float, out: FloatArray,
                custom: CoverPlayerCustom? = null) {
        // Without the new holder, the old card-size slider still drives the box
        // (its factor is exactly what old projects migrate into templateScale).
        val s = effectiveScale(style, aspect, size,
            custom ?: CoverPlayerCustom(templateScale = sizeFactor(size)))
        val compact = compact(aspect)
        val halfFrame = aspect * .5f / s
        var cy: Float; var hw: Float; var hh: Float; var r: Float
        when (style) {
            CoverPlayerStyle.GLASS -> { cy = 0f; hw = .43f; hh = .40f; r = .05f }
            CoverPlayerStyle.CAPSULE -> { cy = .06f; hw = .578f; hh = .192f; r = .192f }
            else -> {
                val top = (if (compact) .36f else .272f) + (if (compact) .34f else .16f) * .5f + .03f
                val bottom = -.43f
                cy = (top + bottom) * .5f
                hw = min((if (compact) .40f else .66f) + .12f, halfFrame - .02f)
                hh = (top - bottom) * .5f
                r = .06f
            }
        }
        val sc = min(breath.coerceAtLeast(1e-3f), kotlin.math.max(1f, (halfFrame - .005f) / hw))
        out[BOX_X] = 0f
        out[BOX_Y] = offsetY(y) + cy * s
        out[BOX_HW] = hw * sc * s
        out[BOX_HH] = hh * sc * s
        out[BOX_R] = r * sc * s
    }

    /**
     * 1.50.0: the card leaves the hook's zoom and shake out (it draws with the POST's camera
     * minus the hook) while the stage takes them, so the ring round the card would drift
     * during the hook. Maps [box] (from [ringBox]) to where the card shows on the stage:
     * stage point = card point / zoom + shake (uv shake, x scaled by [aspect]). The rest of
     * the camera is shared and scales the offset by (1 - 1/zoom): a few thousandths, left out.
     */
    fun hookAlign(box: FloatArray, zoom: Float, shakeX: Float, shakeY: Float, aspect: Float) {
        val z = if (zoom.isFinite() && zoom > 1e-3f) zoom else 1f
        box[BOX_X] = box[BOX_X] / z + shakeX * aspect
        box[BOX_Y] = box[BOX_Y] / z + shakeY
        box[BOX_HW] /= z
        box[BOX_HH] /= z
        box[BOX_R] /= z
    }

    /**
     * 1.47.0: how far the ring round the card is open for the card's [intro] (0..1): the
     * card's own lens/edge curve, so the capsule's ring waits until the dot has become the pill.
     */
    fun ringOpen(style: CoverPlayerStyle, intro: Float): Float {
        val (a, b) = if (style == CoverPlayerStyle.CAPSULE) .52f to .92f else 0f to 1f
        val x = ((intro - a) / (b - a)).coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    /**
     * Opening/closing of the player, 0 hidden .. 1 fully open. With the intro on, the
     * first 1.6 s open it and the last 1.2 s close it (Cápsula: dot, circle, pill).
     */
    fun intro(enabled: Boolean, mediaSec: Float, durationSec: Float): Float {
        if (!enabled) return 1f
        val open = (mediaSec / 1.6f).coerceIn(0f, 1f)
        val close = if (durationSec > 2.5f) ((durationSec - mediaSec) / 1.2f).coerceIn(0f, 1f) else 1f
        return min(open, close)
    }

    /**
     * Prévia 30s tape: bar k (0 until out.size) stands for the media window starting at
     * floor(t / step) + k - out.size / 2 steps, and is the loudest analysed value in it.
     * Writes the scroll phase (0..1 of one bar) into the return value. Without analysis
     * the bars are a still, even pattern (never random: preview = MP4).
     */
    fun tape(timesUs: LongArray, values: FloatArray, mediaUs: Long, out: FloatArray,
             stepUs: Long = TAPE_STEP_US): Float {
        val step = stepUs.coerceAtLeast(1L)
        val t = mediaUs.coerceAtLeast(0L)
        val first = t / step - out.size / 2
        val n = min(timesUs.size, values.size)
        for (k in out.indices) {
            val start = (first + k) * step
            if (n == 0 || start < 0) { out[k] = idle(first + k); continue }
            var i = lowerBound(timesUs, n, start)
            var peak = 0f
            val end = start + step
            while (i < n && timesUs[i] < end) {
                val v = values[i]
                if (v.isFinite() && v > peak) peak = v
                i++
            }
            out[k] = peak.coerceIn(0f, 1f)
        }
        return (t % step).toFloat() / step
    }

    private fun idle(index: Long): Float = if (Math.floorMod(index, 2L) == 0L) .55f else .25f

    private fun lowerBound(a: LongArray, n: Int, key: Long): Int {
        var lo = 0; var hi = n
        while (lo < hi) { val mid = (lo + hi) ushr 1; if (a[mid] < key) lo = mid + 1 else hi = mid }
        return lo
    }
}

/**
 * The player's texts in one mipmapped atlas: title, artist, brand (signature) and the
 * glyphs 0-9 : - for the clocks. Four rows of [ROW] px in a [W]-px-wide texture,
 * rebuilt only when a string changes. GL thread only; [resetContext] after a context loss.
 */
internal class CoverPlayerText(private val context: Context?, private val unit: Int) {
    var id = 0
        private set
    /** Width / height of each row's text (row 3: one glyph cell). */
    val rowAspect = FloatArray(4)
    /** Share of the texture width each row's text uses. */
    val rowWidth = FloatArray(4)
    private var lastTitle: String? = null
    private var lastArtist: String? = null
    private var lastBrand: String? = null

    fun resetContext() { id = 0; lastTitle = null; lastArtist = null; lastBrand = null }

    fun release() {
        if (id != 0) GLES30.glDeleteTextures(1, intArrayOf(id), 0)
        resetContext()
    }

    /** [emptyTitle] stands in for a blank title (the end screen passes "" to keep it blank). */
    fun ensure(title: String, artist: String, brand: String, emptyTitle: String = "Sem título") {
        if (id != 0 && title == lastTitle && artist == lastArtist && brand == lastBrand) return
        val bitmap = Bitmap.createBitmap(W, ROW * 4, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        row(canvas, 0, title.trim().ifEmpty { emptyTitle }.take(80), font(R.font.montserrat_bold, Typeface.BOLD), 0f)
        row(canvas, 1, artist.trim().take(80), font(R.font.inter_medium, Typeface.NORMAL), 0f)
        row(canvas, 2, brand.trim().uppercase().take(40), font(R.font.space_grotesk_medium, Typeface.NORMAL), .45f)
        glyphs(canvas, font(R.font.inter_semibold, Typeface.BOLD))
        upload(bitmap)
        lastTitle = title; lastArtist = artist; lastBrand = brand
    }

    private fun row(canvas: Canvas, index: Int, text: String, typeface: Typeface, spacing: Float) {
        if (text.isEmpty()) { rowWidth[index] = 0f; rowAspect[index] = 0f; return }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface; textSize = TEXT; color = 0xFFFFFFFF.toInt(); letterSpacing = spacing
        }
        val maxW = W - 2 * PAD
        var w = p.measureText(text)
        if (w > maxW) { p.textSize *= maxW / w; w = maxW }
        val y = index * ROW + ROW * .5f - (p.descent() + p.ascent()) * .5f
        canvas.drawText(text, PAD, y, p)
        val used = w + 2 * PAD
        rowWidth[index] = used / W
        rowAspect[index] = used / ROW
    }

    private fun glyphs(canvas: Canvas, typeface: Typeface) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface; textSize = TEXT; color = 0xFFFFFFFF.toInt()
            textAlign = Paint.Align.CENTER
            fontFeatureSettings = "tnum"
        }
        val y = 3 * ROW + ROW * .5f - (p.descent() + p.ascent()) * .5f
        GLYPHS.forEachIndexed { i, ch -> canvas.drawText(ch.toString(), CELL * (i + .5f), y, p) }
        rowWidth[3] = CELL / W
        rowAspect[3] = CELL / ROW
    }

    private fun font(res: Int, style: Int): Typeface = context?.let {
        runCatching { it.resources.getFont(res) }.getOrNull()
    } ?: Typeface.create(Typeface.SANS_SERIF, style)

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
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        bitmap.recycle()
    }

    companion object {
        const val W = 2048
        const val ROW = 160
        const val TEXT = 104f
        const val PAD = 20f
        const val CELL = 120f
        /** Glyph order the shader indexes: digits, then ':' (10) and '-' (11). */
        const val GLYPHS = "0123456789:-"
    }
}

/** Accent the style starts with when the creator picks it. */
internal fun CoverPlayerStyle.defaultAccent(): String =
    if (this == CoverPlayerStyle.CAPSULE) "#6FE3F5" else "#FFFFFF"
