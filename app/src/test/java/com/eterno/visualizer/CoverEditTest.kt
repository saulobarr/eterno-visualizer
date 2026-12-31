package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.Ignore("diagnostic") class CoverEditTest {
    private fun bus(kicks: LongArray, strength: Float = .9f): MusicEventBus {
        val n = 400
        val times = LongArray(n) { it * 25_000L }
        return MusicEventBus.from(BeatSyncTimeline(times, FloatArray(n) { .8f }, kicks, FloatArray(kicks.size) { strength },
            44_100, 10_000_000L, rhythm = BeatSyncRhythm(), intensity = FloatArray(n) { .8f }))
    }

    /** Kicks every half second for 8 s; heavy from 4 s. */
    private val kicks = LongArray(16) { it * 500_000L }
    private val sections = SectionMap(longArrayOf(4_000_000L), booleanArrayOf(false, true))
    private val tiktok = CoverEditFx(style = CoverEditStyle.TIKTOK, amount = 1f, density = 1f)

    @Test fun offPlansNothingAndStaysNeutral() {
        val plan = CoverEdit.plan(CoverEditFx(), bus(kicks), sections)
        assertEquals(0, plan.size)
        val out = FloatArray(CoverEdit.STATE_SIZE)
        CoverEdit.evaluate(CoverEditFx(), plan, 1_000_000L, out)
        assertEquals(1f, out[CoverEdit.ZOOM], 0f)
    }

    @Test fun heavyPartsCutMoreAndNoCutRepeats() {
        val plan = CoverEdit.plan(tiktok, bus(kicks), sections)
        val calm = plan.timesUs.count { it < 4_000_000L }
        val heavy = plan.timesUs.count { it >= 4_000_000L }
        assertTrue("calm $calm heavy $heavy", heavy > calm)
        for (i in 1 until plan.size) assertNotEquals(plan.kinds[i - 1], plan.kinds[i])
        for (i in 1 until plan.size) assertTrue(plan.timesUs[i] - plan.timesUs[i - 1] >= CoverEdit.MIN_GAP_US)
    }

    @Test fun onlyDropsAndWeakKicksAreSkipped() {
        val drops = CoverEdit.plan(tiktok.copy(onlyDrops = true), bus(kicks), sections)
        assertTrue(drops.timesUs.all { it >= 4_000_000L })
        assertEquals(0, CoverEdit.plan(tiktok, bus(kicks, strength = .1f), sections).size)
    }

    @Test fun everyCutReturnsToNeutralAndKeepsTheFrameCovered() {
        for (kind in CoverEditKind.values()) {
            val plan = CoverEditPlan(longArrayOf(1_000_000L), arrayOf(kind), floatArrayOf(1f), floatArrayOf(1f))
            val out = FloatArray(CoverEdit.STATE_SIZE)
            for (ms in 0..1100 step 10) {
                CoverEdit.evaluate(tiktok, plan, 1_000_000L + ms * 1000L, out)
                // The zoom always covers the sideways move (no edge of the frame shows).
                // Exact margin: shift plus half the smear on each side, 1 / (1 - 2 * reach).
                val reach = maxOf(kotlin.math.abs(out[CoverEdit.SHAKE_X]) + .5f * kotlin.math.abs(out[CoverEdit.VEL_X]),
                    kotlin.math.abs(out[CoverEdit.SHAKE_Y]))
                val need = 1f / (1f - 2f * reach)
                assertTrue("$kind at $ms ms", out[CoverEdit.ZOOM] >= need - 1e-4f)
            }
            CoverEdit.evaluate(tiktok, plan, 2_400_000L, out)
            assertEquals("$kind settles", 1f, out[CoverEdit.ZOOM], 0f)
            assertEquals(0f, out[CoverEdit.MIRROR], 0f)
        }
    }

    @Test fun aNewCutNeverSnapsTheZoomBack() {
        // A ramp still pushing in, then a mirror cut with a smaller zoom 0.2 s later.
        val plan = CoverEditPlan(longArrayOf(1_000_000L, 1_200_000L), arrayOf(CoverEditKind.RAMP, CoverEditKind.MIRROR),
            floatArrayOf(1f, 1f), floatArrayOf(1f, 1f))
        val out = FloatArray(CoverEdit.STATE_SIZE)
        CoverEdit.evaluate(tiktok, plan, 1_199_000L, out)
        val before = out[CoverEdit.ZOOM]
        CoverEdit.evaluate(tiktok, plan, 1_200_000L, out)
        assertTrue(out[CoverEdit.ZOOM] >= before - .01f)
        assertEquals(1f, out[CoverEdit.MIRROR], 0f)
        assertEquals(2, CoverEdit.every(.6f))
    }

    @Test fun settingsRoundTripAndOldProjectsStayOff() {
        assertEquals(CoverEditFx(), CoverStageJson.read(org.json.JSONObject().put("fxGrain", .1)).editFx)
        val c = CoverStageControls(editFx = CoverEditFx(CoverEditStyle.HARD, .4f, .9f, onlyDrops = true))
        assertEquals(c.editFx, CoverStageJson.read(CoverStageJson.write(c)).editFx)
    }
}
