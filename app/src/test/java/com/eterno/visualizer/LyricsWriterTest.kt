package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

/**
 * Item 515: the Lyrics Studio can hand its timing back to the world (LRC and SRT).
 * These tests pin the file format, so a player keeps reading what we export.
 */
class LyricsWriterTest {

    private fun track(vararg lines: LyricLine) = LyricsTrack(enabled = true, lines = lines.toList())

    @Test fun lrcUsesCentisecondsAndSkipsUntimedLines() {
        val out = LyricsWriter.toLrc(track(
            LyricLine(5000, 8000, "primeira linha"),
            LyricLine(-1, -1, "ainda sem tempo"),
            LyricLine(66_000, 69_000, "segunda"),
        ))
        assertEquals("[00:05.00]primeira linha\n[01:06.00]segunda\n", out)
    }

    @Test fun lrcWritesEnhancedWordTagsWhenTheWordsWereSynced() {
        val out = LyricsWriter.toLrc(track(
            LyricLine(5000, 8000, "oi mundo", words = listOf(5000, 5400)),
        ))
        assertEquals("[00:05.00]<00:05.00>oi <00:05.40>mundo\n", out)
    }

    @Test fun lrcIgnoresWordTimesThatNoLongerMatchTheText() {
        // The text was edited after the words were marked: the stale list must not split it.
        val out = LyricsWriter.toLrc(track(
            LyricLine(5000, 8000, "oi mundo novo", words = listOf(5000, 5400)),
        ))
        assertEquals("[00:05.00]oi mundo novo\n", out)
    }

    @Test fun srtIndexesBlocksAndWritesHours() {
        val out = LyricsWriter.toSrt(track(
            LyricLine(3_723_004, 3_726_004, "primeira"),
            LyricLine(4_000_000, 4_003_000, "segunda"),
        ))
        assertEquals(
            "1\n01:02:03,004 --> 01:02:06,004\nprimeira\n\n" +
                "2\n01:06:40,000 --> 01:06:43,000\nsegunda\n\n",
            out,
        )
    }

    @Test fun linesComeOutInTimeOrderAndEmphasisLeavesTheText() {
        val out = LyricsWriter.toSrt(track(
            LyricLine(20_000, 23_000, "*forte* demais"),
            LyricLine(2_000, 5_000, "primeira"),
        ))
        val first = out.substringAfter("\n").substringBefore(" -->")
        assertEquals("00:00:02,000", first)
        assertTrue(out.contains("forte demais"))
        assertFalse(out.contains("*"))
        assertTrue(out.indexOf("primeira") < out.indexOf("forte"))
    }

    @Test fun veryShortLinesKeepTheirRealTimes() {
        val out = LyricsWriter.toSrt(track(LyricLine(1000, 1040, "agora")))
        assertEquals("1\n00:00:01,000 --> 00:00:01,040\nagora\n\n", out)
        // A line with no duration is not timed at all: nothing to export.
        assertEquals("", LyricsWriter.toSrt(track(LyricLine(1000, 1000, "agora"))))
    }

    @Test fun exportRoundTripsThroughTheImporter() {
        val source = track(
            LyricLine(5000, 8000, "primeira linha"),
            LyricLine(12_000, 15_000, "segunda linha"),
        )
        val back = LyricsParser.parse(LyricsWriter.toLrc(source), 20_000)
        assertEquals(listOf("primeira linha", "segunda linha"), back.map { it.text })
        assertEquals(listOf(5000L, 12_000L), back.map { it.startMs })

        val srtBack = LyricsParser.parse(LyricsWriter.toSrt(source), 20_000)
        assertEquals(listOf("primeira linha", "segunda linha"), srtBack.map { it.text })
        assertEquals(listOf(5000L, 12_000L), srtBack.map { it.startMs })
    }

    @Test fun emptyTrackWritesNothing() {
        assertEquals("", LyricsWriter.toLrc(LyricsTrack()))
        assertEquals("", LyricsWriter.toSrt(LyricsTrack()))
    }
}
