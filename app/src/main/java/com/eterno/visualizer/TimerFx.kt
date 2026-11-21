package com.eterno.visualizer

import kotlin.math.exp

/**
 * 0.9.22.0 — the timer under the spectrum gets a life of its own (founder 21/11).
 * CLASSIC is the approved look (default, unchanged). The others are drawn by
 * [TIMER_FX_FS], all driven by media time and the analysed kicks, so the MP4
 * shows exactly what the preview shows.
 */
enum class TimerFx(val label: String, val subtitle: String) {
    CLASSIC("Clássico", "O contador de sempre"),
    NEON("Neon", "Halo de luz na cor da paleta, acende a cada segundo e no kick"),
    GLITCH("Glitch", "Fatias e cores separadas no kick e na virada do segundo"),
    CINEMA("Cinema", "Os números sobem a cada segundo, com uma luz varrendo"),
}

/** Pure timing for the timer effects (unit-tested). */
internal object TimerMotion {
    /** Position inside the current second, 0..1 (the "tick" when it wraps to 0). */
    fun secondFraction(mediaMs: Long): Float = ((mediaMs.coerceAtLeast(0L) % 1000L) / 1000f)

    /** Bright flash right after each second changes, gone in ~0.25 s. */
    fun tick(mediaMs: Long): Float = exp(-secondFraction(mediaMs) * 12f)

    /** Song progress 0..1 for the progress bar. */
    fun progress(mediaMs: Long, durationMs: Long): Float =
        if (durationMs <= 0L) 0f else (mediaMs.toFloat() / durationMs).coerceIn(0f, 1f)

    /** Kick envelope: instant hit, ~180 ms fade; 0 when there is no recent kick. */
    fun kick(kickAgeMs: Float, strength: Float): Float =
        if (kickAgeMs < 0f) 0f else (strength.coerceIn(0f, 1f) * exp(-kickAgeMs / 180f))

    /** Cinema: how far the digits still have to rise into place (1 = just changed, 0 = settled). */
    fun rise(mediaMs: Long): Float {
        val f = (secondFraction(mediaMs) / .22f).coerceIn(0f, 1f)
        val e = 1f - (1f - f) * (1f - f) * (1f - f)
        return 1f - e
    }
}
