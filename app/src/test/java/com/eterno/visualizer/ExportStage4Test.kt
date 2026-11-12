package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportStage4Test {
    @Test fun defaultPlanStillStartsAtZero() {
        val plan = ExportPlan(ExportSize.PORTRAIT_720, 30, 1_000_000L)
        assertEquals(30L, plan.frameCount)
        assertEquals(0L, plan.timeUs(0L))
        assertEquals(966_666L, plan.timeUs(29L))
    }

    @Test fun trimmedPlanKeepsSourceClockAndExactFrameStep() {
        val plan = ExportPlan(ExportSize.PORTRAIT_1080, 24, 2_000_000L, 5_000_000L)
        assertEquals(48L, plan.frameCount)
        assertEquals(5_000_000L, plan.timeUs(0L))
        assertEquals(5_041_666L, plan.timeUs(1L))
        assertEquals(6_958_333L, plan.timeUs(47L))
    }

    @Test fun offsetIsAppliedToSourceTimeNotEncoderTime() {
        val plan = ExportPlan(ExportSize.SQUARE_1080, 60, 1_000_000L, 10_000_000L)
        assertEquals(9_900_000L, MusicTimebase.adjustedUs(plan.timeUs(0L), 100))
        assertEquals(60L, plan.frameCount)
    }

    @Test fun kickCameraWithoutTriggerHasNoMovement() {
        val sample = KickCamera.evaluate(-1f, 1f, 5f, 9f, 120f, 1f, true)
        assertEquals(0f, sample.x, 0f)
        assertEquals(0f, sample.y, 0f)
        assertEquals(0f, sample.zoom, 0f)
    }

    @Test fun outputDimensionsAreEvenForH264() {
        assertTrue(ExportSize.values().all { it.width % 2 == 0 && it.height % 2 == 0 })
    }
}
