package com.eterno.visualizer

/**
 * Splits the 64-bin spectrum plus analysed musical events into 4 physical
 * audio bands for generative shaders (zero per-frame heap allocations):
 *
 * - `out[0]` subBass   (20-90 Hz, bins 0..5)   -> gravity, warp, horizon weight
 * - `out[1]` kickPunch (90-250 Hz, bins 6..15 + kick) -> shockwaves, impact
 * - `out[2]` vocalsMid (250 Hz-2.5 kHz, bins 16..39) -> volumetric core glow
 * - `out[3]` highsHat  (2.5 kHz+, bins 40..63 + hat) -> sparks, crisp shimmer
 */
internal object AudioBandSplitter {
    const val SIZE = 4

    fun split(
        spectrum: FloatArray,
        kick: Float,
        snare: Float,
        hat: Float,
        out: FloatArray
    ) {
        fun avg(from: Int, to: Int): Float {
            if (spectrum.isEmpty()) return 0f
            val lo = from.coerceIn(0, spectrum.size)
            val hi = to.coerceIn(lo, spectrum.size)
            if (hi <= lo) return 0f
            var sum = 0f
            for (i in lo until hi) {
                val v = spectrum[i]
                if (v.isFinite()) sum += v.coerceIn(0f, 1f)
            }
            return (sum / (hi - lo)).coerceIn(0f, 1f)
        }
        val k = if (kick.isFinite()) kick.coerceIn(0f, 1f) else 0f
        val sn = if (snare.isFinite()) snare.coerceIn(0f, 1f) else 0f
        val ht = if (hat.isFinite()) hat.coerceIn(0f, 1f) else 0f

        val sub = avg(0, 6)
        val punch = avg(6, 16)
        val mid = avg(16, 40)
        val high = avg(40, 64)

        out[0] = (sub * 0.85f + k * 0.25f).coerceIn(0f, 1f)
        out[1] = maxOf(k, punch * 0.85f + sn * 0.30f).coerceIn(0f, 1f)
        out[2] = (mid * 0.90f + sn * 0.20f).coerceIn(0f, 1f)
        out[3] = maxOf(high, ht * 0.85f).coerceIn(0f, 1f)
    }
}
