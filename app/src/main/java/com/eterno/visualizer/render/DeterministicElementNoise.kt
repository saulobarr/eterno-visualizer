package com.eterno.visualizer.render

import kotlin.math.floor

/**
 * Smooth, stateless noise: (seed, element index, media time) -> same result.
 * The editor can seek in any order; exported frames never depend on previous frames.
 */
internal object DeterministicElementNoise {
    fun sample(seed: Int, elementIndex: Int, mediaTimeMs: Long, speedHz: Float): Float {
        val hz = if (speedHz.isFinite()) speedHz.coerceIn(0.1f, 4f) else 1f
        val position = mediaTimeMs.coerceAtLeast(0L) / 1000.0 * hz
        val tick = floor(position).toLong()
        val t = (position - tick).toFloat()
        val smooth = t * t * (3f - 2f * t)
        val before = hash(seed, elementIndex, tick)
        val after = hash(seed, elementIndex, tick + 1L)
        return before + (after - before) * smooth
    }

    private fun hash(seed: Int, index: Int, tick: Long): Float {
        var x = seed.toLong() * 2654435761L + index.toLong() * 2246822519L +
            tick * 3266489917L
        x = (x xor (x ushr 16)) * 2146121005L
        x = (x xor (x ushr 15)) * 2221713035L
        x = x xor (x ushr 16)
        return ((x and 65535L).toFloat() / 32767.5f) - 1f
    }
}
