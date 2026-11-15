package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BottomElementMotionTest {
    @Test fun restsWithoutAKick() {
        assertEquals(0f, BottomElementMotion.response(1f, -1f), 0f)
        assertEquals(0f, BottomElementMotion.response(0f, 50f), 0f)
    }

    @Test fun slowerThanTheCameraButSameStart() {
        val peakAt = (0..400 step 5).maxByOrNull { BottomElementMotion.response(1f, it.toFloat()) }!!
        assertTrue("peaks after the attack ($peakAt ms)", peakAt in 40..200)
        assertTrue(BottomElementMotion.response(1f, 400f) > .2f)        // still breathing at 400 ms
        assertTrue(BottomElementMotion.response(1f, 1500f) < .05f)      // back to rest
    }

    @Test fun weakKickMovesLess() {
        assertTrue(BottomElementMotion.response(.4f, 120f) < BottomElementMotion.response(1f, 120f) * .5f)
    }
}
