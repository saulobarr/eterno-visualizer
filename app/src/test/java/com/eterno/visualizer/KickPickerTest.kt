package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/** Analisador 3.0 (bloco 1.2): synthetic material with known answers. */
class KickPickerTest {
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

    /** Phonk-style kick: pitch drop 158 -> 48 Hz, short click; tail in seconds (2 s = 808). */
    private fun kick(gain: Double, tail: Double): FloatArray {
        val n = ((tail + .05) * rate).toInt()
        var phase = 0.0
        val fade = (.08 * rate).toInt()
        return FloatArray(n) { i ->
            val t = i.toDouble() / rate
            val f = 48 + 110 * exp(-t / .03)
            phase += 2 * PI * f / rate
            val decay = if (tail < .3) exp(-t / .07) else exp(-t / (tail / 2.5))
            val click = if (t < .01) .3 * exp(-t / .002) else 0.0
            val out = gain * ((1 - exp(-t / .001)) * decay * sin(phase) + click)
            (out * min(1.0, (n - 1 - i).toDouble() / fade)).toFloat()
        }
    }

    private fun mix(seconds: Double, events: List<Pair<Double, FloatArray>>): FloatArray {
        val out = FloatArray((seconds * rate).toInt())
        for ((t, s) in events) {
            val o = (t * rate).toInt()
            for (i in s.indices) if (o + i < out.size) out[o + i] += s[i]
        }
        return out
    }

    private fun matches(found: LongArray, expected: List<Double>, toleranceSec: Double = .05): Int =
        expected.count { e -> found.any { abs(it / 1e6 - e) <= toleranceSec } }

    @Test fun silenceAndHissProduceNoKicks() {
        assertEquals(0, analyze(FloatArray(rate * 6)).kickTimesUs.size)
        val random = java.util.Random(7)
        val hiss = FloatArray(rate * 6) { .01f * (random.nextFloat() * 2 - 1) }
        assertEquals("hiss at -40 dBFS is not a kick", 0, analyze(hiss).kickTimesUs.size)
    }

    @Test fun long808CountsOnceAndIdenticalHitsGetIdenticalStrength() {
        val hit = kick(.9, 2.0)
        val times = listOf(1.0, 3.5, 6.0, 8.5)
        val r = analyze(mix(11.0, times.map { it to hit }))
        assertEquals(times.size, r.kickTimesUs.size)
        assertEquals(times.size, matches(r.kickTimesUs, times))
        val spread = r.kickStrengths.maxOrNull()!! - r.kickStrengths.minOrNull()!!
        assertTrue("same hit, same strength (spread $spread)", spread < .05f)
    }

    @Test fun weakKickIsDetectedAndVisiblyReacts() {
        val strong = kick(.9, .2)
        val weak = kick(.3, .2)
        val times = (0 until 16).map { 1.0 + it * .5 }
        val r = analyze(mix(10.0, times.mapIndexed { i, t -> t to if (i % 2 == 0) strong else weak }))
        assertEquals(16, matches(r.kickTimesUs, times))
        val frame = BeatSyncFrame()
        val react = times.map { t -> r.sample(((t + .02) * 1e6).toLong(), 1f, frame); frame.kick }
        val strongAvg = react.filterIndexed { i, _ -> i % 2 == 0 }.average()
        val weakAvg = react.filterIndexed { i, _ -> i % 2 == 1 }.average()
        assertTrue("weak kick reacts ($weakAvg vs $strongAvg)", weakAvg > .40 * strongAvg)
        assertTrue("but less than a strong one", weakAvg < .80 * strongAvg)
    }

    @Test fun sustainedBassNotesAreNotKicks() {
        val strong = kick(.9, .2)
        val note = FloatArray(2 * rate) { i ->
            val t = i.toDouble() / rate
            (.5 * sin(2 * PI * 55 * t) * min(1.0, t / .01) * exp(-t / 1.5) *
                min(1.0, (2 * rate - 1 - i).toDouble() / (.08 * rate))).toFloat()
        }
        val kicks = (0 until 16).map { 1.0 + it * .5 }
        val events = kicks.map { it to strong } + (0 until 4).map { 1.25 + it * 2.0 to note }
        val r = analyze(mix(10.0, events))
        assertEquals(16, matches(r.kickTimesUs, kicks))
        assertEquals("bass note onsets must not become kicks", 16, r.kickTimesUs.size)
    }

