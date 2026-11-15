package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/** Item 592: the beat grid follows the music for the whole track. */
class BeatTrackerTest {
    private val rate = 44100

    private fun render(seconds: Double, hits: List<Double>): FloatArray {
        val out = FloatArray((seconds * rate).toInt())
        for (t0 in hits) {
            val o = (t0 * rate).toInt()
            var phase = 0.0
            for (i in 0 until (0.25 * rate).toInt()) {
                if (o + i >= out.size) break
                val t = i.toDouble() / rate
                phase += 2 * PI * (48 + 110 * exp(-t / .03)) / rate
                out[o + i] += (.9 * (1 - exp(-t / .001)) * exp(-t / .07) * sin(phase)).toFloat()
            }
        }
        return out
    }

    private fun analyze(x: FloatArray): BeatSyncTimeline {
        val a = BeatSyncAnalyzer(rate)
        var i = 0
        while (i < x.size) { val n = min(4096, x.size - i); a.accept(x.copyOfRange(i, i + n), n); i += n }
        return a.finish()
    }

    @Test fun gridDoesNotDriftOverAMinuteAndSurvivesMissingAndExtraHits() {
        val bpm = 128.3
        val period = 60.0 / bpm
        val truth = (0 until 128).map { 0.5 + it * period }
        // One kick missing, one off-beat ghost: the grid must ignore both.
        val hits = truth.filterIndexed { i, _ -> i != 40 } + listOf(0.5 + 80.5 * period)
        val r = analyze(render(62.0, hits)).rhythm
        assertEquals(bpm.toFloat(), r.bpm, 1.5f)
        val late = truth.filter { it > 45.0 }
        val near = late.count { t -> r.beatGridUs.any { abs(it / 1e6 - t) < 0.035 } }
        assertTrue("late beats on grid: $near of ${late.size}", near >= late.size * 0.95)
        // No beat placed on the ghost hit.
        assertTrue(r.beatGridUs.none { abs(it / 1e6 - (0.5 + 80.5 * period)) < 0.04 })
    }

    @Test fun silenceHasNoGrid() {
        val r = analyze(FloatArray(rate * 8)).rhythm
        assertTrue(r.beatGridUs.size < 3)
    }

    @Test fun gridShiftsOntoKicksOnlyWhenTheyClearlySitOffBeat() {
        val beats = LongArray(40) { it * 500_000L }
        val offKicks = LongArray(30) { it * 500_000L + 125_000L }
        val shifted = BeatTracker.alignToKicks(beats, offKicks)
        assertEquals(125_000L, shifted[0])
        val onKicks = LongArray(30) { if (it % 3 == 0) it * 500_000L + 250_000L else it * 500_000L }
        assertTrue(BeatTracker.alignToKicks(beats, onKicks).contentEquals(beats))
    }
}
