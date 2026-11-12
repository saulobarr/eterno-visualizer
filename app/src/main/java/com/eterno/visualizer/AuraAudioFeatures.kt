package com.eterno.visualizer

/**
 * Allocation-free frequency summaries for the original Signature scene.
 * The 64 bins come from BeatSync's logarithmic 35 Hz..15 kHz PCM spectrogram.
 * No accumulated frame state: a seek and an offline export at the same media time
 * always see the same values once the timeline is READY.
 */
internal class AuraAudioFeatures {
    var sub = 0f
    var bass = 0f
    var lowMid = 0f
    var mid = 0f
    var high = 0f
    var air = 0f
    var loud = 0f
    var centroid = 0f
}

internal object AuraFeatureSampler {
    // Approximate logarithmic bin boundaries for 35/60/150/500/2k/6k/15k Hz.
    private val boundaries = intArrayOf(0, 6, 15, 28, 43, 54, 64)

    fun sample(bands: FloatArray, out: AuraAudioFeatures) {
        require(bands.size >= 64)
        var all = 0f
        var weighted = 0f
        var sub = 0f
        var bass = 0f
        var lowMid = 0f
        var mid = 0f
        var high = 0f
        var air = 0f
        for (i in 0 until 64) {
            val raw = bands[i]
            val level = if (raw.isFinite()) raw.coerceIn(0f, 1f) else 0f
            all += level
            weighted += level * i
            when {
                i < boundaries[1] -> sub += level
                i < boundaries[2] -> bass += level
                i < boundaries[3] -> lowMid += level
                i < boundaries[4] -> mid += level
                i < boundaries[5] -> high += level
                else -> air += level
            }
        }
        out.sub = sub / (boundaries[1] - boundaries[0])
        out.bass = bass / (boundaries[2] - boundaries[1])
        out.lowMid = lowMid / (boundaries[3] - boundaries[2])
        out.mid = mid / (boundaries[4] - boundaries[3])
        out.high = high / (boundaries[5] - boundaries[4])
        out.air = air / (boundaries[6] - boundaries[5])
        out.loud = (all / 64f).coerceIn(0f, 1f)
        out.centroid = if (all <= 0f) 0f else (weighted / (all * 63f)).coerceIn(0f, 1f)
    }
}

/** Aspect-preserving targets reserved for Aura; legacy scenes keep the 5.4.5 path. */
internal object AuraTargetSizing {
    data class Size(val width: Int, val height: Int)

    fun calculate(width: Int, height: Int, scale: Float, maxLongSide: Int): Size {
        require(width > 0 && height > 0 && maxLongSide >= 16)
        val safeScale = if (scale.isFinite()) scale.coerceIn(0.05f, 1f) else 1f
        val ratio = minOf(safeScale.toDouble(), maxLongSide.toDouble() / maxOf(width, height))
        val w = (width * ratio).toInt().coerceAtLeast(1)
        val h = (height * ratio).toInt().coerceAtLeast(1)
        return Size(w, h)
    }
}
