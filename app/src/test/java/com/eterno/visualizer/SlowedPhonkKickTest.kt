package com.eterno.visualizer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Analisador 3.1: slowed + reverb phonk. Built from what the founder's four
 * "Hyper Slowed + Reverb" tracks showed: a distorted 808 that ripples ~20 times a
 * second, kicks pitched down and stretched, reverb filling the gaps, and 808s that
 * come back after a short silence. Only kicks that pass the default floor count,
 * because those are the ones that move the picture.
 */
class SlowedPhonkKickTest {
    private val rate = 44100

    private fun analyze(x: FloatArray): BeatSyncTimeline {
        val analyzer = BeatSyncAnalyzer(rate)
        val buffer = FloatArray(4096)
        var i = 0
        while (i < x.size) {
            val n = min(buffer.size, x.size - i)
            System.arraycopy(x, i, buffer, 0, n)
            analyzer.accept(buffer, n)
            i += n
        }
        return analyzer.finish()
    }

    /** Kicks that react at the default controls (strictness .70, sensitivity 1). */
    private fun visible(r: BeatSyncTimeline): List<Double> =
        r.kickTimesUs.indices.filter { r.kickStrengths[it] >= BeatSyncLevels.kickFloor(1f, .70f) }
            .map { r.kickTimesUs[it] / 1e6 }

    private fun matches(found: List<Double>, expected: List<Double>, tol: Double = .05): Int =
        expected.count { e -> found.any { abs(it - e) <= tol } }

    /** Distorted 808 with two partials beating: the low band ripples ~20 times a second. */
    private fun ripple808(x: FloatArray, gain: Double, from: Double = 0.0) {
        val notes = doubleArrayOf(41.2, 46.2, 36.7, 43.6)
        var phase = 0.0
        for (i in x.indices) {
            val t = i.toDouble() / rate
            if (t < from) continue
            val f = notes[((t / 1.6).toInt()) % notes.size]
            phase += 2 * PI * f / rate
            val fade = min(1.0, (t - from) / .3)
            x[i] += (gain * fade * tanh(2.8 * (sin(phase) + .5 * sin(2.01 * phase)))).toFloat()
        }
    }

    /** A kick played at ~0.75x: pitch drop 120 -> 34 Hz, slower attack, longer body. */
    private fun slowedKick(gain: Double): FloatArray {
        val n = (.45 * rate).toInt()
        var phase = 0.0
        return FloatArray(n) { i ->
            val t = i.toDouble() / rate
            phase += 2 * PI * (34 + 86 * exp(-t / .04)) / rate
            (gain * (1 - exp(-t / .004)) * exp(-t / .12) * sin(phase) * min(1.0, (n - 1 - i).toDouble() / 400)).toFloat()
        }
    }

    private fun add(x: FloatArray, at: Double, s: FloatArray) {
        val o = (at * rate).toInt()
        for (i in s.indices) if (o + i < x.size) x[o + i] += s[i]
    }

    /** Small Schroeder reverb (4 combs, 2 all-passes): deterministic, ~2 s tail. */
    private fun reverb(x: FloatArray, wet: Float): FloatArray {
        val combs = intArrayOf(1557, 1617, 1491, 1422)
        val out = FloatArray(x.size)
        for (d in combs) {
            val buf = FloatArray(d)
            var p = 0
            for (i in x.indices) {
                val y = buf[p]
                buf[p] = x[i] + y * .86f
                out[i] += y * .25f
                p = (p + 1) % d
            }
        }
        for (d in intArrayOf(225, 556)) {
            val buf = FloatArray(d)
            var p = 0
            for (i in out.indices) {
                val b = buf[p]
                val y = -out[i] + b
                buf[p] = out[i] + b * .5f
                out[i] = y
                p = (p + 1) % d
            }
        }
        return FloatArray(x.size) { (1 - wet) * x[it] + wet * out[it] }
    }

    @Test fun aRippling808AloneIsNotAKickStream() {
        val x = FloatArray(rate * 9)
        ripple808(x, .5)
        val r = analyze(reverb(x, .35f))
        val found = visible(r).filter { it > .5 } // the very first rise from silence may count
        assertTrue("808 ripple produced ${found.size} visible kicks: $found", found.size <= 1)
    }

    @Test fun slowedReverbKicksOverARippling808AreFound() {
        val eighth = .268 // ~112 BPM after slowing
        val patterns = listOf(intArrayOf(0, 3, 6), intArrayOf(0, 2, 5), intArrayOf(0, 3, 4, 6), intArrayOf(0, 2, 3, 6))
        val kicks = ArrayList<Double>()
        for (bar in 0 until 6) for (s in patterns[bar % 4]) kicks.add(1.0 + bar * 8 * eighth + s * eighth)
        val x = FloatArray(rate * 15)
        ripple808(x, .32)
        for ((k, t) in kicks.withIndex()) add(x, t, slowedKick(if (k % 3 == 0) .85 else .7))
        val found = visible(analyze(reverb(x, .35f)))
        val hit = matches(found, kicks)
        assertTrue("found $hit of ${kicks.size}", hit >= (kicks.size * .9).toInt())
        val inRange = found.filter { it in .9..(kicks.last() + .3) }
        assertTrue("${inRange.size} visible kicks for ${kicks.size} real ones", inRange.size <= kicks.size * 1.2)
    }

    @Test fun an808ComingBackAfterAGapIsAHit() {
        // 808 blocks with no 120-300 Hz punch (pitched down), 0.35 s of silence between.
        val starts = (0 until 6).map { 1.0 + it * 1.55 }
        val x = FloatArray(rate * 11)
        for (s in starts) {
            val n = (1.2 * rate).toInt()
            var phase = 0.0
            add(x, s, FloatArray(n) { i ->
                val t = i.toDouble() / rate
                phase += 2 * PI * 41.2 / rate
                (.6 * min(1.0, t / .008) * min(1.0, (n - 1 - i).toDouble() / (.03 * rate)) * tanh(2.0 * sin(phase))).toFloat()
            })
        }
        val found = visible(analyze(x))
        assertTrue("808 returns found ${matches(found, starts)} of 6: $found", matches(found, starts) >= 5)
    }

    @Test fun offGridKicksAreSofterOnlyWhenTheGridIsClear() {
        val beats = LongArray(40) { 1_000_000L + it * 500_000L }
        // 32 kicks on beats and half-beats, plus 8 strays a sixteenth off.
        val onGrid = (0 until 32).map { 1_000_000L + it * 250_000L }
        val strays = (0 until 8).map { 1_125_000L + it * 2_000_000L }
        val kicks = (onGrid + strays).sorted().toLongArray()
        val strengths = FloatArray(kicks.size) { .9f }
        val out = KickPicker.emphasizeGrid(kicks, strengths, beats)
        for (k in kicks.indices) {
            val expected = if (kicks[k] in strays) .9f * KickPicker.OFF_GRID_WEIGHT else .9f
            assertEquals("kick at ${kicks[k]}", expected, out[k], 1e-6f)
        }
        // Kicks that ignore the grid (a random scatter): nothing changes.
        val random = java.util.Random(5)
        val scatter = LongArray(40) { 1_000_000L + (random.nextDouble() * 19_000_000).toLong() }.also { it.sort() }
        val same = FloatArray(scatter.size) { .9f }
        assertArrayEquals(same, KickPicker.emphasizeGrid(scatter, same, beats), 0f)
        // Too few kicks or beats: untouched.
        assertArrayEquals(floatArrayOf(.9f), KickPicker.emphasizeGrid(longArrayOf(1_100_000L), floatArrayOf(.9f), beats), 0f)
    }
}
