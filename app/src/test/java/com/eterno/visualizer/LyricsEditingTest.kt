package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class LyricsEditingTest {
    @Test fun trimsEachEdgeAndKeepsSongBounds() {
        val lines = listOf(LyricLine(1000, 2000, "a"))
        assertEquals(LyricLine(1200, 2000, "a"), LyricsParser.trim(lines, 0, 1200, 2000, 5000)[0])
        assertEquals(LyricLine(1000, 1600, "a"), LyricsParser.trim(lines, 0, 1000, 1600, 5000)[0])
        assertEquals(LyricLine(0, 5000, "a"), LyricsParser.trim(lines, 0, -100, 9000, 5000)[0])
        assertEquals(LyricLine(4999, 5000, "a"), LyricsParser.trim(lines, 0, 6000, 2000, 5000)[0])
    }

    @Test fun previousPhraseDoesNotReturnAfterAnOverlap() {
        val lines = listOf(LyricLine(1000, 4000, "a"), LyricLine(2000, 3000, "b"))
        assertEquals(lines[1], LyricsAnimator.active(lines, 2500))
        assertNull(LyricsAnimator.active(lines, 3500))
        assertEquals(lines[1], LyricsAnimator.active(lines.reversed(), 2500))
    }
}
