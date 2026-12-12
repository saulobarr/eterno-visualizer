package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.45.0: the delay measured from taps along with the kicks. */
class TapCalibrationTest {
    // An irregular phonk-like pattern: kicks on 1, the "and" of 2, 3 and 4 at 140 BPM.
    private val kicks: LongArray = run {
        val beat = 428_571L
        val out = ArrayList<Long>()
        for (bar in 0 until 16) {
            val start = 2_000_000L + bar * 4 * beat
            out += start; out += start + beat + beat / 2; out += start + 2 * beat; out += start + 3 * beat
        }
        out.toLongArray()
    }

    /** Taps on kicks [from, from + count) heard [delayMs] late, with a fixed jitter pattern. */
    private fun taps(delayMs: Int, from: Int = 4, count: Int = 18, jitterMs: Int = 12): LongArray {
        val jitter = intArrayOf(0, 1, -1, 2, -2, 1, 0, -1)
        return LongArray(count) { kicks[from + it] + delayMs * 1000L + jitter[it % jitter.size] * jitterMs * 500L }
    }

    private fun offset(r: TapCalibration.Result): Int {
        assertTrue("an offset, got $r", r is TapCalibration.Result.Offset)
        return (r as TapCalibration.Result.Offset).ms
    }

    @Test fun measuresTheRouteDelay() {
        assertEquals(0, offset(TapCalibration.estimate(taps(0), kicks, 30)))
        assertEquals(40, offset(TapCalibration.estimate(taps(40), kicks, 30)))
        // Bluetooth: longer than half the gap between the "and" of 2 and beat 3 (214 ms).
        assertEquals(240, offset(TapCalibration.estimate(taps(240), kicks, 200)))
        assertEquals(320, offset(TapCalibration.estimate(taps(320), kicks, 200)))
        // People who tap ahead of the beat get a negative offset (the picture moves earlier).
        assertEquals(-35, offset(TapCalibration.estimate(taps(-35), kicks, 30)))
    }

    @Test fun aFewMissedOrExtraTapsDoNotMoveTheResult() {
        val clean = taps(180)
        val messy = clean.toMutableList().apply {
            this[6] += 200_000L            // one tap way off
            add(9, this[9] + 60_000L)      // a double tap
        }.toLongArray()
        assertEquals(180, offset(TapCalibration.estimate(messy, kicks, 200)))
    }

    @Test fun warmUpTapsAreIgnored() {
        val t = taps(100).also { it[0] += 300_000L; it[1] -= 150_000L }
        assertEquals(100, offset(TapCalibration.estimate(t, kicks, 30)))
    }

    @Test fun unsteadyOrTooFewTapsAskForAnotherTry() {
        assertTrue(TapCalibration.estimate(taps(100, count = 10), kicks, 30) is TapCalibration.Result.NeedMore)
        val random = java.util.Random(3)
        val wild = LongArray(18) { 2_000_000L + it * 333_000L + random.nextInt(300_000) }
        val r = TapCalibration.estimate(wild, kicks, 30)
        assertTrue("random taps are not a delay: $r", r !is TapCalibration.Result.Offset)
        assertTrue(TapCalibration.estimate(taps(0), LongArray(1), 30) is TapCalibration.Result.NoBeats)
    }

    @Test fun anEvenBeatWithoutAClearPriorIsAmbiguousNotAGuess() {
        // 128 BPM eighths (234 ms) with a low-latency Bluetooth (80 ms): 80 and 314 fit
        // equally and the 200 ms prior sits between them.
        val eighths = LongArray(60) { 1_000_000L + it * 234_375L }
        val t = LongArray(18) { eighths[4 + it] + 80_000L }
        val r = TapCalibration.estimate(t, eighths, 200)
        assertTrue("got $r", r is TapCalibration.Result.Ambiguous)
    }

    @Test fun denseRollsCannotFitRandomTaps() {
        val roll = LongArray(200) { 1_000_000L + it * 60_000L }
        val refs = TapCalibration.references(roll, FloatArray(roll.size) { .9f }, LongArray(0))
        assertTrue("merged to at least 150 ms apart", (1 until refs.size).all { refs[it] - refs[it - 1] >= 150_000L })
        val random = java.util.Random(11)
        val wild = LongArray(18) { 2_000_000L + it * 300_000L + random.nextInt(150_000) }
        assertTrue(TapCalibration.estimate(wild, refs, 30) !is TapCalibration.Result.Offset)
    }

    @Test fun aDelayPastTheSliderIsReportedNotClamped() {
        val r = TapCalibration.estimate(taps(380), kicks, 200)
        assertTrue("got $r", r is TapCalibration.Result.OutOfRange && r.ms == 380)
    }

    @Test fun evenBeatTiesGoToTheRouteTypicalDelay() {
        // A perfectly even beat 500 ms apart: +250 and -250 fit equally; Bluetooth means late.
        val even = LongArray(40) { 1_000_000L + it * 500_000L }
        val t = LongArray(18) { even[3 + it] + 250_000L }
        assertEquals(250, offset(TapCalibration.estimate(t, even, 200)))
    }

    @Test fun referencesPreferFirmKicksThenTheGrid() {
        val strengths = FloatArray(kicks.size) { if (it % 2 == 0) .9f else .2f }
        assertEquals(kicks.size / 2, TapCalibration.references(kicks, strengths, LongArray(0)).size)
        val grid = LongArray(20) { it * 500_000L }
        assertTrue(grid.contentEquals(TapCalibration.references(kicks, FloatArray(kicks.size) { .1f }, grid)))
    }

    @Test fun heardTimeHasNoLeadAndStopsWhenPaused() {
        val bridge = BeatSyncBridge()
        bridge.displayLeadUs = 40_000L
        assertEquals(PlaybackClock.NO_TIME, bridge.heardUsAt(System.nanoTime()))
        bridge.publishPlayback(5_000L, playing = true, speed = 1f)
        val now = System.nanoTime()
        val heard = bridge.heardUsAt(now)
        // 5 s plus the time since the report, never the 40 ms display lead.
        assertTrue("heard $heard", heard in 5_000_000L..5_030_000L)
        // A touch just before the latest anchor (handler ran after a republish) goes back.
        assertTrue(bridge.heardUsAt(now - 30_000_000L) < heard - 25_000L)
        bridge.publishPlayback(5_050L, playing = true, speed = 1.5f)
        assertEquals("only at 1x", PlaybackClock.NO_TIME, bridge.heardUsAt(System.nanoTime()))
        bridge.publishPlayback(5_100L, playing = false, speed = 1f)
        assertEquals(PlaybackClock.NO_TIME, bridge.heardUsAt(System.nanoTime()))
    }
}
