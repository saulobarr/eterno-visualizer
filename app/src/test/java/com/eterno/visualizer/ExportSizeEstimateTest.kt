package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Test

class ExportSizeEstimateTest {
    @Test fun estimatesAndHidesInvalidRanges() {
        assertEquals(" · ≈ 23 MB", ExportSizeEstimate.label(12.0, 0, 15))   // (12+.2)*15/8 = 22.9
        assertEquals("", ExportSizeEstimate.label(12.0, 10, 10))
        assertEquals("", ExportSizeEstimate.label(12.0, null, 10))
        assertEquals(" · ≈ 1.6 GB", ExportSizeEstimate.label(40.0, 0, 330))
    }
}
