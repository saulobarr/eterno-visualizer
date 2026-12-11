package com.eterno.visualizer

import org.junit.Assert.assertEquals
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
        val none = PlaybackClock.NO_TIME
        assertEquals(10L, PlaybackClock.frameUs(10L, 20L, 30L))
        assertEquals(20L, PlaybackClock.frameUs(none, 20L, 30L))
        assertEquals(30L, PlaybackClock.frameUs(none, none, 30L))
        assertEquals(0L, PlaybackClock.frameUs(none, none, -5L))
        assertEquals(none, PlaybackClock.frameUs(none, none, none))
    }

    @Test fun bridgeFollowsThePlayerWithoutAnyAnalysis() {
        val bridge = BeatSyncBridge()
        assertEquals("no song loaded yet", PlaybackClock.NO_TIME, bridge.playbackUs(0))
        bridge.publishPlayback(12_345L, playing = false, speed = 1f, hasMedia = true)
        assertEquals(12_345_000L, bridge.playbackUs(0))
        bridge.publishPlayback(12_345L, playing = false, speed = 1f, hasMedia = false)
        assertEquals(PlaybackClock.NO_TIME, bridge.playbackUs(0))
    }

    @Test fun previewNoLongerUsesTheFreeRunningClockForMediaTime() {
        val src = (File("app/src/main/java/com/eterno/visualizer/EternoGpuPreview.kt").takeIf { it.exists() }
            ?: File("src/main/java/com/eterno/visualizer/EternoGpuPreview.kt")).readText()
        assertTrue(src.contains("PlaybackClock.frameUs("))
        assertTrue(src.contains("engine.update(levelsFlow.value, s, dt, frameUs)"))
        assertTrue(src.contains("mediaTimeMs = if (frameUs != PlaybackClock.NO_TIME) frameUs / 1000L"))
    }
}
