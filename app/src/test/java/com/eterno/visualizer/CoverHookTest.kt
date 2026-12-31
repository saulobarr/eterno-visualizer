package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.Ignore("diagnostic") class CoverHookTest {
    private val out = FloatArray(CoverHook.STATE_SIZE)
    private val none = LongArray(0)

    private fun at(fx: CoverHookFx, tUs: Long, durUs: Long = 30_000_000L, drops: LongArray = none,
                   grid: LongArray = none, bpm: Float = 0f): FloatArray {
        CoverHook.evaluate(fx, tUs, 0L, durUs, drops, grid, bpm, out)
        return out.copyOf()
    }

    @Test fun offIsNeutral() {
        val o = at(CoverHookFx(), 0L)
        assertEquals(0f, o[CoverHook.BLACK], 0f)
        assertEquals(1f, o[CoverHook.ZOOM], 0f)
        assertEquals(0f, o[CoverHook.DIGIT], 0f)
    }

    @Test fun punchStartsBlackAndSettles() {
        val fx = CoverHookFx(style = CoverHookStyle.PUNCH, seconds = 1f)
        val first = at(fx, 0L)
        assertEquals(1f, first[CoverHook.BLACK], 1e-4f)
        assertTrue(first[CoverHook.ZOOM] > 1.2f)
        val after = at(fx, 1_000_000L)
        assertEquals(0f, after[CoverHook.BLACK], 0f)
        assertEquals(1f, after[CoverHook.ZOOM], 0f)
    }

    @Test fun slamZoomCoversItsShake() {
        val fx = CoverHookFx(style = CoverHookStyle.SLAM, seconds = 1f)
        for (ms in 0..1000 step 5) {
            val o = at(fx, ms * 1000L)
            val reach = maxOf(kotlin.math.abs(o[CoverHook.SHAKE_X]), kotlin.math.abs(o[CoverHook.SHAKE_Y]))
            assertTrue("$ms ms", o[CoverHook.ZOOM] >= 1f / (1f - 2f * reach) - 1e-4f)
        }
    }

    @Test fun loopMakesTheLastExportedFrameMatchTheFirst() {
        // A clip from 42 s, 20.4 s long at 30 fps: the frames the export really renders.
        val plan = ExportPlan(fps = 30, durationUs = 20_400_000L, startUs = 42_000_000L)
        val first = plan.timeUs(0L); val last = plan.timeUs(plan.frameCount - 1L)
        for (style in CoverHookStyle.values()) {
            val fx = CoverHookFx(style = style, loop = true)
            CoverHook.evaluate(fx, first, first, last, none, none, 0f, out)
            val a = out.copyOf()
            CoverHook.evaluate(fx, last, first, last, none, none, 0f, out)
            assertEquals(style.name, a.toList(), out.toList())
        }
        // The hook starts at the clip's first frame, not at the song's second 0.
        CoverHook.evaluate(CoverHookFx(style = CoverHookStyle.PUNCH), first, first, last, none, none, 0f, out)
        assertEquals(1f, out[CoverHook.BLACK], 1e-4f)
        // Loop alone still hides the seam (the flash).
        assertEquals(1f, at(CoverHookFx(loop = true), 0L)[CoverHook.WHITE], 1e-4f)
    }

    @Test fun countdownFollowsTheGridBeforeTheDrop() {
        val fx = CoverHookFx(count = CoverCountStyle.FIRST)
        val drops = longArrayOf(10_000_000L, 20_000_000L)
        val grid = LongArray(60) { it * 500_000L }
        assertEquals(0f, at(fx, 8_400_000L, drops = drops, grid = grid)[CoverHook.DIGIT], 0f)
        assertEquals(3f, at(fx, 8_600_000L, drops = drops, grid = grid)[CoverHook.DIGIT], 0f)
        assertEquals(2f, at(fx, 9_100_000L, drops = drops, grid = grid)[CoverHook.DIGIT], 0f)
        val one = at(fx, 9_700_000L, drops = drops, grid = grid)
        assertEquals(1f, one[CoverHook.DIGIT], 0f)
        assertEquals(.2f, one[CoverHook.DIGIT_AGE], 1e-4f)
        assertEquals(.5f, one[CoverHook.BEAT_SEC], 1e-4f)
        assertEquals(0f, at(fx, 10_000_000L, drops = drops, grid = grid)[CoverHook.DIGIT], 0f)
        // Only the first drop, unless every drop is asked.
        assertEquals(0f, at(fx, 19_700_000L, drops = drops, grid = grid)[CoverHook.DIGIT], 0f)
        assertEquals(1f, at(fx.copy(count = CoverCountStyle.EVERY), 19_700_000L, drops = drops, grid = grid)[CoverHook.DIGIT], 0f)
        // A grid with a hole before the drop falls back to the tempo (no 3-second "1").
        val holed = LongArray(10) { it * 500_000L }
        assertEquals(1f, at(fx, 9_600_000L, drops = drops, grid = holed, bpm = 120f)[CoverHook.DIGIT], 0f)
        assertEquals(0f, at(fx, 7_000_000L, drops = drops, grid = holed, bpm = 120f)[CoverHook.DIGIT], 0f)
        // No grid: the tempo spaces the beats (120 BPM = 0.5 s).
        assertEquals(3f, at(fx, 8_600_000L, drops = drops, bpm = 120f)[CoverHook.DIGIT], 0f)
    }

    @Test fun settingsRoundTripAndOldProjectsStayOff() {
        assertEquals(CoverHookFx(), CoverStageJson.read(org.json.JSONObject().put("fxGrain", .1)).hookFx)
        val c = CoverStageControls(hookFx = CoverHookFx(CoverHookStyle.SLAM, 1.4f, CoverCountStyle.EVERY, loop = true))
        assertEquals(c.hookFx, CoverStageJson.read(CoverStageJson.write(c)).hookFx)
        assertEquals(CoverHook.MAX_SEC, CoverHookFx(seconds = 9f).sanitized().seconds, 0f)
    }
}
