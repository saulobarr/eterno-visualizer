package com.eterno.visualizer

/**
 * L2.2 — "Experimentar": try any Lyrics change (ready style, entrance, loop, exit,
 * effects, background) on a temporary copy, never saved and never in the undo
 * history, while the preview repeats one phrase. "Aplicar" commits the copy in one
 * step; "Descartar" leaves the project as it was. The loop drives the renderer's own
 * media-time hook (the one export uses), so what you see is what the MP4 gets.
 */
internal object LyricsTrial {
    const val LEAD_MS = 300L
    const val TAIL_MS = 350L
    const val MAX_LOOP_MS = 6_500L

    /**
     * The phrase to repeat: the one on screen at [timeMs], else the next one, else the
     * first timed one. The loop covers its entrance, a moment on screen and its exit.
     * Null when no line has a time yet.
     */
    fun loopFor(track: LyricsTrack, timeMs: Long): LongRange? {
        val timed = track.lines.filter { it.timed }
        if (timed.isEmpty()) return null
        val line = LyricsAnimator.active(track.lines, timeMs)
            ?: timed.filter { it.startMs >= timeMs }.minByOrNull { it.startMs }
            ?: timed.minByOrNull { it.startMs }!!
        val start = (line.startMs - LEAD_MS).coerceAtLeast(0L)
        val out = track.animation.outMs.toLong().coerceAtLeast(0L)
        val end = minOf(line.endMs + out + TAIL_MS, start + MAX_LOOP_MS)
        return start..maxOf(end, start + 500L)
    }

    /** Media time for the loop after [elapsedMs] of wall time (wraps around). */
    fun timeAt(loop: LongRange, elapsedMs: Long): Long {
        val len = (loop.last - loop.first).coerceAtLeast(1L)
        return loop.first + Math.floorMod(elapsedMs, len)
    }
}
