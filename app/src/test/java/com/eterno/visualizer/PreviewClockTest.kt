package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PreviewClockTest {
    @Test fun pausedClockStaysOnThePlayerPosition() {
        assertEquals(5_000_000L, PlaybackClock.positionUs(5_000_000L, 0L, 900_000_000L, 1f, false, 30_000L))
    }

    @Test fun playingClockAddsElapsedTimeAndDisplayLead() {
        // 40 ms since the last report + 30 ms display lead.
        assertEquals(1_070_000L, PlaybackClock.positionUs(1_000_000L, 0L, 40_000_000L, 1f, true, 30_000L))
    }

    @Test fun speedScalesElapsedAndLead() {
        assertEquals(1_140_000L, PlaybackClock.positionUs(1_000_000L, 0L, 40_000_000L, 2f, true, 30_000L))
    }

    @Test fun staleReportStopsExtrapolatingAndLeadIsClamped() {
        val us = PlaybackClock.positionUs(0L, 0L, 5_000_000_000L, 1f, true, 999_000L)
        assertEquals(PlaybackClock.MAX_EXTRAPOLATION_NS / 1000L + BeatSyncBridge.MAX_DISPLAY_LEAD_US, us)
    }

    @Test fun frameTimePrefersAnalysisThenRequestThenPlayer() {
        assertEquals(10L, PlaybackClock.frameUs(10L, 20L, 30L))
        assertEquals(20L, PlaybackClock.frameUs(null, 20L, 30L))
        assertEquals(30L, PlaybackClock.frameUs(null, null, 30L))
        assertEquals(0L, PlaybackClock.frameUs(null, null, -5L))
        assertNull(PlaybackClock.frameUs(null, null, null))
    }

    @Test fun bridgeFollowsThePlayerWithoutAnyAnalysis() {
        val bridge = BeatSyncBridge()
        assertNull("no song loaded yet", bridge.playbackUs(0))
        bridge.publishPlayback(12_345L, playing = false, speed = 1f, hasMedia = true)
        assertEquals(12_345_000L, bridge.playbackUs(0))
        bridge.publishPlayback(12_345L, playing = false, speed = 1f, hasMedia = false)
        assertNull(bridge.playbackUs(0))
    }

    @Test fun previewNoLongerUsesTheFreeRunningClockForMediaTime() {
        val src = (File("app/src/main/java/com/eterno/visualizer/EternoGpuPreview.kt").takeIf { it.exists() }
            ?: File("src/main/java/com/eterno/visualizer/EternoGpuPreview.kt")).readText()
        assertTrue(src.contains("PlaybackClock.frameUs("))
        assertTrue(src.contains("engine.update(levelsFlow.value, s, dt, frameUs)"))
        assertTrue(src.contains("mediaTimeMs = frameUs?.let { it / 1000L } ?: (engine.time * 1000f).toLong()"))
    }
}
