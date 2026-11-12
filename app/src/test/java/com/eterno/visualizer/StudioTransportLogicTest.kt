package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Test

class StudioTransportLogicTest {
    @Test fun noAudioHasZeroProgress() {
        assertEquals(0f, StudioTransportLogic.progress(5000L, 0L), 0.00001f)
        assertEquals(0L, StudioTransportLogic.seekMs(0.9f, 0L))
    }

    @Test fun playbackPositionClampsAtBothEnds() {
        assertEquals(0f, StudioTransportLogic.progress(-99L, 3000L), 0.00001f)
        assertEquals(1f, StudioTransportLogic.progress(9999L, 3000L), 0.00001f)
        assertEquals(.25f, StudioTransportLogic.progress(750L, 3000L), 0.00001f)
    }

    @Test fun seekFractionClampsAtBothEnds() {
        assertEquals(0L, StudioTransportLogic.seekMs(-1f, 60000L))
        assertEquals(60000L, StudioTransportLogic.seekMs(1.5f, 60000L))
    }

    @Test fun seekNeverReturnsNegativeOrGreaterThanDuration() {
        assertEquals(15000L, StudioTransportLogic.seekMs(.25f, 60000L))
        assertEquals(0L, StudioTransportLogic.seekMs(Float.NaN, 60000L))
        assertEquals(0L, StudioTransportLogic.seekMs(Float.POSITIVE_INFINITY, 60000L))
    }

    @Test fun elapsedClockUsesMinutesSeconds() {
        assertEquals("00:00", StudioTransportLogic.clock(0L))
        assertEquals("00:09", StudioTransportLogic.clock(9999L))
        assertEquals("01:00", StudioTransportLogic.clock(60000L))
        assertEquals("03:07", StudioTransportLogic.clock(187999L))
    }

    @Test fun unknownOrNegativeTimeIsSafe() {
        assertEquals("00:00", StudioTransportLogic.clock(-99999L))
    }

    @Test fun moreThanOneHourKeepsTotalMinutes() {
        assertEquals("61:05", StudioTransportLogic.clock(3665000L))
    }
}
