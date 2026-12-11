package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverShatterTest {
    private val on = CoverStageControls(shatterEnabled = true)

    @Test
    fun spreadStartsAndEndsWhole() {
        assertEquals(0f, CoverShatter.spread(0f), 0f)
        assertEquals(0f, CoverShatter.spread(1f), 0f)
        assertEquals(1f, CoverShatter.spread(.5f), 1e-6f)
        assertTrue(CoverShatter.spread(.98f) < .01f)
        var prev = 0f
        for (i in 1..40) { val s = CoverShatter.spread(i / 100f); assertTrue(s >= prev); prev = s }
    }

    @Test
    fun followsTheNewestDropInFlight() {
        val out = FloatArray(3)
        val drops = longArrayOf(10_000_000L, 10_500_000L, 60_000_000L)
        assertFalse(CoverShatter.state(on, 9_000_000L, drops, out))
        assertTrue(CoverShatter.state(on, 10_700_000L, drops, out))
        assertEquals(.2f, out[0], 1e-4f)
        val seed = out[2]
        assertTrue(CoverShatter.state(on, 10_200_000L, drops, out))
        assertTrue(seed != out[2])
        // The cracks show first: the cover is still whole right on the drop.
        assertTrue(CoverShatter.state(on, 10_540_000L, drops, out))
        assertEquals(0f, out[1], 0f)
        val len = CoverShatter.lengthSec(on)
        assertFalse(CoverShatter.state(on, 10_500_000L + (len * 1_000_000L).toLong() + 1, drops, out))
        assertFalse(CoverShatter.state(CoverStageControls(), 10_700_000L, drops, out))
        assertFalse(CoverShatter.state(on, 10_700_000L, LongArray(0), out))
    }

    @Test
    fun controlsSaveAndStayInRange() {
        val c = on.copy(shatterPieces = .9f, shatterForce = .2f, shatterTime = 1f)
        val back = CoverStageJson.read(CoverStageJson.write(c))
        assertEquals(c.shatterEnabled, back.shatterEnabled)
        assertEquals(.9f, back.shatterPieces, 1e-6f)
        assertEquals(.2f, back.shatterForce, 1e-6f)
        val bad = CoverStageControls(shatterPieces = Float.NaN, shatterForce = 9f).sanitized()
        assertTrue(bad.shatterPieces in 0f..1f && bad.shatterForce in 0f..1f)
        assertEquals(CoverShatter.MIN_GRID, CoverShatter.grid(on.copy(shatterPieces = 0f)))
        assertEquals(CoverShatter.MAX_GRID, CoverShatter.grid(on.copy(shatterPieces = 1f)))
        assertEquals(9 * 9 * 6, CoverShatter.vertexCount(on.copy(shatterPieces = 1f)))
    }

    @Test
    fun shadersFollowTheProjectRules() {
        for (src in listOf(CoverShatterShader.VS, CoverShatterShader.FS)) {
            assertFalse(src.contains("pow(") || src.contains("gl_FragCoord"))
        }
        assertTrue(CoverStageShader.FRAGMENT.contains("uniform float uShatter;"))
    }
}
