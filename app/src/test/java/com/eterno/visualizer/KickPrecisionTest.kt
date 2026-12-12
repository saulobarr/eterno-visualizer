package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Analisador 3.4 (1.44.0): kick moments to the millisecond and every hit found, soft
 * ones included. Synthetic kicks at known, off-hop times (every hop phase is visited);
 * the timing error, recall and false kicks are measured.
 */
class KickPrecisionTest {
    private val rate = 44100

    /** Pitch sweep 140 -> 48 Hz, 0.8 ms attack, optional beater click, 50 ms fade at the end. */
    private fun kick(gain: Double, click: Boolean, rate: Int = this.rate): FloatArray {
        val n = (.35 * rate).toInt()
        var seed = 777
        return FloatArray(n) { i ->
            val t = i.toDouble() / rate
            val phase = 2 * PI * (48.0 * t + 92.0 * (1 - exp(-30.0 * t)) / 30.0)
            var s = sin(phase) * exp(-9 * t) * minOf(1.0, t / .0008) * minOf(1.0, (.35 - t) / .05)
            if (click && t < .004) {
                seed = seed * 1103515245 + 12345
                s += .4 * (((seed ushr 16) and 0x7fff) / 16384.0 - 1.0) * exp(-900 * t)
            }
            (gain * s).toFloat()
        }
    }

    private fun analyze(truth: List<Double>, gains: List<Double>, click: Boolean, bed: Double, pad: Double,
                        seconds: Int): BeatSyncTimeline =
        feed(signal(truth, gains, click, bed, pad, seconds, rate), rate, 4096, 0L)

    private fun feed(x: FloatArray, sampleRate: Int, chunk: Int, initialTimeUs: Long): BeatSyncTimeline {
        val analyzer = BeatSyncAnalyzer(sampleRate, initialTimeUs)
        var off = 0
        while (off < x.size) {
            val len = minOf(chunk, x.size - off)
            analyzer.accept(x.copyOfRange(off, off + len), len)
            off += len
        }
        return analyzer.finish()
    }

    private fun signal(truth: List<Double>, gains: List<Double>, click: Boolean, bed: Double, pad: Double,
                       seconds: Int, rate: Int): FloatArray {
        val x = FloatArray(seconds * rate)
        var seed = 4242
        for (i in x.indices) {
            seed = seed * 1103515245 + 12345
            val t = i.toDouble() / rate
            x[i] = (bed * (((seed ushr 16) and 0x7fff) / 16384.0 - 1.0) +
                pad * sin(2 * PI * 55 * t) * (.8 + .2 * sin(2 * PI * .3 * t))).toFloat()
        }
        for ((j, at) in truth.withIndex()) {
            val k = kick(gains[j], click, rate)
            val o = (at * rate).toInt()
            for (i in k.indices) if (o + i < x.size) x[o + i] += k[i]
        }
        return x
    }

    private class Score(val recall: Int, val total: Int, val extra: Int, val meanMs: Double, val sdMs: Double, val worstMs: Double)

    private fun score(truth: List<Double>, tl: BeatSyncTimeline): Score {
        val found = tl.kickTimesUs.map { it / 1e6 }
        val errors = ArrayList<Double>()
        for (t in truth) {
            val best = found.minByOrNull { abs(it - t) } ?: continue
            if (abs(best - t) < .06) errors += (best - t) * 1000
        }
        val extra = found.count { f -> truth.none { abs(it - f) < .06 } }
        val mean = errors.average()
        val sd = sqrt(errors.map { (it - mean) * (it - mean) }.average())
        return Score(errors.size, truth.size, extra, mean, sd, errors.maxOf { abs(it) })
    }

    private val truth = List(40) { 1.0 + it * .5037 }
    // 0 dB, -12, -18 and -24 dB under the loud kicks.
    private val mixed = List(40) { listOf(.8, .2, .8, .1, .8, .05)[it % 6] }

    private fun assertPrecise(name: String, s: Score, worstMs: Double = 3.0) {
        assertEquals("$name: every hit found", s.total, s.recall)
        assertEquals("$name: no false kicks", 0, s.extra)
        assertTrue("$name: mean error ${s.meanMs} ms", abs(s.meanMs) < 1.5)
        assertTrue("$name: spread ${s.sdMs} ms", s.sdMs < 1.5)
        assertTrue("$name: worst error ${s.worstMs} ms", s.worstMs < worstMs)
    }

