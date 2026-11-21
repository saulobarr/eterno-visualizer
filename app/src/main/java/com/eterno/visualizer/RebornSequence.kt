package com.eterno.visualizer

/** One shot of the Reborn sequence: exactly the three looks the editor exposes. */
internal data class RebornLook(
    val shape: RebornShape,
    val background: RebornBackground,
    val accent: RebornAccent
)

/**
 * Feline Reborn · Rodada C: an automatic shot list for long takes.
 *
 * The sequence is a pure function of media time, so the preview and the MP4
 * always cut on the same frame. Shot 0 is the creator's own look; later shots
 * pick deterministically from the existing shape/background/accent sets — no
 * new shader, no scene switch and no state between frames.
 */
internal object RebornSequence {
    const val MIN_SECONDS = 3f
    const val MAX_SECONDS = 24f
    const val DEFAULT_SECONDS = 8f

    /** Shot index at [mediaSec]; 0 until the first cut. */
    fun blockAt(mediaSec: Float, periodSec: Float): Int {
        if (mediaSec <= 0f) return 0
        val period = periodSec.coerceIn(MIN_SECONDS, MAX_SECONDS)
        return (mediaSec / period).toInt().coerceAtLeast(0)
    }

    fun lookAt(mediaSec: Float, periodSec: Float, base: RebornLook): RebornLook =
        look(blockAt(mediaSec, periodSec), base)

    fun look(block: Int, base: RebornLook): RebornLook {
        if (block <= 0) return base
        return RebornLook(
            shape = RebornShape.values()[pick(RebornShape.values().size, block * 3 + 1)],
            background = RebornBackground.values()[
                pick(RebornBackground.values().size, block * 3 + 2)],
            accent = RebornAccent.values()[pick(RebornAccent.values().size, block * 3 + 3)]
        )
    }

    /** Deterministic pseudo-random index: Int overflow wraps, so it is stable. */
    private fun pick(count: Int, seed: Int): Int {
        if (count <= 1) return 0
        var x = seed * 1103515245 + 12345
        x = x xor (x ushr 15)
        return (x and 0x7fffffff) % count
    }
}
