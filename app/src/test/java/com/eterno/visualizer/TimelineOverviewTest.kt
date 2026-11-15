package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimelineOverviewTest {
    @Test fun slicesTakeThePeakAndWeakKicksAreHidden() {
        val times = LongArray(100) { it * 100_000L }          // 10 s
        val energy = FloatArray(100) { if (it == 55) 1f else .2f }
        val o = TimelineOverview.from(times, energy, longArrayOf(2_000_000L, 5_000_000L, 7_500_000L),
            floatArrayOf(.9f, .2f, .6f), 10_000_000L, slices = 10)
        assertEquals(1f, o.levels[5], 0f)
        assertEquals(.2f, o.levels[0], 1e-6f)
        assertEquals(2, o.kickPositions.size)
        assertEquals(.2f, o.kickPositions[0], 1e-6f)
        assertEquals(.75f, o.nextKick(.2f)!!, 1e-6f)
        assertNull(o.nextKick(.8f))
    }
}
