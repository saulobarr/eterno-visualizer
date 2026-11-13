package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class ExtendedExportCodecSupportTest {
    @Test fun vp9RequiresWebmWithoutAacAudio() {
        assertEquals("webm",ExportCodec.VP9.container)
        assertFalse(ExportCodec.VP9.supportsAac)
        assertTrue(ExportCodec.VP9.allowedOnAndroid(26,false))
        assertFalse(ExportCodec.VP9.allowedOnAndroid(35,true))
        assertEquals(".webm",ExportCodec.VP9.extension)
    }
    @Test fun av1Mp4IsOnlyPermittedOnSupportedMuxerApi() {
        assertFalse(ExportCodec.AV1.allowedOnAndroid(33,false))
        assertTrue(ExportCodec.AV1.allowedOnAndroid(34,true))
        assertEquals("mp4",ExportCodec.AV1.container)
        assertEquals(".mp4",ExportCodec.AVC.extension)
    }
    @Test fun frameRatesAreAcceptedByPureRenderOptions() {
        for(fps in listOf(24,25,30,48,50,60)) {
            val options=EternoExportOptions(fps=fps,endMs=5_000L,
                codec=ExportCodec.AVC)
            assertEquals(fps,options.fps)
        }
    }
    @Test fun legacyH263AndMpeg4UseMp4WithAac() {
        assertEquals("video/3gpp",ExportCodec.H263.mime)
        assertEquals("video/mp4v-es",ExportCodec.MPEG4.mime)
        for(codec in listOf(ExportCodec.H263,ExportCodec.MPEG4)) {
            assertEquals(".mp4",codec.extension)
            assertTrue(codec.supportsAac)
            assertTrue(codec.allowedOnAndroid(26,true))
        }
    }
}
