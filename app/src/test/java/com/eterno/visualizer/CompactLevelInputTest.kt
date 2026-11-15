package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CompactLevelInputTest {
    @Test fun parsesPercentCommaAndClamps() {
        assertEquals(1.5f, CompactLevelInput.parse("150", true, 0f..2f)!!, 1e-6f)
        assertEquals(.25f, CompactLevelInput.parse("25 %", true, 0f..2f)!!, 1e-6f)
        assertEquals(2f, CompactLevelInput.parse("900", true, 0f..2f)!!, 0f)
        assertEquals(7.5f, CompactLevelInput.parse("7,5", false, 2f..20f)!!, 1e-6f)
        assertNull(CompactLevelInput.parse("abc", true, 0f..1f))
    }
}
