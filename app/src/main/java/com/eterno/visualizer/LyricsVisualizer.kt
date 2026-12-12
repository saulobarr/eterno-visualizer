package com.eterno.visualizer

import org.json.JSONObject

/** 1.65.0: audio visualizer shapes in the Lyrics scene. Stored by name; [shader] is fixed per entry. */
enum class LyricVizStyle(val label: String, val shader: Int) {
    NONE("Nenhum", 0),
    BARS("Barras", 1),
    MIRROR("Barras espelhadas", 2),
    WAVE("Onda", 3),
    RING("Anel", 4),
    DOTS("Pontos", 5),
}

data class LyricViz(
    val style: LyricVizStyle = LyricVizStyle.NONE,
    /** Centre / baseline, 0..1 of the frame (y grows downwards, like the text position). */
    val x: Float = .5f,
    val y: Float = .86f,
    /** Width, fraction of the frame width (the ring's diameter). */
    val width: Float = .8f,
    /** Bar length at full level, fraction of the frame height. */
    val height: Float = .12f,
    val bars: Int = 48,
    val color1: Int = 0xFFF8910E.toInt(),
    val color2: Int = 0xFF58E5ED.toInt(),
    val opacity: Float = .85f,
    val glow: Float = .5f,
    /** Bass in the middle, highs on both sides. */
    val mirror: Boolean = true,
) {
    val active: Boolean get() = style != LyricVizStyle.NONE && opacity > 0f

    fun sanitized() = copy(x = f(x, .5f).coerceIn(0f, 1f), y = f(y, .86f).coerceIn(0f, 1f),
        width = f(width, .8f).coerceIn(.1f, 1f), height = f(height, .12f).coerceIn(.02f, .4f),
        bars = bars.coerceIn(MIN_BARS, MAX_BARS), opacity = f(opacity, .85f).coerceIn(0f, 1f),
        glow = f(glow, .5f).coerceIn(0f, 1f), color1 = color1 or (0xFF shl 24), color2 = color2 or (0xFF shl 24))

    fun toJson(): JSONObject = JSONObject().apply {
        put("style", style.name); put("x", x.toDouble()); put("y", y.toDouble()); put("w", width.toDouble())
        put("h", height.toDouble()); put("bars", bars); put("c1", color1); put("c2", color2)
        put("op", opacity.toDouble()); put("glow", glow.toDouble()); put("mirror", mirror)
    }

    companion object {
        const val MIN_BARS = 12
        const val MAX_BARS = 96
        private fun f(v: Float, d: Float) = if (v.isFinite()) v else d

        fun fromJson(j: JSONObject?): LyricViz {
            if (j == null) return LyricViz()
            val d = LyricViz()
            fun g(k: String, v: Float) = j.optDouble(k, v.toDouble()).toFloat()
            return LyricViz(LyricVizStyle.values().firstOrNull { it.name == j.optString("style") } ?: d.style,
                g("x", d.x), g("y", d.y), g("w", d.width), g("h", d.height), j.optInt("bars", d.bars),
                j.optInt("c1", d.color1), j.optInt("c2", d.color2), g("op", d.opacity), g("glow", d.glow),
                j.optBoolean("mirror", d.mirror)).sanitized()
        }
    }
}

internal object LyricVizMath {
    /**
     * Scissor box (x, y, w, h in GL pixels, y from the bottom) around the visualizer and
     * its glow, so the pass shades only that part of the frame. Empty = nothing to draw.
     */
    fun scissor(v: LyricViz, w: Int, h: Int, out: IntArray) {
        val aspect = w.toFloat() / h.coerceAtLeast(1)
        val pad = (.006f + .016f * v.glow) * 6f + .004f // glow reach (VIZ_FS falloff, under 0.2% left)
        val cx = v.x * aspect; val cy = v.y
        val x0: Float; val x1: Float; val y0: Float; val y1: Float
        if (v.style == LyricVizStyle.RING) {
            val r = ringRadius(v, aspect) + v.height + pad
            x0 = cx - r; x1 = cx + r; y0 = cy - r; y1 = cy + r
        } else {
            val half = v.width * aspect / 2f + pad
            x0 = cx - half; x1 = cx + half
            val below = if (v.style == LyricVizStyle.BARS || v.style == LyricVizStyle.DOTS) pad else v.height + pad
            y0 = cy - v.height - pad; y1 = cy + below
        }
        // Frame-height units (y down) to GL pixels (y up), clamped to the frame.
        val px0 = (x0 / aspect * w).toInt().coerceIn(0, w); val px1 = (kotlin.math.ceil(x1 / aspect * w)).toInt().coerceIn(0, w)
        val py0 = ((1f - y1) * h).toInt().coerceIn(0, h); val py1 = (kotlin.math.ceil((1f - y0) * h)).toInt().coerceIn(0, h)
        out[0] = px0; out[1] = py0; out[2] = (px1 - px0).coerceAtLeast(0); out[3] = (py1 - py0).coerceAtLeast(0)
    }

    /** The ring's inner radius in frame-height units: [LyricViz.width] of the smaller side. */
    fun ringRadius(v: LyricViz, aspect: Float): Float = v.width * minOf(aspect, 1f) * .35f

    /** Spectrum for the shader: 64 finite values in 0..1, or silence. */
    fun pack(spectrum: FloatArray?, out: FloatArray) {
        for (i in 0 until 64) {
            val s = spectrum?.getOrNull(i) ?: 0f
            out[i] = if (s.isFinite()) s.coerceIn(0f, 1f) else 0f
        }
    }
}
