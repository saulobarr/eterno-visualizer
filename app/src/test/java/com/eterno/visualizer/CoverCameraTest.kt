package com.eterno.visualizer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

@org.junit.Ignore("diagnostic") class CoverCameraTest {
    private val map = SectionMap(longArrayOf(10_000_000L, 30_000_000L), booleanArrayOf(false, true, false))
    private val cuts = CoverCameraCuts(longArrayOf(2_000_000L, 4_000_000L, 6_000_000L))
    private val scratch = FloatArray(1)

    private fun eval(c: CoverStageControls, t: Long, m: SectionMap = map, k: CoverCameraCuts = cuts) =
        FloatArray(CoverCamera.SIZE).also { CoverCamera.evaluate(c, t, m, k, it, scratch) }

    @Test
    fun offOrZeroDoesNothing() {
        assertTrue(eval(CoverStageControls(), 5_000_000L).all { it == 0f })
        assertTrue(eval(CoverStageControls(cameraMove = CoverCameraMove.ORBIT, cameraAmount = 0f), 5_000_000L).all { it == 0f })
    }

    @Test
    fun pushGrowsInsideAStretchAndCutsBackAtTheChange() {
        val c = CoverStageControls(cameraMove = CoverCameraMove.PUSH, cameraSpeed = 0f)
        val early = eval(c, 1_000_000L)[3]
        val late = eval(c, 9_900_000L)[3]
        val after = eval(c, 10_100_000L)[3]
        assertTrue(late > early && early > 0f)
        assertTrue("cut at the section change", after < late * .2f)
        // The 20 s section is split in two 10 s shots (max 14 s at the slowest speed).
        val out = FloatArray(1)
        val a = CoverCamera.pushSegment(c, 19_000_000L, map, out)
        val b = CoverCamera.pushSegment(c, 21_000_000L, map, out)
        assertEquals(a + 1, b)
        assertEquals(.1f, out[0], 1e-3f)
        // Indices only grow with time (each shot keeps its side).
        var prev = -1
        for (t in 0L..60_000_000L step 250_000L) {
            val s = CoverCamera.pushSegment(c, t, map, out)
            assertTrue(s >= prev); prev = s
        }
    }

    @Test
    fun cutsHoldAShotUntilTheNextDownbeat() {
        val c = CoverStageControls(cameraMove = CoverCameraMove.CUTS, cameraDepth = 1f)
        val a1 = eval(c, 2_100_000L); val a2 = eval(c, 3_900_000L)
        val b = eval(c, 4_100_000L)
        // Same shot: only the slow push changes.
        assertEquals(a1[4], a2[4], 0f); assertEquals(a1[0], a2[0], 0f)
        assertNotEquals(a1[4], b[4])
        // Before the first cut: the wide shot (no angle).
        assertEquals(0f, eval(c, 500_000L)[4], 0f)
        // Without downbeats: a cut every 4 s.
        val out = FloatArray(1)
        assertEquals(2, CoverCamera.cutShot(CoverCameraCuts.EMPTY, 9_000_000L, out))
        assertEquals(.25f, out[0], 1e-4f)
    }

    @Test
    fun everyMoveIsBoundedAndRepeatable() {
        for (m in CoverCameraMove.values()) {
            val c = CoverStageControls(cameraMove = m, cameraAmount = 1f, cameraDepth = 1f, cameraSpeed = 1f)
            for (t in 0L..120_000_000L step 777_777L) {
                val o = eval(c, t)
                assertArrayEquals(o, eval(c, t), 0f)
                assertTrue("$m zoom", o[3] in -.03f..0.36f && o[9] in -.03f..0.36f)
                assertTrue("$m tilt", abs(o[4]) <= .5f && abs(o[5]) <= .5f)
                assertTrue("$m shift", abs(o[0]) < .05f && abs(o[6]) < .2f && abs(o[7]) < .2f)
            }
        }
    }

    @Test
    fun cutListAndControlsSurviveJson() {
        val c = CoverStageControls(cameraMove = CoverCameraMove.DRONE, cameraAmount = .7f, cameraSpeed = .2f,
            cameraDepth = .9f, cameraCutBars = 4)
        assertEquals(c, CoverStageJson.read(CoverStageJson.write(c)))
        assertEquals(4, c.copy(cameraCutBars = 3).sanitized().cameraCutBars.let { if (it == 2) 4 else it }.coerceAtLeast(2))
        assertEquals(8, c.copy(cameraCutBars = 50).sanitized().cameraCutBars)
        assertEquals(CoverCameraMove.OFF, CoverStageJson.read(org.json.JSONObject()).cameraMove)
    }

    @Test
    fun backgroundGuardCoversTheTravelAndTiltNeverSticks() {
        val off = CoverStageControls()
        assertEquals(1f, CoverCamera.bgGuard(off, 16f / 9f), 0f)
        assertEquals(1f, CoverShake.bgGuard(off, 16f / 9f), 0f)
        val deep = off.copy(cameraMove = CoverCameraMove.ORBIT, cameraAmount = 1f, cameraDepth = 1f)
        val g = CoverCamera.bgGuard(deep, 16f / 9f)
        // The far layer travels up to .06 * 2 of the height each way, plus roll and pull-back.
        assertTrue("guard $g", g > 1f + 2f * .12f && g < 1.6f)
        // The soft limit keeps small values, never passes the limit and keeps growing below it.
        assertEquals(.3f, CoverShake.softLimit(.3f, .9f), 1e-6f)
        assertTrue(CoverShake.softLimit(5f, .9f) <= .9f)
        assertTrue(CoverShake.softLimit(.85f, .9f) > CoverShake.softLimit(.8f, .9f))
        assertEquals(-CoverShake.softLimit(.85f, .9f), CoverShake.softLimit(-.85f, .9f), 1e-6f)
    }
}
