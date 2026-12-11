package com.eterno.visualizer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.opengl.GLES30
import android.opengl.GLUtils
import kotlin.math.ceil
import kotlin.math.max

/**
 * One overlay text of the Cover Stage (song block or author signature), drawn with
 * the app's bundled fonts into a mipmapped texture. It is rebuilt only when its text
 * or alignment changes. GL thread only; [resetContext] after a context loss.
 */
internal class CoverTextTexture(private val context: Context?, private val unit: Int) {
    var id = 0
        private set
    /** Texture width / height. */
    var aspect = 1f
        private set
    /** Bitmap height relative to a full two-line block (single line < 1). */
    var heightScale = 1f
        private set
    // Last request, compared field by field so a steady frame allocates nothing.
    private var kind = 0
    private var lastA: String? = null
    private var lastB: String? = null
    private var lastAlign = 0

    fun resetContext() { id = 0; kind = 0; lastA = null; lastB = null }

    /** Frees the GPU memory when the text is switched off. GL thread only. */
    fun release() {
        if (id != 0) GLES30.glDeleteTextures(1, intArrayOf(id), 0)
        resetContext()
    }

    private fun same(k: Int, a: String, b: String?, align: Int) =
        id != 0 && kind == k && lastA == a && lastB == b && lastAlign == align

    private fun remember(k: Int, a: String, b: String?, align: Int) {
        kind = k; lastA = a; lastB = b; lastAlign = align
    }

    /** True when there is something to draw. [align]: 0 left, 1 right, 2 centred. */
    fun ensureSong(title: String, artist: String, align: Int): Boolean {
        if (title.isBlank() && artist.isBlank()) return false
        if (same(1, title, artist, align)) return true
        val t = title.trim().take(80)
        val a = artist.trim().take(80)
        val main = if (t.isNotEmpty()) t else a
        val second = if (t.isNotEmpty()) a else ""
        upload(render(listOf(
            Line(main, font(R.font.montserrat_bold, Typeface.BOLD), 96f, 0xFFFFFFFF.toInt()),
            Line(second, font(R.font.inter_medium, Typeface.NORMAL), 58f, 0xD9FFFFFF.toInt())
        ), align, SONG_FULL_HEIGHT))
        remember(1, title, artist, align)
        return true
    }

    fun ensureAuthor(text: String, left: Boolean): Boolean {
        if (text.isBlank()) return false
        val align = if (left) 0 else 1
        if (same(2, text, null, align)) return true
        val t = text.trim()
        upload(render(listOf(Line(t, font(R.font.inter_semibold, Typeface.BOLD), 64f, 0xFFFFFFFF.toInt(),
            spacing = .06f)), align, AUTHOR_FULL_HEIGHT))
        remember(2, text, null, align)
        return true
    }

    private class Line(val text: String, val typeface: Typeface, val size: Float, val color: Int,
                       val spacing: Float = 0f)

    private fun font(res: Int, style: Int): Typeface = context?.let {
        runCatching { androidx.core.content.res.ResourcesCompat.getFont(it, res) }.getOrNull()
    } ?: Typeface.create(Typeface.SANS_SERIF, style)

    private fun render(all: List<Line>, align: Int, fullHeight: Float): Bitmap {
        val lines = all.filter { it.text.isNotEmpty() }
        val pad = 28f
        val paints = lines.map { line ->
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = line.typeface; textSize = line.size; color = line.color
                letterSpacing = line.spacing
                // Soft shadow keeps the text readable on a bright cover.
                setShadowLayer(line.size * .12f, 0f, line.size * .04f, 0x99000000.toInt())
            }
        }
        // Long names shrink to fit the texture instead of being cut.
        var widest = paints.indices.maxOf { paints[it].measureText(lines[it].text) }
        val maxText = MAX_WIDTH - 2 * pad
        if (widest > maxText) {
            val k = maxText / widest
            paints.forEach { it.textSize *= k }
            widest = maxText
        }
        val lineHeights = paints.map { it.textSize * 1.22f }
        val h = ceil(pad * 2 + lineHeights.sum()).toInt()
        val w = ceil(widest + pad * 2).toInt().coerceAtLeast(8)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        var y = pad
        lines.indices.forEach { i ->
            val p = paints[i]
            y += lineHeights[i]
            val tw = p.measureText(lines[i].text)
            val x = when (align) { 0 -> pad; 2 -> (w - tw) * .5f; else -> w - pad - tw }
            canvas.drawText(lines[i].text, x, y - p.textSize * .22f, p)
        }
        heightScale = h / fullHeight
        return bitmap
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
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        // Leave unit 0 active: later code may bind without selecting a unit.
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        aspect = bitmap.width / max(1f, bitmap.height.toFloat())
        bitmap.recycle()
    }

    private companion object {
        const val MAX_WIDTH = 2048f
        /** Two-line song block (96 + 58 px lines, 28 px padding) and one author line. */
        const val SONG_FULL_HEIGHT = 28f * 2 + (96f + 58f) * 1.22f
        const val AUTHOR_FULL_HEIGHT = 28f * 2 + 64f * 1.22f
    }
}
