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
        val offsets = t.indices.map { t[it] - grid[it + 2] }.distinct()
        assertEquals("all kicks on one slid grid", 1, offsets.size)
        assertTrue("slid by about 8 ms, got ${offsets[0]}", abs(offsets[0] - 8_000L) <= 3_000L)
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

    @Test fun lockRunsBeforeHandEditsSoAPlacedKickStays() {
        val tl = BeatSyncTimeline(LongArray(0), FloatArray(0), longArrayOf(grid[2] + 15_000L), floatArrayOf(.9f), 44100, 20_000_000L,
            rhythm = BeatSyncRhythm(beatGridUs = grid))
        val placed = grid[4] + 21_000L
        val out = tl.withKickEdits(KickEdits(addedUs = listOf(placed)), gridLock = true)
        assertArrayEquals(longArrayOf(grid[2], placed), out.kickTimesUs)
        assertArrayEquals(longArrayOf(grid[2] + 15_000L, placed),
            tl.withKickEdits(KickEdits(addedUs = listOf(placed))).kickTimesUs)
    }
}
