package com.eterno.visualizer

/** When the background video or image shows (1.32.0). */
enum class CoverMediaWhen(val label: String, val subtitle: String) {
    ALWAYS("Sempre", "O vídeo ou a imagem fica no fundo a música inteira"),
    DROPS("Nos drops", "Entra de uma vez no drop e sai devagar quando a música acalma"),
    CALM("Fora dos drops", "Fica nas partes calmas e dá lugar ao fundo normal nos drops")
}

/**
 * Background media (1.32.0): the creator's own image or looping video behind the
 * stage. Everything here is a pure function of the media time and the analysed
 * sections, so the preview and the MP4 show the same frame at the same moment.
 */
internal object CoverBgMedia {
    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 3f
    const val MIN_SPEED = .25f
    const val MAX_SPEED = 2f
    /** Videos shorter than this can't loop meaningfully. */
    const val MIN_VIDEO_US = 200_000L
    /** Longest side of the converted video frame and of the decoded image. */
    const val MAX_SIDE = 1920

    fun isVideo(mime: String?): Boolean = mime?.startsWith("video/") == true

    /**
     * Position inside the loop for [mediaUs]: the loop starts with the song,
     * runs at [speed] and wraps at [durationUs]. Never negative.
     */
    fun loopUs(mediaUs: Long, durationUs: Long, speed: Float): Long {
        if (durationUs < MIN_VIDEO_US) return 0L
        val s = if (speed.isFinite()) speed.coerceIn(MIN_SPEED, MAX_SPEED) else 1f
        val scaled = (mediaUs.coerceAtLeast(0L) * s.toDouble()).toLong()
        return scaled % durationUs
    }

    /**
     * How much of the media shows (0..1) at [timeUs]. The drop envelope comes from
     * the section map: it lands in 120 ms and leaves over 1.2 s.
     */
    fun alpha(c: CoverStageControls, sections: SectionMap, timeUs: Long): Float {
        if (!c.bgMediaEnabled || c.bgMediaUri.isBlank()) return 0f
        val base = c.bgMediaOpacity.coerceIn(0f, 1f)
        return when (c.bgMediaWhen) {
            CoverMediaWhen.ALWAYS -> base
            CoverMediaWhen.DROPS -> base * sections.heaviness(timeUs)
            CoverMediaWhen.CALM -> base * (1f - sections.heaviness(timeUs))
        }
    }

    /**
     * Size of the converted video frame: the display size (after rotation),
     * scaled down so its longest side is at most [MAX_SIDE].
     */
    fun frameSize(width: Int, height: Int, rotation: Int, out: IntArray) {
        val turned = rotation == 90 || rotation == 270
        var w = if (turned) height else width
        var h = if (turned) width else height
        val long = maxOf(w, h)
        if (long > MAX_SIDE) {
            w = maxOf(2, (w.toLong() * MAX_SIDE / long).toInt())
            h = maxOf(2, (h.toLong() * MAX_SIDE / long).toInt())
        }
        out[0] = maxOf(2, w); out[1] = maxOf(2, h)
    }

    /**
     * Size of the pre-blurred media target: sharp media keeps its own pixels,
     * blurred media needs few (the blur hides them).
     */
    fun blurTargetSize(width: Int, height: Int, blur: Float, out: IntArray, frameLong: Int = Int.MAX_VALUE) {
        val long = maxOf(1, width, height)
        // Never more pixels than the frame itself shows.
        val sharp = minOf(long, maxOf(16, frameLong))
        val cap = when {
            blur < .05f -> sharp
            blur < .2f -> minOf(sharp, 1024)
            else -> minOf(sharp, 512)
        }
        out[0] = maxOf(2, (width.toLong() * cap / long).toInt())
        out[1] = maxOf(2, (height.toLong() * cap / long).toInt())
    }

    /** Blur as a mip level of a [lods]-level source. */
    fun blurLod(blur: Float, lods: Float): Float =
        blur.coerceIn(0f, 1f) * (lods - 1.5f).coerceAtLeast(0f)

    /**
     * YUV to RGB, column-major for glUniformMatrix3fv, plus the luma offset and
     * scale ([out] 9 + 2). [bt709] picks HD colours, [full] full-range samples.
     */
    fun yuvMatrix(bt709: Boolean, full: Boolean, out: FloatArray) {
        val (kr, kb) = if (bt709) .2126f to .0722f else .299f to .114f
        val kg = 1f - kr - kb
        val ys = if (full) 1f else 255f / 219f
        val cs = if (full) 1f else 255f / 224f
        val rv = 2f * (1f - kr) * cs
        val bu = 2f * (1f - kb) * cs
        val gu = -bu * kb / kg
        val gv = -rv * kr / kg
        // Columns: Y, U, V.
        out[0] = 1f; out[1] = 1f; out[2] = 1f
        out[3] = 0f; out[4] = gu; out[5] = bu
        out[6] = rv; out[7] = gv; out[8] = 0f
        out[9] = if (full) 0f else 16f / 255f
        out[10] = ys
    }
}
