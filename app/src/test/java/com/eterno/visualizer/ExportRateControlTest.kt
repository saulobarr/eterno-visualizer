package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class ExportRateControlTest {
    @Test fun optionalCbrAndGopSurviveServiceIntent() {
        val old=EternoExportOptions(endMs=8000L,
            rateMode=ExportRateMode.CBR,gopSeconds=5)
        assertEquals(old,EternoExportRequestCodec.decode(
            EternoExportRequestCodec.encode(old)))
        assertEquals(2,ExportRateMode.CBR.androidCode)
    }
    @Test fun rejectGopOutOfRange() {
        try { EternoExportOptions(endMs=5000L,gopSeconds=50)
            fail("invalid GOP not rejected")
        } catch (_:IllegalArgumentException) {}
    }
}
