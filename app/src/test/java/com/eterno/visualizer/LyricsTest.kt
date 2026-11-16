package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsTest {
    @Test fun parsesLrcWithMultiTagsAndPauses() {
        val l = LyricsParser.parse("[ar:x]\n[00:01.50]Primeira\n[00:04.00][00:20.00]Refrão\n[00:06.2]\n[00:08.000]Fim", 30_000)
        assertEquals(listOf(1500L, 4000L, 8000L, 20000L), l.map { it.startMs })
        assertEquals(6200L, l[1].endMs)          // ends at the pause marker
        assertEquals("Refrão", l[3].text)
        assertEquals(25000L, l[3].endMs)         // last line: +5 s, capped by the song
    }

    @Test fun parsesSrtAndPlainText() {
        val srt = "1\n00:00:01,000 --> 00:00:02,500\nOlá\nmundo\n\n2\n00:00:03,000 --> 00:00:04,000\nTchau\n"
        val s = LyricsParser.parse(srt)
        assertEquals(2, s.size); assertEquals("Olá mundo", s[0].text); assertEquals(2500L, s[0].endMs)
        val plain = LyricsParser.parse("linha um\n\n linha dois ")
        assertEquals(2, plain.size); assertTrue(plain.none { it.timed })
    }

    @Test fun tapToSyncMarksAndChainsEnds() {
        var lines = LyricsParser.parse("a\nb\nc")
        lines = LyricsParser.mark(lines, 0, 1000, 60_000)
        lines = LyricsParser.mark(lines, 1, 3000, 60_000)
        assertEquals(3000L, lines[0].endMs)
        assertEquals(7000L, lines[1].endMs)
        assertEquals(2, LyricsParser.nextToMark(lines))
        assertEquals(1, LyricsParser.nextToMark(LyricsParser.unmark(lines, 1)))
    }

    @Test fun animatorIsDeterministicAndRespectsEnable() {
        val track = LyricsTrack(true, listOf(LyricLine(1000, 3000, "oi")), LyricEffect.KARAOKE)
        val f = LyricsAnimator.frame(track, 2000, 0f, 0f)!!
        assertEquals(.5f, f.reveal, 1e-6f); assertEquals(1f, f.alpha, 1e-6f)
        assertNull(LyricsAnimator.frame(track, 3500, 0f, 0f))
        assertNull(LyricsAnimator.frame(track.copy(enabled = false), 2000, 0f, 0f))
        val back = LyricsTrack.fromJson(track.toJson())
        assertEquals(track, back)
    }

    @Test fun snapsOnlyWhenCloseAndNudges() {
        val grid = LongArray(10) { it * 500_000L }               // beats every 0.5 s
        assertEquals(1000L, LyricsParser.snap(1080, grid))        // near a beat
        assertEquals(1250L, LyricsParser.snap(1230, grid))        // near a half beat
        assertEquals(1180L, LyricsParser.snap(1180, grid, maxMs = 40))  // too far: kept
        assertEquals(1180L, LyricsParser.snap(1180, LongArray(0)))
        val lines = listOf(LyricLine(1000, 2000, "a"), LyricLine(-1, -1, "b"))
        val moved = LyricsParser.nudge(lines, 0, -100)
        assertEquals(900L, moved[0].startMs); assertEquals(1900L, moved[0].endMs)
        assertEquals(lines[1], LyricsParser.nudge(lines, 1, 100)[1])
    }
}
