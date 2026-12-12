package com.eterno.visualizer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** 1.46.0 "Travar na grade". */
class BeatGridLockTest {
    private val beat = 500_000L
    private val grid = LongArray(32) { 1_000_000L + it * beat }

    @Test fun nearlyOnTimeKicksSnapAndFillsStay() {
        val kicks = longArrayOf(grid[2] + 12_000L, grid[3] - 20_000L, grid[4] + beat / 2 + 9_000L,
            grid[5] + 70_000L /* a played-late fill: stays */, grid[6] + beat / 4 - 5_000L)
        val (t, _) = BeatGridLock.apply(kicks, FloatArray(kicks.size) { .3f }, grid)
        assertArrayEquals(longArrayOf(grid[2], grid[3], grid[4] + beat / 2, grid[5] + 70_000L, grid[6] + beat / 4), t)
    }

    @Test fun theGridSlidesOntoTheFirmKicks() {
        // The tracker's grid sits 8 ms early against the real kicks: locking must not pull
        // every kick 8 ms early, only remove the scatter around them.
        val scatter = longArrayOf(3, -4, 6, -2, 0, 5, -6, 2, -1, 4, -3, 1).map { it * 1000L }
        val kicks = LongArray(scatter.size) { grid[it + 2] + 8_000L + scatter[it] }
        val (t, _) = BeatGridLock.apply(kicks, FloatArray(kicks.size) { .9f }, grid)
        // The slide is local (median of the firm kicks around each one), so it may differ by
        // a ms or two along the run; the ±6 ms scatter is gone and the 8 ms stays.
        val offsets = t.indices.map { t[it] - grid[it + 2] }
        assertTrue("scatter removed: $offsets", offsets.max() - offsets.min() <= 3_000L)
        assertTrue("slid by about 8 ms: $offsets", offsets.all { abs(it - 8_000L) <= 3_000L })
    }

    @Test fun twoKicksOnOnePositionMergeWithTheLargerStrength() {
        val (t, s) = BeatGridLock.apply(longArrayOf(grid[3] - 10_000L, grid[3] + 12_000L),
            floatArrayOf(.4f, .8f), grid)
        assertArrayEquals(longArrayOf(grid[3]), t)
        assertEquals(.8f, s[0], 0f)
    }

    @Test fun outsideTheGridOrWithoutOneNothingMoves() {
        val kicks = longArrayOf(100_000L, grid.last() + 200_000L + 7_000L)
        assertArrayEquals(kicks, BeatGridLock.apply(kicks, floatArrayOf(.9f, .9f), grid).first)
        val few = LongArray(4) { it * beat }
        val k = longArrayOf(10_000L, 510_000L)
        assertArrayEquals(k, BeatGridLock.apply(k, floatArrayOf(.9f, .9f), few).first)
    }

    private fun timeline(kicks: LongArray, strengths: FloatArray = FloatArray(kicks.size) { .9f }, g: LongArray = grid) =
        BeatSyncTimeline(LongArray(0), FloatArray(0), kicks, strengths, 44100, 20_000_000L,
            rhythm = BeatSyncRhythm(beatGridUs = g))

    @Test fun placedKicksNearTheGridLandWithTheLockedOnesAndOffGridOnesStay() {
        val tl = timeline(longArrayOf(grid[2] + 15_000L))
        val near = grid[4] + 12_000L
        val off = grid[6] + 60_000L
        val out = tl.withKickEdits(KickEdits(addedUs = listOf(near, off)), gridLock = true)
        assertArrayEquals(longArrayOf(grid[2], grid[4], off), out.kickTimesUs)
        assertArrayEquals(longArrayOf(grid[2] + 15_000L, near, off),
            tl.withKickEdits(KickEdits(addedUs = listOf(near, off))).kickTimesUs)
    }

    @Test fun aDeletedKickNeverTakesItsNeighbourWhenTheLockTurnsOn() {
        val p = grid[5]
        // A flam: the creator deleted the first hit; the second survives the lock.
        val flam = timeline(longArrayOf(p - 25_000L, p + 25_000L), floatArrayOf(.4f, .4f))
        assertArrayEquals(longArrayOf(p),
            flam.withKickEdits(KickEdits(removedUs = listOf(p - 25_000L)), gridLock = true).kickTimesUs)
        // A deleted fill 35 ms after the beat does not delete the kick that snaps onto it.
        val fill = timeline(longArrayOf(p - 25_000L, p + 35_000L), floatArrayOf(.4f, .4f))
        assertArrayEquals(longArrayOf(p),
            fill.withKickEdits(KickEdits(removedUs = listOf(p + 35_000L)), gridLock = true).kickTimesUs)
    }

    @Test fun neverBeforeZeroOrPastTheEnd() {
        val g = LongArray(16) { it * beat }
        // Firm kicks 20 ms early everywhere: the slide is -20 ms; a kick at 3 ms would go to -20 ms.
        val kicks = (longArrayOf(3_000L) + LongArray(10) { g[it + 2] - 20_000L })
        val (t, _) = BeatGridLock.apply(kicks, FloatArray(kicks.size) { .9f }, g, durationUs = 8_000_000L)
        assertTrue("no negative time: ${t.first()}", t.first() >= 0L)
        assertEquals(3_000L, t.first())
    }

    @Test fun eachSectionSlidesOnItsOwnKicks() {
        // The tracker's grid is right in the first half and 20 ms early in the second half.
        val kicks = LongArray(24) { if (it < 12) grid[it + 2] else grid[it + 2] + 20_000L }
        val (t, _) = BeatGridLock.apply(kicks, FloatArray(kicks.size) { .9f }, grid)
        assertArrayEquals("each half keeps its own timing", kicks, t)
    }

    @Test fun toleranceFollowsTheLocalBeat() {
        // A stretch where the grid holds double-time beats (250 ms): its 16ths are 62.5 ms
        // apart, so the snap reach there is 3/8 of that (~23 ms), and a fill 27 ms off stays.
        val g = (LongArray(12) { 1_000_000L + it * beat } + LongArray(12) { 6_750_000L + it * 250_000L })
        val fill = g[14] + 27_000L
        val (t, _) = BeatGridLock.apply(longArrayOf(fill), floatArrayOf(.3f), g)
        assertArrayEquals(longArrayOf(fill), t)
        val near = g[16] + 20_000L
        assertArrayEquals(longArrayOf(g[16]), BeatGridLock.apply(longArrayOf(near), floatArrayOf(.3f), g).first)
    }
}
