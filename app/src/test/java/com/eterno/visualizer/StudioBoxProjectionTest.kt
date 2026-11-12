package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class StudioBoxProjectionTest {
    @Test fun rotatingCubeUsesStableMediaTime() {
        val out = FloatArray(16)
        StudioBoxProjection.compute(out, 1450L, 30f, .75f)
        val snapshot = out.copyOf()
        StudioBoxProjection.compute(out, 3020L, 30f, .75f)
        StudioBoxProjection.compute(out, 1450L, 30f, .75f)
        assertArrayEquals(snapshot, out, 0f)
        assertTrue(out.all { it.isFinite() })
    }

    @Test fun allTwelveEdgesConnectValidVertices() {
        assertEquals(12, StudioBoxProjection.edgeStart.size)
        assertEquals(12, StudioBoxProjection.edgeEnd.size)
        assertTrue(StudioBoxProjection.edgeStart.all { it in 0..7 })
        assertTrue(StudioBoxProjection.edgeEnd.all { it in 0..7 })
        assertTrue(StudioBoxProjection.edgeStart.indices.all {
            StudioBoxProjection.edgeStart[it] != StudioBoxProjection.edgeEnd[it] })
    }
}
