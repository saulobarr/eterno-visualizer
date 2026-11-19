package com.eterno.visualizer

/**
 * L2.5 — where TikTok, Reels and Shorts draw their buttons, captions and tabs over a
 * 9:16 video, as fractions of the frame. A guide drawn over the preview only (never in
 * the MP4) plus a warning when the lyrics sit under it. The numbers are approximate:
 * each app moves its layout now and then, so the guide errs on the generous side.
 */
internal object SafeZones {
    data class Zone(val left: Float, val top: Float, val right: Float, val bottom: Float, val label: String) {
        fun overlaps(l: Float, t: Float, r: Float, b: Float) = l < right && r > left && t < bottom && b > top
    }

    enum class Platform(val label: String, val zones: List<Zone>) {
        NONE("Nenhum", emptyList()),
        TIKTOK("TikTok", listOf(
            Zone(0f, 0f, 1f, .075f, "Abas"),
            Zone(0f, .80f, 1f, 1f, "Legenda e música"),
            Zone(.86f, .40f, 1f, .80f, "Botões"),
        )),
        REELS("Reels", listOf(
            Zone(0f, 0f, 1f, .14f, "Topo"),
            Zone(0f, .65f, 1f, 1f, "Legenda e botões"),
            Zone(.88f, .45f, 1f, .65f, "Botões"),
        )),
        SHORTS("Shorts", listOf(
            Zone(0f, 0f, 1f, .10f, "Topo"),
            Zone(0f, .76f, 1f, 1f, "Título e canal"),
            Zone(.87f, .45f, 1f, .76f, "Botões"),
        ));

        companion object {
            fun restore(name: String?) = values().firstOrNull { it.name == name } ?: NONE
        }
    }

    /** Average glyph width as a fraction of a 1080-wide frame at text size 1. */
    private const val GLYPH_W = .044f

    /**
     * Rough box of the lyrics on screen (fractions): the style's centre, a width from the
     * longest line ([chars] characters, capped by the wrap width) and a height for [lines].
     */
    fun textBox(style: LyricTextStyle, lines: Int = 2, chars: Int = 16): FloatArray {
        val w = (chars.coerceAtLeast(1) * GLYPH_W * style.size * (1f + style.letterSpacing))
            .coerceAtMost(style.maxWidth).coerceIn(.05f, 1f)
        val h = (.045f * style.size * style.lineHeight * lines.coerceIn(1, 4)).coerceIn(.03f, .5f)
        return floatArrayOf(style.x - w / 2, style.y - h / 2, style.x + w / 2, style.y + h / 2)
    }

    /** The zones the lyrics fall into on [platform] (empty = safe). */
    fun covered(style: LyricTextStyle, platform: Platform, lines: Int = 2, chars: Int = 16): List<Zone> {
        val b = textBox(style, lines, chars)
        return platform.zones.filter { it.overlaps(b[0], b[1], b[2], b[3]) }
    }

    /**
     * The closest vertical position where the text clears every band of [platform]
     * (keeping x). Side button columns are left alone: centred text clears them.
     */
    fun safeY(style: LyricTextStyle, platform: Platform, lines: Int = 2, chars: Int = 16): Float {
        val b = textBox(style, lines, chars)
        val half = (b[3] - b[1]) / 2
        val topBand = platform.zones.filter { it.top <= 0f && it.right - it.left >= .99f }.maxOfOrNull { it.bottom } ?: 0f
        val bottomBand = platform.zones.filter { it.bottom >= 1f && it.right - it.left >= .99f }.minOfOrNull { it.top } ?: 1f
        val lo = topBand + half + .01f
        val hi = bottomBand - half - .01f
        return if (lo > hi) (topBand + bottomBand) / 2 else style.y.coerceIn(lo, hi)
    }

    /** Longest line of the lyrics in characters and how many lines it wraps to (for [textBox]). */
    fun measure(track: LyricsTrack): Pair<Int, Int> {
        val longest = track.lines.maxOfOrNull { it.text.length } ?: 16
        val perLine = (track.style.maxWidth / (GLYPH_W * track.style.size)).toInt().coerceAtLeast(1)
        val lines = ((longest + perLine - 1) / perLine).coerceIn(1, 4)
        return minOf(longest, perLine) to lines
    }
}
