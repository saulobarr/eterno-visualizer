package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewLiteModeTest {
    @Test fun slowOnlyBelowThreeQuartersOfTarget() {
        assertTrue(PreviewLiteMode.isSlow(20, 30))
        assertFalse(PreviewLiteMode.isSlow(23, 30))
        assertTrue(PreviewLiteMode.isSlow(40, 60))
        assertFalse(PreviewLiteMode.isSlow(0, 30)) // paused, not slow
    }

    @Test fun stepsDownButNeverBelowEco() {
        assertEquals(RenderQuality.HIGH, PreviewLiteMode.effectiveQuality(RenderQuality.HIGH, 0))
        assertEquals(RenderQuality.BALANCED, PreviewLiteMode.effectiveQuality(RenderQuality.HIGH, 1))
        assertEquals(RenderQuality.ECO, PreviewLiteMode.effectiveQuality(RenderQuality.BALANCED, 1))
        assertEquals(RenderQuality.ECO, PreviewLiteMode.effectiveQuality(RenderQuality.ECO, 2))
    }
}
