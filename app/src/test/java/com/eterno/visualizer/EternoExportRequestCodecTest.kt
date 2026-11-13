package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class EternoExportRequestCodecTest {
    @Test fun serviceRequestRoundTripsAllCodecAndSizingOptions() {
        val original=EternoExportOptions(
            size=ExportSize.PORTRAIT_1080,fps=50,bitrateMbps=18,
            exportAudio=false,audioBitrateKbps=192,startMs=1000,endMs=12_000,
            fileName="preview.webm",codec=ExportCodec.VP9,
            customWidth=1080,customHeight=1920)
        val restored=EternoExportRequestCodec.decode(
            EternoExportRequestCodec.encode(original))
        assertEquals(original,restored)
    }
    @Test fun chosenEncoderNameSurvivesServiceRequest() {
        val original=EternoExportOptions(endMs=5_000L,codec=ExportCodec.H263,
            customWidth=176,customHeight=144,encoderName="c2.android.h263.encoder")
        val restored=EternoExportRequestCodec.decode(
            EternoExportRequestCodec.encode(original))
        assertEquals(original,restored)
        val automatic=EternoExportRequestCodec.decode(EternoExportRequestCodec.encode(
            EternoExportOptions(endMs=5_000L)))
        assertNull(automatic.encoderName)
    }
    @Test fun rejectedUntrustedRequestCannotBecomeExport() {
        try {
            EternoExportRequestCodec.decode("{\"v\":99}")
            fail("Must reject unknown version")
        } catch (_: IllegalArgumentException) { }
    }
}
