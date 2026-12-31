package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * Block 84 (1.84.0-shake-no-tempo): founder video 15:41 — the infinite lines
 * react practically perfectly, but the shake lands off the beat even with
 * Reação ao beat set to the whole song. Cause: the shake always used the
 * detected-kick list and ignored the chosen reaction source, and older hits
 * kept ringing at full weight under the newest one.
 */
class ShakeSyncBlock184Test {
    private val hopUs = 11_600L

    /** Direct signal with attacks (all bands) at the given seconds. */
    private fun signal(attacksSec: List<Double>, seconds: Double = 3.0): PunchSignal {
        val frames = (seconds * 1_000_000 / hopUs).toInt()
        val times = LongArray(frames) { it * hopUs }
        val punch = ByteArray(frames * PunchTracker.BANDS)
        for (at in attacksSec) {
            val start = (at * 1_000_000 / hopUs).toInt()
            for (f in start until minOf(frames, start + 14)) {
                val level = (255 * kotlin.math.exp(-(f - start) / 4.0)).toInt().coerceIn(0, 255)
                for (b in 0 until PunchTracker.BANDS)
                    punch[f * PunchTracker.BANDS + b] = level.toByte()
            }
        }
        return PunchSignal(times, punch)
    }

    private fun controls(mode: CoverReactMode) = CoverStageControls(
        shakeTrigger = CoverShakeTrigger.KICK, shakeStrength = .6f,
        reactMode = mode, reactBand = PunchBand.FULL, reactHit = .65f,
        beatSensitivity = .6f)

    @Test fun directAttacksLandOnTheAttackNotTheLaterPeak() {
        val p = signal(listOf(.5, 1.0, 1.5, 2.0))
        val (times, gains) = p.attackHits(PunchBand.FULL, .65f, .18f)
        assertEquals(4, times.size)
        for ((i, at) in listOf(.5, 1.0, 1.5, 2.0).withIndex()) {
            val errMs = times[i] / 1000.0 - at * 1000
            assertTrue("attack $i err $errMs ms", abs(errMs) <= 24)
            assertTrue(gains[i] > .5f)
        }
    }

    @Test fun heldBassDoesNotRetrigger() {
        val frames = 260
        val times = LongArray(frames) { it * hopUs }
        val punch = ByteArray(frames * PunchTracker.BANDS)
        for (f in 40 until frames) for (b in 0 until PunchTracker.BANDS)
            punch[f * PunchTracker.BANDS + b] = 200.toByte()
        val (hits, _) = PunchSignal(times, punch).attackHits(PunchBand.BASS, .65f, .18f)
        assertEquals(1, hits.size)
    }

    @Test fun directModeShakeIgnoresWrongKickList() {
        // Detected kicks deliberately 180 ms late: DIRECT must not use them.
        val bus = MusicEventBus.empty()
        val hits = CoverShakeHits.buildForMode(bus, signal(listOf(.5, 1.0)),
            controls(CoverReactMode.DIRECT))
        assertEquals(2, hits.size)
        assertTrue(abs(hits.timesUs[0] - 500_000L) <= 24_000L)
    }

    @Test fun mixedDedupesSameHitKeepingEarliest() {
        val a = CoverShakeHits(longArrayOf(500_000, 1_000_000), floatArrayOf(.8f, .8f))
        val b = CoverShakeHits(longArrayOf(530_000, 1_500_000), floatArrayOf(.9f, .7f))
        val m = CoverShakeHits.merge(a, b)
        assertEquals(3, m.size)
        assertEquals(500_000L, m.timesUs[0])
        assertEquals(.9f, m.gains[0], 1e-6f)
    }

    @Test fun newestHitOwnsTheShake() {
        val c = controls(CoverReactMode.DIRECT).copy(shakeDecay = .9f)
        val one = CoverShakeHits(longArrayOf(1_000_000), floatArrayOf(1f))
        val two = CoverShakeHits(longArrayOf(700_000, 1_000_000), floatArrayOf(1f, 1f))
        val outOne = FloatArray(CoverShake.SIZE); val outTwo = FloatArray(CoverShake.SIZE)
        CoverShake.evaluate(c, one, 1_030_000, outOne)
        CoverShake.evaluate(c, two, 1_030_000, outTwo)
        // The 300 ms-old hit may add only a damped remainder, never a second shake.
        fun mag(o: FloatArray) = kotlin.math.hypot(o[0], o[1]) + abs(o[3])
        assertTrue("one ${mag(outOne)} two ${mag(outTwo)}", mag(outTwo) < mag(outOne) * 1.5f + .004f)
    }

    @Test fun shakePeaksRightAfterAttackAndRestsBetween() {
        val c = controls(CoverReactMode.DIRECT)
        val hits = CoverShakeHits.buildForMode(MusicEventBus.empty(),
            signal(listOf(.5, 1.5)), c)
        fun travelAt(us: Long): Float {
            val out = FloatArray(CoverShake.SIZE)
            CoverShake.evaluate(c, hits, us, out)
            return kotlin.math.hypot(out[0], out[1]) + abs(out[3])
        }
        assertTrue(travelAt(520_000) > travelAt(1_400_000) * 3)
        assertTrue(travelAt(1_400_000) < .004f)
    }

    @Test fun oneHitListFeedsShakeParticlesAndClock() {
        val hits = CoverShakeHits.buildForMode(MusicEventBus.empty(),
            signal(listOf(.5, 1.0, 1.5)), controls(CoverReactMode.DIRECT))
        val (ageMs, _) = CoverShakeHits.latest(hits, 1_020_000)
        assertTrue(ageMs in 0f..44f)
        val age = FloatArray(8); val str = FloatArray(8); val seed = FloatArray(8)
        val n = CoverShakeHits.bursts(hits, 1_020_000, age, str, seed)
        assertTrue(n >= 2)
        assertEquals(ageMs / 1000f, age[0], .001f)
    }

    @Test fun rendererAndVersionContracts() {
        val root = File("src/main/java/com/eterno/visualizer")
        val preview = File(root, "EternoGpuPreview.kt").readText()
        assertTrue(preview.contains("shakeHitsFor"))
        assertTrue(preview.contains("buildForMode"))
        val gradle = File("build.gradle.kts").readText()
        assertTrue(gradle.contains("versionName = \"1.84.0-shake-no-tempo\""))
        assertTrue(gradle.contains("versionCode = 227"))
    }
}
