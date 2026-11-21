package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** L2.2 "Experimentar": which phrase repeats and the loop clock. */
class LyricsTrialTest {
    private val track = LyricsTrack(lines = listOf(
        LyricLine(2_000, 4_000, "one"),
        LyricLine(6_000, 9_000, "two"),
        LyricLine(-1, -1, "untimed"),
    ), animation = LyricAnimation(outMs = 260))

    @Test fun loopsThePhraseOnScreenWithEntranceAndExit() {
        val loop = LyricsTrial.loopFor(track, 7_000)!!
        assertEquals(6_000L - LyricsTrial.LEAD_MS, loop.first)
        assertEquals(9_000L + 260 + LyricsTrial.TAIL_MS, loop.last)
    }

    @Test fun betweenPhrasesUsesTheNextOneThenTheFirst() {
        assertEquals(6_000L - LyricsTrial.LEAD_MS, LyricsTrial.loopFor(track, 5_000)!!.first)
        assertEquals(2_000L - LyricsTrial.LEAD_MS, LyricsTrial.loopFor(track, 20_000)!!.first)
        // Near the start of the song the lead-in never goes negative.
        val early = LyricsTrack(lines = listOf(LyricLine(100, 900, "hi")))
        assertEquals(0L, LyricsTrial.loopFor(early, 0)!!.first)
    }

    @Test fun nothingToTryWithoutTimedLines() {
        assertNull(LyricsTrial.loopFor(LyricsTrack(lines = listOf(LyricLine(-1, -1, "x"))), 0))
        assertNull(LyricsTrial.loopFor(LyricsTrack(), 0))
    }

    @Test fun longPhrasesAreCapped() {
        val long = LyricsTrack(lines = listOf(LyricLine(1_000, 30_000, "very long")))
        val loop = LyricsTrial.loopFor(long, 5_000)!!
        assertEquals(LyricsTrial.MAX_LOOP_MS, loop.last - loop.first)
    }

    @Test fun loopClockWraps() {
        val loop = 1_000L..3_000L
        assertEquals(1_000L, LyricsTrial.timeAt(loop, 0))
        assertEquals(2_500L, LyricsTrial.timeAt(loop, 1_500))
        assertEquals(1_000L, LyricsTrial.timeAt(loop, 2_000))
        assertEquals(1_100L, LyricsTrial.timeAt(loop, 4_100))
        for (t in 0..10_000 step 37) assertTrue(LyricsTrial.timeAt(loop, t.toLong()) in loop)
    }
}
