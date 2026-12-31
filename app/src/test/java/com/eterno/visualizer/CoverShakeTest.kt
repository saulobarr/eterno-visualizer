package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

@org.junit.Ignore("diagnostic") class CoverShakeTest {
    private fun bus(kicks: LongArray, strengths: FloatArray, grid: LongArray = LongArray(0),
                    snares: LongArray = LongArray(0)): MusicEventBus {
        val n = 400
        val times = LongArray(n) { it * 25_000L }
        return MusicEventBus.from(BeatSyncTimeline(times, FloatArray(n) { .8f }, kicks, strengths,
            44_100, 10_000_000L,
            rhythm = BeatSyncRhythm(snareTimesUs = snares, beatGridUs = grid, bpm = if (grid.isEmpty()) 0f else 120f),
            intensity = FloatArray(n) { .8f }))
    }

    private val grid = LongArray(16) { 500_000L + it * 500_000L }
    private val on = CoverStageControls(shakeTrigger = CoverShakeTrigger.KICK, shakeStrength = 1f)

    private fun magnitude(c: CoverStageControls, hits: CoverShakeHits, t: Long): Float {
        val out = FloatArray(CoverShake.SIZE)
        CoverShake.evaluate(c, hits, t, out)
        return hypot(out[0], out[1]) + abs(out[2]) + abs(out[3])
    }

    @Test fun offAndOldProjectsDoNotShake() {
        val b = bus(longArrayOf(1_000_000), floatArrayOf(1f))
        assertEquals(0, CoverShakeHits.build(b, CoverShakeTrigger.OFF, .5f, 1).size)
        // A project saved before 1.4.0 has no shake keys: it keeps its look.
        val old = CoverStageJson.read(JSONObject().put("motionAmount", .5))
        assertEquals(CoverShakeTrigger.OFF, old.shakeTrigger)
        assertEquals(CoverMotionStyle.DRIFT, old.motionStyle)
        val hits = CoverShakeHits.build(b, CoverShakeTrigger.KICK, .5f, 1)
        assertEquals(0f, magnitude(old, hits, 1_030_000), 0f)
    }

    @Test fun shakesOnlyAfterTheChosenHitsAndSettles() {
        val b = bus(longArrayOf(1_000_000, 3_000_000), floatArrayOf(.9f, .9f))
        val hits = CoverShakeHits.build(b, CoverShakeTrigger.KICK, .5f, 1)
        for (style in CoverShakeStyle.values()) {
            val c = on.copy(shakeStyle = style)
            assertEquals("$style antes do kick", 0f, magnitude(c, hits, 990_000), 0f)
            assertTrue("$style no kick", magnitude(c, hits, 1_020_000) > .004f)
            // Back to rest well before the next kick (under 0.1% of the frame).
            assertTrue("$style assentou", magnitude(c, hits, 2_500_000) < 1e-3f)
        }
    }

    @Test fun strongKicksAndEveryNFilterHits() {
        val b = bus(longArrayOf(1_000_000, 2_000_000, 3_000_000, 4_000_000), floatArrayOf(.3f, .95f, .4f, .9f))
        val strong = CoverShakeHits.build(b, CoverShakeTrigger.STRONG_KICK, .5f, 1)
        assertArrayEquals(longArrayOf(2_000_000, 4_000_000), strong.timesUs)
        val half = CoverShakeHits.build(b, CoverShakeTrigger.KICK, .5f, 2)
        assertArrayEquals(longArrayOf(1_000_000, 3_000_000), half.timesUs)
    }

    @Test fun gridTriggersPickBarPositions() {
        val b = bus(LongArray(0), FloatArray(0), grid, snares = longArrayOf(750_000))
        assertEquals(16, CoverShakeHits.build(b, CoverShakeTrigger.BEAT, .5f, 1).size)
        val down = CoverShakeHits.build(b, CoverShakeTrigger.DOWNBEAT, .5f, 1)
        assertArrayEquals(longArrayOf(grid[0], grid[4], grid[8], grid[12]), down.timesUs)
        val back = CoverShakeHits.build(b, CoverShakeTrigger.BACKBEAT, .5f, 1)
        assertEquals(grid[1], back.timesUs[0]); assertEquals(grid[3], back.timesUs[1])
        assertEquals(8, back.size)
        assertArrayEquals(longArrayOf(750_000), CoverShakeHits.build(b, CoverShakeTrigger.SNARE, .5f, 1).timesUs)
    }

    @Test fun sameMediaTimeSameShakeAtAnyFrameRate() {
        val b = bus(longArrayOf(1_000_000, 1_250_000, 1_500_000), floatArrayOf(.9f, .8f, 1f))
        val hits = CoverShakeHits.build(b, CoverShakeTrigger.KICK, .5f, 1)
        for (style in CoverShakeStyle.values()) {
            val c = on.copy(shakeStyle = style, shakeDecay = 1f)
            val a = FloatArray(CoverShake.SIZE); val z = FloatArray(CoverShake.SIZE)
            // A 60 fps preview walks through other frames first; the export jumps straight there.
            for (k in 0 until 90) CoverShake.evaluate(c, hits, 1_000_000L + k * 16_667L, a)
            CoverShake.evaluate(c, hits, 2_483_330L, a)
            CoverShake.evaluate(c, hits, 2_483_330L, z, FloatArray(CoverShake.SCRATCH))
            assertArrayEquals("$style", z, a, 0f)
        }
    }

    @Test fun overlappingHitsNeverExceedTheChosenStrength() {
        val dense = LongArray(40) { 1_000_000L + it * 40_000L }
        val b = bus(dense, FloatArray(40) { 1f })
        val hits = CoverShakeHits.build(b, CoverShakeTrigger.KICK, .5f, 1)
        val out = FloatArray(CoverShake.SIZE)
        for (style in CoverShakeStyle.values()) {
            val c = on.copy(shakeStyle = style, shakeDecay = 1f, shakeRotation = 1f)
            var t = 1_000_000L
            while (t < 3_000_000L) {
                CoverShake.evaluate(c, hits, t, out)
                assertTrue("$style x", abs(out[0]) <= CoverShake.travel(c) + 1e-6f)
                assertTrue("$style y", abs(out[1]) <= CoverShake.travel(c) + 1e-6f)
                assertTrue("$style roll", abs(out[2]) <= CoverShake.maxRoll(c) + 1e-6f)
                assertTrue("$style zoom", abs(out[3]) <= CoverShake.maxZoom(c) + 1e-6f)
                t += 7_000L
            }
        }
    }

    @Test fun strengthAndFrequencyChangeTheShake() {
        val b = bus(longArrayOf(1_000_000), floatArrayOf(1f))
        val hits = CoverShakeHits.build(b, CoverShakeTrigger.KICK, .5f, 1)
        val soft = on.copy(shakeStyle = CoverShakeStyle.RUMBLE, shakeStrength = .25f)
        val hard = soft.copy(shakeStrength = 1f)
        assertTrue(magnitude(hard, hits, 1_030_000) > 3f * magnitude(soft, hits, 1_030_000))
        // Faster frequency: more zero crossings of x in the first 300 ms.
        fun crossings(c: CoverStageControls): Int {
            val out = FloatArray(CoverShake.SIZE)
            var last = 0f; var n = 0
            var t = 1_001_000L
            while (t < 1_300_000L) {
                CoverShake.evaluate(c, hits, t, out)
                if (last != 0f && (out[0] > 0f) != (last > 0f)) n++
                last = out[0]; t += 1_000L
            }
            return n
        }
        val slow = crossings(hard.copy(shakeFrequency = 0f, shakeDecay = 1f))
        val fast = crossings(hard.copy(shakeFrequency = 1f, shakeDecay = 1f))
        assertTrue("lento $slow rápido $fast", fast > 2 * slow)
    }

    @Test fun cameraOverscanHidesTheEdges() {
        val c = on.copy(shakeRotation = 1f)
        assertEquals(1f, CoverShake.overscan(c.copy(shakeTrigger = CoverShakeTrigger.OFF), 16f / 9f), 0f)
        assertEquals(1f, CoverShake.overscan(c.copy(shakeTarget = CoverShakeTarget.COVER), 16f / 9f), 0f)
        for (aspect in floatArrayOf(16f / 9f, 1f, 9f / 16f)) {
            val k = CoverShake.overscan(c, aspect)
            // Half the visible frame after zoom must still fit inside the frame after the largest shift.
            val shiftUv = maxOf(CoverShake.travel(c) / aspect, CoverShake.travel(c))
            assertTrue("aspect $aspect overscan $k", .5f / k + shiftUv <= .5f)
        }
    }

    @Test fun shakeSettingsRoundTripAndSanitize() {
        val c = CoverStageControls(shakeTrigger = CoverShakeTrigger.BACKBEAT, shakeStyle = CoverShakeStyle.GLITCH,
            shakeTarget = CoverShakeTarget.BACKGROUND, shakeStrength = .8f, shakeFrequency = .2f,
            shakeDecay = .7f, shakeRotation = .1f, shakeEvery = 4, shakeThreshold = .9f,
            motionStyle = CoverMotionStyle.FIGURE8)
        assertEquals(c.sanitized(), CoverStageJson.read(CoverStageJson.write(c)))
        val bad = CoverStageControls(shakeStrength = Float.NaN, shakeEvery = 3, shakeFrequency = 9f).sanitized()
        assertEquals(.5f, bad.shakeStrength, 0f)
        assertEquals(1, bad.shakeEvery)
        assertEquals(1f, bad.shakeFrequency, 0f)
    }

    @Test fun motionStylesAreBoundedSmoothAndDriftIsUnchanged() {
        val a = FloatArray(3); val b = FloatArray(3)
        // DRIFT is still the 1.1.0 motion.
        CoverStageMath.motionShape(CoverMotionStyle.DRIFT, 7.3f, .4f, 1, a)
        CoverStageMath.drift(7.3f, .4f, 1, b)
        assertArrayEquals(b, a, 0f)
        for (style in CoverMotionStyle.values()) for (speed in floatArrayOf(0f, .5f, 1f)) {
            var t = 0f
            CoverStageMath.motionShape(style, t, speed, 2, a)
            while (t < 30f) {
                t += 1f / 60f
                CoverStageMath.motionShape(style, t, speed, 2, b)
                for (i in 0..2) {
                    assertTrue("$style limite", abs(b[i]) <= 1f)
                    assertTrue("$style salto ${b[i] - a[i]}", abs(b[i] - a[i]) < .2f)
                }
                b.copyInto(a)
            }
        }
    }

    @Test fun breatheZoomsOnlyItsTargets() {
        val c = CoverStageControls(motionStyle = CoverMotionStyle.BREATHE, motionAmount = 1f,
            motionTarget = CoverMotionTarget.COVER)
        assertEquals(1f, CoverStageMath.motionZoom(c, 3f, cover = false), 0f)
        var lo = 2f; var hi = 0f
        for (k in 0 until 600) {
            val z = CoverStageMath.motionZoom(c, k * .05f, cover = true)
            lo = minOf(lo, z); hi = maxOf(hi, z)
        }
        assertTrue(lo >= 1f && hi > 1.03f && hi <= 1.046f)
        assertEquals(1f, CoverStageMath.motionZoom(c.copy(motionStyle = CoverMotionStyle.ORBIT), 3f, true), 0f)
    }
}
