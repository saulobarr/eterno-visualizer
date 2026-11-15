package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicEventBusTest {
    private fun timeline(
        kicks: LongArray, strengths: FloatArray,
        grid: LongArray = LongArray(0), bpm: Float = 0f,
        intensity: Float = 0.8f
    ): BeatSyncTimeline {
        val n = 400
        val times = LongArray(n) { it * 25_000L }          // 10 s
        return BeatSyncTimeline(times, FloatArray(n) { intensity }, kicks, strengths,
            44_100, 10_000_000L, rhythm = BeatSyncRhythm(beatGridUs = grid, bpm = bpm),
            intensity = FloatArray(n) { intensity })
    }

    private val punch = MusicEventBus.Response(attackMs = 6f, releaseMs = 180f)

    @Test fun sameTimeGivesSameValueAtAnyFrameRate() {
        val bus = MusicEventBus.from(timeline(longArrayOf(1_000_000, 1_500_000), floatArrayOf(.9f, .5f)))
        // A 60 FPS and a 30 FPS renderer both ask for t = 1.1 s: identical answers.
        val at60 = (0 until 600).map { it * 1_000_000L / 60 }.first { it >= 1_100_000L }
        val at30 = (0 until 300).map { it * 1_000_000L / 30 }.first { it >= 1_100_000L }
        assertEquals(at60, at30)
        assertEquals(bus.envelope(MusicEventKind.KICK, at60, punch),
            bus.envelope(MusicEventKind.KICK, at30, punch), 0f)
    }

    @Test fun attackIsImmediateAndRecoveryIsGradual() {
        val bus = MusicEventBus.from(timeline(longArrayOf(1_000_000), floatArrayOf(1f)))
        val before = bus.envelope(MusicEventKind.KICK, 999_000, punch)
        val at10ms = bus.envelope(MusicEventKind.KICK, 1_010_000, punch)
        val at100ms = bus.envelope(MusicEventKind.KICK, 1_100_000, punch)
        val at600ms = bus.envelope(MusicEventKind.KICK, 1_600_000, punch)
        assertEquals(0f, before, 0f)
        assertTrue("ataque em 10 ms: $at10ms", at10ms > 0.9f)
        assertTrue(at100ms in 0.4f..0.7f)
        assertTrue(at600ms < 0.05f)
    }

    @Test fun weakKickIsSmallButVisibleStrongKickIsBigger() {
        val bus = MusicEventBus.from(timeline(longArrayOf(1_000_000, 3_000_000), floatArrayOf(.25f, .95f)))
        val weak = bus.envelope(MusicEventKind.KICK, 1_020_000, punch)
        val strong = bus.envelope(MusicEventKind.KICK, 3_020_000, punch)
        assertTrue("fraco $weak", weak > 0.15f)
        assertTrue(strong > 3f * weak)
    }

    @Test fun simultaneousKicksDoNotDoubleTheImpact() {
        val bus = MusicEventBus.from(timeline(longArrayOf(1_000_000, 1_004_000), floatArrayOf(.9f, .9f)))
        val v = bus.envelope(MusicEventKind.KICK, 1_030_000, punch)
        assertTrue("saturado: $v", v <= 1f && v > 0.85f)
    }

    @Test fun consumerThresholdFiltersWeakEvents() {
        val bus = MusicEventBus.from(timeline(longArrayOf(1_000_000), floatArrayOf(.3f)))
        val strict = punch.copy(minStrength = .5f)
        assertEquals(0f, bus.envelope(MusicEventKind.KICK, 1_020_000, strict), 0f)
        assertEquals(-1f, bus.ageMs(MusicEventKind.KICK, 1_020_000, .5f), 0f)
        assertEquals(20f, bus.ageMs(MusicEventKind.KICK, 1_020_000), 0.01f)
    }

    @Test fun springRecoveryOvershootsAndSettles() {
        val bus = MusicEventBus.from(timeline(longArrayOf(1_000_000), floatArrayOf(1f)))
        val spring = MusicEventBus.Response(attackMs = 6f, releaseMs = 260f, overshoot = .5f, bounceHz = 3f)
        val samples = (0..900 step 10).map { bus.envelope(MusicEventKind.KICK, 1_000_000L + it * 1000L, spring) }
        assertTrue("passa abaixo de zero na volta", samples.any { it < 0f })
        assertTrue(kotlin.math.abs(samples.last()) < 0.06f)
    }

    @Test fun beatPhaseIsContinuousAndWrapsOnTheGrid() {
        val grid = LongArray(20) { 500_000L + it * 500_000L }    // 120 BPM
        val bus = MusicEventBus.from(timeline(LongArray(0), FloatArray(0), grid, 120f))
        assertEquals(0f, bus.beatPhase(1_000_000), 1e-4f)
        assertEquals(0.5f, bus.beatPhase(1_250_000), 1e-3f)
        assertTrue(bus.beatPhase(1_499_000) > 0.99f)
        assertEquals(5, bus.count(MusicEventKind.DOWNBEAT))
    }

    @Test fun silenceIsDetected() {
        val quiet = MusicEventBus.from(timeline(LongArray(0), FloatArray(0), intensity = 0.01f))
        val loud = MusicEventBus.from(timeline(LongArray(0), FloatArray(0), intensity = 0.7f))
        assertTrue(quiet.isSilent(2_000_000))
        assertTrue(!loud.isSilent(2_000_000))
    }

    @Test fun seededNoiseIsRepeatableAndBounded() {
        val a = (0 until 500).map { SeededNoise.fbm(7, it * 0.037) }
        val b = (0 until 500).map { SeededNoise.fbm(7, it * 0.037) }
        assertEquals(a, b)
        assertTrue(a.all { it in -1f..1f })
        assertTrue(a.zipWithNext().all { (x, y) -> kotlin.math.abs(x - y) < 0.2f })
    }
}