    @Test fun loudKicksLandWithinThreeMilliseconds() {
        val loud = List(40) { .8 }
        assertPrecise("click", score(truth, analyze(truth, loud, true, .01, .0, 22)))
        // A punchless 808 used to drift up to ±17 ms (the 11.6 ms analysis hop).
        assertPrecise("808", score(truth, analyze(truth, loud, false, .01, .0, 22)))
    }

    @Test fun softKicksDownToMinus24DbAreFound() {
        assertPrecise("soft click", score(truth, analyze(truth, mixed, true, .01, .0, 22)))
        assertPrecise("soft 808", score(truth, analyze(truth, mixed, false, .01, .0, 22)))
    }

    @Test fun softKicksUnderAHeldPadAreFound() {
        // A 55 Hz pad and a noise bed: soft kicks used to read as punchless bass notes.
        assertPrecise("pad", score(truth, analyze(truth, mixed, true, .02, .25, 22)), worstMs = 4.0)
    }

    @Test fun fastSixteenthsWithAccentsAreAllFound() {
        // 140 BPM sixteenths (107 ms apart): a soft hit right after an accent is a hit.
        val fast = List(120) { 1.0 + it * .1071 + (it % 3) * .0011 }
        val gains = List(120) { if (it % 4 == 0) .8 else .3 }
        assertPrecise("16ths", score(fast, analyze(fast, gains, true, .01, .0, 15)))
    }

    @Test fun sameKicksWhateverTheChunkSizeAndStartTime() {
        // Prévia = MP4: the decoder hands the PCM over in any chunk size and may start at
        // a non-zero timestamp; the kick moments must not depend on either.
        val x = signal(truth.take(12), mixed.take(12), true, .01, .0, 8, rate)
        val reference = feed(x, rate, 4096, 0L).kickTimesUs
        assertTrue(reference.size == 12)
        for (chunk in listOf(1, 1000, 7777))
            assertTrue("chunk $chunk", reference.contentEquals(feed(x, rate, chunk, 0L).kickTimesUs))
        val shifted = feed(x, rate, 4096, 123_456L).kickTimesUs
        assertTrue("start time shifts every kick exactly",
            reference.map { it + 123_456L }.toLongArray().contentEquals(shifted))
    }

    @Test fun otherSampleRatesStayPrecise() {
        for (sr in listOf(22050, 48000, 96000)) {
            val t = truth.take(16)
            val tl = feed(signal(t, mixed.take(16), true, .01, .0, 10, sr), sr, 4096, 0L)
            assertPrecise("$sr Hz", score(t, tl))
        }
    }

    @Test fun softerHitsReactLessButStillReact() {
        assertTrue(KickPicker.strengthOf(0f) == 1f)
        assertEquals(1f / 3f, KickPicker.strengthOf(-12f), 1e-4f)
        assertEquals(KickPicker.MIN_STRENGTH, KickPicker.strengthOf(KickPicker.SOFT_FLOOR_DB), 1e-4f)
        var previous = 2f
        for (db in 0 downTo -30) {
            val s = KickPicker.strengthOf(db.toFloat())
            assertTrue("strength falls with level at $db dB", s < previous)
            previous = s
        }
    }

    @Test fun onsetEnvelopeFindsAStepAndLeavesNoAttackAlone() {
        val env = KickOnsetEnvelope(rate)
        val stepAt = (1.2345 * rate).toInt()
        for (i in 0 until 2 * rate) {
            val t = i.toDouble() / rate
            env.accept(if (i < stepAt) (.001 * sin(2 * PI * 70 * t)).toFloat() else (.5 * sin(2 * PI * 70 * t)).toFloat())
        }
        val refined = env.refine(longArrayOf(1_250_000L, 1_700_000L))
        assertEquals("moved to the step", 1_234_500.0, refined[0].toDouble(), 1_500.0)
        assertEquals("no attack near 1.7 s: the frame time stays", 1_700_000L, refined[1])
    }
}