    @Test fun hatsOverASubBassAreNotKicks() {
        val strong = kick(.9, .2)
        val hat = FloatArray((.04 * rate).toInt()) { i ->
            val random = java.util.Random(i.toLong())
            (.25 * (random.nextFloat() * 2 - 1) * exp(-i / (.01 * rate))).toFloat()
        }
        val kicks = (0 until 24).map { 1.0 + it * .4 }
        val events = kicks.map { it to strong } + (0 until 48).map { 1.1 + it * .2 to hat }
        val x = mix(12.0, events)
        for (i in x.indices) x[i] += (.3 * sin(2 * PI * 50 * i.toDouble() / rate)).toFloat()
        val r = analyze(x)
        assertEquals(24, matches(r.kickTimesUs, kicks))
        assertEquals("no false kicks from hats", 24, r.kickTimesUs.size)
        assertEquals(150f, r.rhythm.bpm, 4f)
    }

    @Test fun snaresOnTheBackbeatAreNotKicks() {
        val strong = kick(.9, .2)
        val snare = FloatArray((.2 * rate).toInt()) { i ->
            val t = i.toDouble() / rate
            val random = java.util.Random(i * 31L)
            (.5 * exp(-t / .05) * (.6 * (random.nextFloat() * 2 - 1) + .7 * sin(2 * PI * 190 * t))).toFloat()
        }
        val kicks = (0 until 8).map { 1.0 + it * 1.2 }
        val snares = kicks.map { it + .6 }
        val r = analyze(mix(12.0, kicks.map { it to strong } + snares.map { it to snare }))
        assertEquals(8, matches(r.kickTimesUs, kicks))
        assertEquals("snares must not become kicks", 8, r.kickTimesUs.size)
    }

    @Test fun kicksUnderALoudSustained808AreFound() {
        // Dense phonk: a loud 808 holds the sub-bass, so a kick barely raises the
        // combined low band; only its 120-300 Hz punch jumps.
        val strong = kick(.55, .2)
        val kicks = (0 until 16).map { 1.0 + it * .55 }
        val x = mix(10.5, kicks.map { it to strong })
        for (i in x.indices) {
            val t = i.toDouble() / rate
            x[i] += (.75 * sin(2 * PI * 45 * t) * min(1.0, t / .05)).toFloat()
        }
        val r = analyze(x)
        assertTrue("found ${matches(r.kickTimesUs, kicks)} of 16", matches(r.kickTimesUs, kicks) >= 13)
    }

    @Test fun fastRollsKeepEveryHit() {
        val strong = kick(.9, .2)
        val times = (0 until 4).flatMap { b -> (0 until 4).map { j -> 1.0 + b * 1.5 + j * .107 } }
        val r = analyze(mix(8.0, times.map { it to strong }))
        assertEquals(16, matches(r.kickTimesUs, times, .04))
        val frame = BeatSyncFrame()
        for (t in times) {
            r.sample(((t + .02) * 1e6).toLong(), 1f, frame)
            assertTrue("roll hit at $t reacts", frame.kick > .5f)
        }
    }

    @Test fun kickFloorIsSoftAndFollowsTheControls() {
        assertEquals(.31f, BeatSyncLevels.kickFloor(1f, .70f), .001f)
        assertEquals(0f, BeatSyncLevels.kickWeight(.20f, 1f, .70f), .001f)
        assertEquals(1f, BeatSyncLevels.kickWeight(.40f, 1f, .70f), .001f)
        assertTrue(BeatSyncLevels.kickFloor(2f, .70f) < BeatSyncLevels.kickFloor(1f, .70f))
        assertTrue(BeatSyncLevels.kickFloor(1f, 1f) > BeatSyncLevels.kickFloor(1f, 0f))
        assertEquals(1f, BeatSyncLevels.kickLift(1f), .0001f)
        assertEquals(.59f, BeatSyncLevels.kickLift(.5f), .01f)
    }
}
