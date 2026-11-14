package com.eterno.visualizer

import kotlin.math.sin

/**
 * Rain motion for the Feline/Phonk scenes. The shader used `time * speed`, so
 * every time the music got quieter the whole rain jumped backwards. Here the
 * distance is accumulated frame by frame: speed reacts to the beat, direction
 * never changes. Works the same in preview and export (both step media time).
 */
internal class RainMotion {
    var fall = 0f
        private set
    var wind = 0f
        private set
    private var lastUs = Long.MIN_VALUE

    fun speed(intensity: Float, beat: Float, kick: Float): Float =
        0.75f + 0.45f * intensity.coerceIn(0f, 1f) + 1.1f * beat.coerceIn(0f, 1f) +
            0.9f * kick.coerceIn(0f, 1f)

    /** Gusts: slow, always positive, so the rain leans but never blows back. */
    fun gust(seconds: Float): Float =
        (0.10f + 0.07f * (0.5f + 0.5f * sin(seconds * 0.31f)) *
            (0.6f + 0.4f * sin(seconds * 0.83f + 1.7f))).coerceAtLeast(0f)

    fun step(mediaUs: Long, intensity: Float, beat: Float, kick: Float, seconds: Float) {
        val raw = if (lastUs == Long.MIN_VALUE) 0L else mediaUs - lastUs
        lastUs = mediaUs
        // Seek, pause or a hitch: move a normal frame instead of jumping/reversing.
        val dt = if (raw in 1..100_000) raw / 1_000_000f else if (raw == 0L) 0f else 1f / 30f
        fall += dt * speed(intensity, beat, kick)
        wind += dt * gust(seconds)
        // Keep float precision over long sessions (pattern repeats every 1000 units).
        if (fall > 1000f) fall -= 1000f
        if (wind > 1000f) wind -= 1000f
    }
}
