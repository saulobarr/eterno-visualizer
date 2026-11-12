package com.eterno.visualizer

/** Media-time-only alternation; frame order and playback history cannot change it. */
internal object CrimsonFrameLogic {
    fun logoOpacity(mediaTimeMs: Long, periodSeconds: Float, logoAvailable: Boolean): Float {
        if (!logoAvailable) return 0f
        val seconds = periodSeconds.takeIf { it.isFinite() }?.coerceIn(2f, 20f) ?: 6f
        val step = (seconds * 1000f).toLong().coerceAtLeast(1L)
        val phase = (mediaTimeMs.coerceAtLeast(0L) % (step * 2L)).toFloat() / step
        return when {
            phase < .85f -> 1f
            phase < 1f -> (1f - phase) / .15f
            phase < 1.85f -> 0f
            else -> ((phase - 1.85f) / .15f).coerceIn(0f, 1f)
        }
    }

    fun timeLabel(mediaTimeMs: Long): String {
        val sec = (mediaTimeMs.coerceAtLeast(0L) / 1000L)
        return "${sec / 60L}:${(sec % 60L).toString().padStart(2, '0')}"
    }
}
