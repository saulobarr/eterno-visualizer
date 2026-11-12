package com.eterno.visualizer

import com.eterno.visualizer.render.GeometryBufferPlanner
import org.junit.Assert.*
import org.junit.Test

class GeometryBufferPlannerTest {
    @Test fun legacyCapacityGrowsWhenRequired() {
        val current = GeometryBufferPlanner.INITIAL_FLOATS
        assertEquals(current, GeometryBufferPlanner.grow(current, current))
        assertEquals(current * 2, GeometryBufferPlanner.grow(current, current + 6))
        assertTrue(GeometryBufferPlanner.grow(current, 300_000) >= 300_000)
    }

    @Test fun upperGuardIsDeterministicAndExplicit() {
        val max = GeometryBufferPlanner.MAX_FLOATS
        assertEquals(max, GeometryBufferPlanner.grow(1_200_000, max + 6))
        assertEquals(max, GeometryBufferPlanner.grow(1_200_000, max))
        assertEquals(max, GeometryBufferPlanner.grow(max, max + 6))
    }

    @Test fun rejectsInvalidRequestedSizes() {
        try {
            GeometryBufferPlanner.grow(-1, 10)
            fail("negative capacity should fail")
        } catch (_: IllegalArgumentException) { }
        try {
            GeometryBufferPlanner.grow(10, -1)
            fail("negative request should fail")
        } catch (_: IllegalArgumentException) { }
    }
}
