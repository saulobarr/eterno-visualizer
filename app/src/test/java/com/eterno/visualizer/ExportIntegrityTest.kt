package com.eterno.visualizer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportIntegrityTest {
    private val frame = 33_333L

    @Test fun completeFileInSync() {
        val r = ExportIntegrity.audit(450, 450, 0, 449 * frame, 30, 0, 15_000_000L - 23_220L)
        assertFalse(r.truncated)
        assertTrue(r.summary(), r.inSync)
    }

    @Test fun truncatedFileIsFlagged() {
        val r = ExportIntegrity.audit(450, 300, 0, 299 * frame, 30, 0, 10_000_000L)
        assertTrue(r.truncated)
    }

    @Test fun lateAudioStartIsNotInSync() {
        // 0.6.5.1 behaviour: audio content effectively starts 46 ms late and
        // the track runs 46 ms past the video.
        val r = ExportIntegrity.audit(450, 450, 0, 449 * frame, 30, 46_439, 15_046_439L)
        assertFalse(r.inSync)
    }

    @Test fun silentExportIsFine() {
        val r = ExportIntegrity.audit(450, 450, 0, 449 * frame, 30, -1, -1)
        assertTrue(r.inSync)
    }
}
