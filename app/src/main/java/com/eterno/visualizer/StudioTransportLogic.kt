package com.eterno.visualizer

import java.util.Locale

/**
 * Pure transport helpers shared by the Creative Editor.
 * No player or rendering state is stored here: seek operations remain owned by MainActivity.
 */
internal object StudioTransportLogic {
    fun progress(positionMs: Long, durationMs: Long): Float =
        if (durationMs <= 0L) 0f
        else (positionMs.coerceIn(0L, durationMs).toDouble() / durationMs).toFloat().coerceIn(0f, 1f)

    fun seekMs(progress: Float, durationMs: Long): Long {
        if (durationMs <= 0L || !progress.isFinite()) return 0L
        val fraction = progress.coerceIn(0f, 1f).toDouble()
        return (durationMs.toDouble() * fraction).toLong().coerceIn(0L, durationMs)
    }

    fun clock(timeMs: Long): String {
        val seconds = (timeMs.coerceAtLeast(0L) / 1000L)
        val minutes = seconds / 60
        return String.format(Locale.ROOT, "%02d:%02d", minutes, seconds % 60L)
    }
}
