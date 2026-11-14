package com.eterno.visualizer

import org.junit.Assert.assertTrue
import org.junit.Test

class RainMotionTest {
    @Test fun rainNeverGoesBackwardsWhenTheMusicCalmsDown() {
        val r = RainMotion()
        var last = -1f
        for (frame in 0 until 600) {
            val loud = (frame / 30) % 2 == 0
            r.step(frame * 33_333L, if (loud) 1f else 0f, if (loud) 1f else 0f, 0f, frame / 30f)
            assertTrue("frame $frame", r.fall >= last)
            last = r.fall
        }
    }

    @Test fun beatMakesItFallFaster() {
        val r = RainMotion()
        assertTrue(r.speed(.5f, 1f, 1f) > 2f * r.speed(.5f, 0f, 0f))
    }

    @Test fun seekingBackDoesNotReverse() {
        val r = RainMotion()
        r.step(10_000_000L, .5f, .5f, 0f, 10f)
        r.step(10_033_000L, .5f, .5f, 0f, 10f)
        val before = r.fall
        r.step(2_000_000L, .5f, .5f, 0f, 2f)
        assertTrue(r.fall > before)
    }

    @Test fun windAlwaysBlowsTheSameWay() {
        val r = RainMotion()
        for (i in 0 until 3000) assertTrue(r.gust(i * .1f) > 0f)
    }
}
