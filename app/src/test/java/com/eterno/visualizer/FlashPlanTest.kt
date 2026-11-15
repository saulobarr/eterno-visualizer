package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FlashPlanTest {
    @Test fun rollsNeverFlashMoreThanThreeTimesASecond() {
        val times = LongArray(20) { 1_000_000L + it * 107_000L }   // 16th rolls
        val plan = FlashPlan.from(times, FloatArray(20) { 1f })
        for (i in 1 until plan.timesUs.size)
            assertTrue(plan.timesUs[i] - plan.timesUs[i - 1] >= FlashPlan.MIN_GAP_US)
        val perSecond = plan.timesUs.count { it in 1_000_000L until 2_000_000L }
        assertTrue("flashes in one second: $perSecond", perSecond <= 3)
    }

    @Test fun weakKicksDoNotFlash() {
        val plan = FlashPlan.from(longArrayOf(1_000_000L, 2_000_000L), floatArrayOf(.3f, .9f))
        assertEquals(1, plan.timesUs.size)
        assertEquals(0f, plan.sample(1_050_000L), 0f)
        assertTrue(plan.sample(2_000_000L) > .85f)
        assertTrue(plan.sample(2_400_000L) < .1f)
    }
}
