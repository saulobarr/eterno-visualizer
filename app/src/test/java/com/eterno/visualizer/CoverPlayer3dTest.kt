package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.Ignore("diagnostic") class CoverPlayer3dTest {
    private val out = FloatArray(CoverPlayer3d.STATE_SIZE)

    @Test fun offIsNeutral() {
        CoverPlayer3d.motion(CoverPlayer3dFx(), 12.3f, 1f, out)
        assertEquals(0f, out[CoverPlayer3d.YAW], 0f)
        assertEquals(0f, out[CoverPlayer3d.PITCH], 0f)
        assertEquals(1f, out[CoverPlayer3d.SCALE], 0f)
    }

    @Test fun kickNodsAndBreathesWithinLimits() {
        val fx = CoverPlayer3dFx(tilt = 1f, breathe = 1f)
        CoverPlayer3d.motion(fx, 5f, 0f, out)
        val calmPitch = out[CoverPlayer3d.PITCH]; val calmScale = out[CoverPlayer3d.SCALE]
        CoverPlayer3d.motion(fx, 5f, 1f, out)
        assertTrue(out[CoverPlayer3d.PITCH] < calmPitch)
        assertTrue(out[CoverPlayer3d.SCALE] > calmScale)
        for (i in 0..2000) {
            CoverPlayer3d.motion(fx, i * .05f, (i % 7) / 6f, out)
            assertTrue(kotlin.math.abs(out[CoverPlayer3d.YAW]) <= CoverPlayer3d.MAX_TILT)
            assertTrue(kotlin.math.abs(out[CoverPlayer3d.PITCH]) <= CoverPlayer3d.MAX_TILT)
            assertTrue(out[CoverPlayer3d.SCALE] in .98f..1.05f)
        }
    }

    @Test fun sameMediaTimeSameMotion() {
        val fx = CoverPlayer3dFx(tilt = .7f, breathe = .4f)
        CoverPlayer3d.motion(fx, 33.3f, .5f, out)
        val a = out.copyOf()
        CoverPlayer3d.motion(fx, 1f, 0f, out)
        assertNotEquals(a[0], out[0])
        CoverPlayer3d.motion(fx, 33.3f, .5f, out)
        assertEquals(a.toList(), out.toList())
    }

    @Test fun settingsRoundTripAndOldProjectsStayOff() {
        assertEquals(CoverPlayer3dFx(), CoverStageJson.read(org.json.JSONObject().put("fxGrain", .1)).player3d)
        val c = CoverStageControls(player3d = CoverPlayer3dFx(.3f, .4f, .5f, .6f, .7f, trail = true))
        assertEquals(c.player3d, CoverStageJson.read(CoverStageJson.write(c)).player3d)
        assertEquals(1f, CoverPlayer3dFx(tilt = 3f).sanitized().tilt, 0f)
    }
}
