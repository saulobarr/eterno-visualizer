package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.Ignore("diagnostic") class CoverDropTest {
    private val drops = longArrayOf(10_000_000L, 30_000_000L)
    private val on = CoverDropFx(style = CoverDropStyle.EDM, amount = 1f, buildSec = 4f)
    private fun at(fx: CoverDropFx, us: Long, ds: LongArray = drops) =
        FloatArray(CoverDrop.STATE_SIZE).also { CoverDrop.evaluate(fx, ds, 0f, us, it) }

    @Test fun offOrNoDropsDoNothing() {
        val s = at(CoverDropFx(), 9_500_000L)
        assertEquals(0f, s[CoverDrop.BUILD], 0f)
        assertEquals(-1f, s[CoverDrop.AGE], 0f)
        val n = at(on, 9_500_000L, LongArray(0))
        assertEquals(0f, n[CoverDrop.BUILD], 0f)
        assertEquals(0f, n[CoverDrop.HIT], 0f)
    }

    @Test fun buildRisesOnlyInsideTheWindowAndExplodesOnTheDrop() {
        assertEquals(0f, at(on, 5_000_000L)[CoverDrop.BUILD], 0f)
        var last = 0f
        for (us in 6_000_000L until 10_000_000L step 250_000L) {
            val b = at(on, us)[CoverDrop.BUILD]
            assertTrue("build never falls at $us", b >= last - 1e-6f)
            last = b
        }
        assertTrue(last > .8f)
        val hit = at(on, 10_000_000L)
        assertEquals(1f, hit[CoverDrop.HIT], 1e-4f)
        assertEquals(0f, hit[CoverDrop.AGE], 1e-6f)
        assertEquals(0f, hit[CoverDrop.INDEX], 0f)
        assertEquals(0f, at(on, 12_000_000L)[CoverDrop.HIT], 0f)
        // The burst outlives the flash: still in the air at 1.8 s, gone after the longest life.
        assertEquals(1.8f, at(on, 11_800_000L)[CoverDrop.BURST_AGE], 1e-4f)
        assertEquals(-1f, at(on, 12_400_000L)[CoverDrop.BURST_AGE], 0f)
    }

    @Test fun closeDropsBuildOnlyAfterTheExplosion() {
        val close = longArrayOf(10_000_000L, 11_000_000L)
        val s = at(on, 10_500_000L, close)
        assertEquals(0f, s[CoverDrop.BUILD], 0f)       // still exploding: no build yet
        assertTrue(s[CoverDrop.HIT] > 0f)
    }

    @Test fun burstGoesFirstAndKeepsTheOthers() {
        val st = at(on, 10_300_000L)
        val age = floatArrayOf(.1f, .4f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
        val str = floatArrayOf(.5f, .6f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
        val seed = floatArrayOf(3f, 4f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
        assertEquals(3, CoverDrop.injectBurst(st, 2, age, str, seed))
        assertEquals(.3f, age[0], 1e-4f)
        assertEquals(1f, str[0], 0f)
        assertEquals(.1f, age[1], 0f)
        assertEquals(4f, seed[2], 0f)
    }

    @Test fun settingsRoundTripAndOldProjectsStayOff() {
        assertEquals(CoverDropFx(), CoverStageJson.read(org.json.JSONObject().put("fxGrain", .1)).dropFx)
        val c = CoverStageControls(dropFx = CoverDropFx(CoverDropStyle.FUNK, .4f, 6f, keepColor = false))
        assertEquals(c.dropFx, CoverStageJson.read(CoverStageJson.write(c)).dropFx)
        assertEquals(CoverDrop.MAX_BUILD, CoverDropFx(buildSec = 99f).sanitized().buildSec, 0f)
    }
}
