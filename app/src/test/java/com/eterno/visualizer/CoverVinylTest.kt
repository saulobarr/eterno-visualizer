package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Block 25 (1.25.0): the cover as a spinning vinyl record. */
@org.junit.Ignore("diagnostic") class CoverVinylTest {
    private val vinyl = CoverStageControls(coverShape = CoverShape.VINYL, vinylScratch = false)

    /** Shortest distance between two angles in turns. */
    private fun gap(a: Float, b: Float): Float { val d = abs(a - b) % 1f; return minOf(d, 1f - d) }

    @Test fun speedMapsToRecordRpm() {
        assertEquals(CoverVinyl.MIN_RPM, CoverVinyl.rpm(vinyl.copy(vinylSpeed = 0f)), 1e-6f)
        assertEquals(CoverVinyl.MAX_RPM, CoverVinyl.rpm(vinyl.copy(vinylSpeed = 1f)), 1e-6f)
        assertEquals(33f, CoverVinyl.rpm(vinyl), 1f)
        assertEquals(.30f, CoverVinyl.labelRadius(vinyl.copy(vinylLabel = 0f)), 1e-6f)
        assertEquals(.70f, CoverVinyl.labelRadius(vinyl.copy(vinylLabel = 1f)), 1e-6f)
    }

    @Test fun angleIsAPureFunctionOfMediaTime() {
        assertEquals(0f, CoverVinyl.turns(vinyl, 0f, LongArray(0)), 0f)
        val perSec = CoverVinyl.rpm(vinyl) / 60f
        assertEquals(perSec % 1f, CoverVinyl.turns(vinyl, 1f, LongArray(0)), 1e-5f)
        // Same time, same angle; an hour in, the angle is still precise.
        val late = CoverVinyl.turns(vinyl, 3600.25f, LongArray(0))
        assertEquals(late, CoverVinyl.turns(vinyl, 3600.25f, LongArray(0)), 0f)
        assertTrue(late in 0f..1f)
        // One 60 fps frame turns the record smoothly (no jump).
        var t = 10f
        while (t < 12f) {
            assertTrue(gap(CoverVinyl.turns(vinyl, t, LongArray(0)), CoverVinyl.turns(vinyl, t + 1 / 60f, LongArray(0))) < .02f)
            t += 1 / 60f
        }
    }

    @Test fun scratchPullsBackBeforeTheDropAndReleasesOnIt() {
        assertEquals(0f, CoverVinyl.scratch(-1f), 0f)
        assertEquals(-CoverVinyl.SCRATCH_TURNS, CoverVinyl.scratch(-.03f), 1e-6f)
        assertEquals(-CoverVinyl.SCRATCH_TURNS, CoverVinyl.scratch(0f), 1e-6f)
        assertTrue(abs(CoverVinyl.scratch(.6f)) < .001f)
        // Continuous: no jump between two 60 fps frames.
        var a = -.6f
        while (a < .8f) {
            assertTrue("at $a", abs(CoverVinyl.scratch(a + 1 / 60f) - CoverVinyl.scratch(a)) < .06f)
            a += 1 / 60f
        }
        // Only with the toggle on and drops known.
        val drop = longArrayOf(20_000_000L)
        val on = vinyl.copy(vinylScratch = true)
        val at = 20f
        val shifted = CoverVinyl.turns(on, at, drop)
        val plain = CoverVinyl.turns(vinyl, at, drop)
        assertEquals(CoverVinyl.SCRATCH_TURNS, gap(shifted, plain), 1e-4f)
        assertEquals(plain, CoverVinyl.turns(on, at, LongArray(0)), 0f)
        assertEquals(CoverVinyl.turns(on, 10f, drop), CoverVinyl.turns(vinyl, 10f, drop), 0f)
    }

    @Test fun dropTimesComeFromTheSectionMap() {
        val map = SectionMap(longArrayOf(10_000_000L, 20_000_000L, 30_000_000L), booleanArrayOf(false, true, false, true))
        assertArrayEquals(longArrayOf(10_000_000L, 30_000_000L), map.dropTimesUs)
        assertEquals(0, SectionMap.NONE.dropTimesUs.size)
    }

    @Test fun savedLoadedAndOldProjectsStaySquare() {
        val c = vinyl.copy(vinylSpeed = .2f, vinylLabel = .7f, vinylScratch = false)
        val back = CoverStageJson.read(CoverStageJson.write(c))
        assertEquals(CoverShape.VINYL, back.coverShape)
        assertEquals(.2f, back.vinylSpeed, 1e-6f)
        assertEquals(.7f, back.vinylLabel, 1e-6f)
        assertEquals(false, back.vinylScratch)
        val old = CoverStageJson.read(JSONObject())
        assertEquals(CoverShape.SQUARE, old.coverShape)
        assertEquals(true, old.vinylScratch)
        val wild = c.copy(vinylSpeed = 9f, vinylLabel = Float.NaN).sanitized()
        assertEquals(1f, wild.vinylSpeed, 0f)
        assertEquals(.40f, wild.vinylLabel, 0f)
    }

    @Test
    fun cdAndCassetteSpinSaveAndDrawWithoutTheSquare() {
        assertEquals(listOf(false, true, true, true), CoverShape.values().map { it.spins })
        for (shape in listOf(CoverShape.CD, CoverShape.CASSETTE)) {
            val c = CoverStageControls(coverShape = shape)
            assertEquals(shape, CoverStageJson.read(CoverStageJson.write(c)).coverShape)
        }
        val src = CoverStageShader.FRAGMENT
        assertTrue(src.contains("vec3 cdDisc(") && src.contains("vec3 cassette("))
        assertTrue(!src.contains("pow(") && !src.contains("gl_FragCoord"))
    }

    @Test
    fun cassetteBoxIsShorterThanTheSquare() {
        val sq = CoverSafeZones.boxes(CoverStageControls(), 16f / 9f)[CoverSafeZones.Item.COVER]!!
        val cs = CoverSafeZones.boxes(CoverStageControls(coverShape = CoverShape.CASSETTE), 16f / 9f)[CoverSafeZones.Item.COVER]!!
        assertEquals(sq[2] - sq[0], cs[2] - cs[0], 1e-5f)
        assertEquals((sq[3] - sq[1]) * .64f, cs[3] - cs[1], 1e-5f)
        assertTrue(CoverParticlesShader.VS.contains("uniform float uCoverH;"))
    }
}
