package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.Ignore("diagnostic") class CoverColorTest {
    private val kicks = CoverShakeHits(LongArray(40) { 1_000_000L + it * 500_000L }, FloatArray(40) { 1f })

    @Test fun sheenNeverRunsBackwardsAndOnlySpeedsUpOnTheKick() {
        val track = CoverSheenTrack.from(kicks)
        var last = -1.0
        for (t in 0L..30_000_000L step 16_667L) {
            val p = track.phase(t, react = true)
            assertTrue("t=$t", p >= last); last = p
        }
        // Reacting goes further than the steady pass; off is the steady pass exactly.
        assertTrue(track.phase(20_000_000L, true) > track.phase(20_000_000L, false) + 1.0)
        assertEquals(20.0 / CoverSheenTrack.PERIOD_SEC, track.phase(20_000_000L, false), 1e-9)
        assertEquals(20.0 / CoverSheenTrack.PERIOD_SEC, CoverSheenTrack.EMPTY.phase(20_000_000L, true), 1e-9)
        // Each kick adds its boost, eased in over EASE_SEC: no jump between frames.
        val a = track.phase(1_000_000L, true)
        val b = track.phase(1_016_667L, true)
        assertTrue(b - a < .01)
        val pos = track.position(17_123_456L, true)
        assertTrue(pos in 0f..1f)
    }

    @Test fun tintTargetsAndJson() {
        val out = FloatArray(2)
        fun where(t: CoverTintTarget) = CoverStageControls(tintTarget = t).also { CoverTint.stageTargets(it, out) }
        where(CoverTintTarget.ORIGINAL); assertEquals(listOf(0f, 0f), out.toList())
        where(CoverTintTarget.BACKGROUND); assertEquals(listOf(1f, 0f), out.toList())
        where(CoverTintTarget.COVER); assertEquals(listOf(0f, 1f), out.toList())
        where(CoverTintTarget.BOTH); assertEquals(listOf(1f, 1f), out.toList())
        where(CoverTintTarget.ALL); assertEquals(listOf(0f, 0f), out.toList())
        assertTrue(CoverTint.general(CoverStageControls(tintTarget = CoverTintTarget.ALL)))
        val c = CoverStageControls(tintTarget = CoverTintTarget.BOTH, tintHex = "#38D6FF", tintAmount = .4f, fxSheenBeat = false)
        assertEquals(c, CoverStageJson.read(CoverStageJson.write(c)))
        val old = CoverStageJson.read(org.json.JSONObject())
        assertEquals(CoverTintTarget.ORIGINAL, old.tintTarget)
        assertTrue(old.fxSheenBeat)
        assertEquals("#FF4F8B", c.copy(tintHex = "nope").sanitized().tintHex)
    }
}
