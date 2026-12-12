package com.eterno.visualizer

import kotlin.math.exp
import kotlin.math.floor

/** Shape of the artwork on the Cover Stage (1.25.0). */
enum class CoverShape(val label: String, val shaderValue: Float) {
    SQUARE("Quadrado", 0f),
    VINYL("Vinil", 1f),
    CD("CD", 2f),
    CASSETTE("Fita cassete", 3f);

    /** Shapes that turn with the media time (and scratch on the drop). */
    val spins: Boolean get() = this != SQUARE

    /** Height of the outline as a fraction of the cover side: a cassette is 0.64 tall. */
    val heightFrac: Float get() = if (this == CASSETTE) .64f else 1f
}

/**
 * Block 25 (1.25.0): the cover as a spinning vinyl record. The spin is a pure function
 * of the media time (and of the offline section map for the drop scratch), so the
 * preview and the MP4 turn the record to the same angle on every frame.
 */
internal object CoverVinyl {
    /** Turns a minute at speed 0 and 1. */
    const val MIN_RPM = 8f
    const val MAX_RPM = 45f

    /** How far the record is pulled back before a drop (turns) and the timing (s). */
    const val SCRATCH_TURNS = .30f
    const val PULL_SEC = .40f
    const val HOLD_SEC = .06f
    const val RELEASE_SEC = .09f

    fun rpm(c: CoverStageControls): Float = MIN_RPM + (MAX_RPM - MIN_RPM) * c.vinylSpeed.coerceIn(0f, 1f)

    /** Label radius as a share of the record's radius. */
    fun labelRadius(c: CoverStageControls): Float = .30f + .40f * c.vinylLabel.coerceIn(0f, 1f)

    /**
     * Scratch offset (turns, <= 0) [a] seconds after a drop: pulled back over
     * [PULL_SEC] before it, held a moment, then released onto the beat.
     */
    fun scratch(a: Float): Float {
        val k = when {
            a < -(PULL_SEC + HOLD_SEC) -> 0f
            a < -HOLD_SEC -> smooth((a + PULL_SEC + HOLD_SEC) / PULL_SEC)
            a < 0f -> 1f
            else -> exp(-a / RELEASE_SEC)
        }
        return -SCRATCH_TURNS * k
    }

    /** Seconds overload for tests and tools; the renderer passes whole microseconds. */
    fun turns(c: CoverStageControls, mediaSec: Float, dropsUs: LongArray): Float =
        turnsAtUs(c, (mediaSec.toDouble() * 1_000_000.0).toLong(), dropsUs)

    /**
     * Record angle in turns (0..1) at [mediaUs]. [dropsUs] are the drop times of the
     * song (empty = no scratch). Long time in, double maths, so a long song keeps its precision.
     */
    fun turnsAtUs(c: CoverStageControls, mediaUs: Long, dropsUs: LongArray): Float {
        val us = mediaUs.coerceAtLeast(0L)
        var t = us / 1_000_000.0 * rpm(c) / 60.0
        if (c.vinylScratch && dropsUs.isNotEmpty()) {
            // Only the drops within reach can still move the record.
            for (d in dropsUs) {
                val a = ((us - d) / 1_000_000.0).toFloat()
                if (a < -(PULL_SEC + HOLD_SEC) || a > 1.5f) continue
                t += scratch(a)
            }
        }
        return (t - floor(t)).toFloat()
    }

    private fun smooth(x: Float): Float {
        val k = x.coerceIn(0f, 1f)
        return k * k * (3f - 2f * k)
    }
}
