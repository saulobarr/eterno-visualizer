package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioOnScreenTextTest {
    @Test fun timerStyles() {
        assertEquals("1:23", StudioOnScreenText.timerLabel(TimerStyle.ELAPSED, 83_400L, 220_000L))
        assertEquals("−2:17", StudioOnScreenText.timerLabel(TimerStyle.REMAINING, 83_400L, 220_000L))
        assertEquals("1:23 / 3:40", StudioOnScreenText.timerLabel(TimerStyle.PROGRESS, 83_400L, 220_000L))
        // Unknown duration falls back to elapsed.
        assertEquals("0:05", StudioOnScreenText.timerLabel(TimerStyle.REMAINING, 5_000L, 0L))
        assertEquals("−0:00", StudioOnScreenText.timerLabel(TimerStyle.REMAINING, 220_000L, 220_000L))
    }

    @Test fun introFadesInHoldsAndLeaves() {
        val d = 180_000L
        assertEquals(0f, StudioOnScreenText.cardState(SongCardMode.INTRO, 0L, d).first, 1e-4f)
        val mid = StudioOnScreenText.cardState(SongCardMode.INTRO, 300L, d)
        assertTrue(mid.first in .3f..1f && mid.second > 0f)
        assertEquals(1f to 0f, StudioOnScreenText.cardState(SongCardMode.INTRO, 2_000L, d))
        assertEquals(0f, StudioOnScreenText.cardState(SongCardMode.INTRO, 6_000L, d).first, 1e-4f)
        assertEquals(0f, StudioOnScreenText.cardState(SongCardMode.INTRO, d - 2_000L, d).first, 1e-4f)
    }

    @Test fun outroComesBackAtTheEnd() {
        val d = 180_000L
        val outroStart = d - StudioOnScreenText.OUTRO_MS
        assertEquals(1f to 0f, StudioOnScreenText.cardState(SongCardMode.INTRO_OUTRO,
            outroStart + 2_000L, d))
        assertEquals(0f, StudioOnScreenText.cardState(SongCardMode.INTRO_OUTRO, 60_000L, d).first, 1e-4f)
    }

    @Test fun alwaysStaysAfterEntering() {
        assertEquals(1f to 0f, StudioOnScreenText.cardState(SongCardMode.ALWAYS, 90_000L, 180_000L))
    }
}
