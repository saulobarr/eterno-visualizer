package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

/** L2.3: lyrics export (LRC, Enhanced LRC, SRT, ASS) and the per-song cache. */
class LyricsExportTest {
    private val track = LyricsTrack(lines = listOf(
        LyricLine(1_230, 3_400, "Those years are over"),
        LyricLine(3_400, 6_000, "I don't look back", words = listOf(3_400L, 3_900L, 4_500L, 5_100L)),
        LyricLine(-1, -1, "not timed"),
        LyricLine(9_000, 11_500, "after a break"),
    ))

    @Test fun timeFormats() {
        assertEquals("00:01.23", LyricsExport.lrcTime(1_230))
        assertEquals("01:05.50", LyricsExport.lrcTime(65_500))
        assertEquals("00:00:01,230", LyricsExport.srtTime(1_230))
        assertEquals("01:02:03,004", LyricsExport.srtTime(3_723_004))
        assertEquals("0:00:01.23", LyricsExport.assTime(1_230))
        assertEquals("&H00FFFFFF", LyricsExport.assColor(0xFFFFFFFF.toInt()))
        assertEquals("&H00563412", LyricsExport.assColor(0xFF123456.toInt()))   // BGR order
        assertEquals("&H80000000", LyricsExport.assColor(0xFF000000.toInt(), .5f))
    }

    @Test fun lrcRoundTrip() {
        val text = LyricsExport.export(track, LyricsExport.Format.LRC, "song.mp3")
        assertTrue(text.startsWith("[ti:song]"))
        val back = LyricsParser.parse(text, 20_000)
        assertEquals(listOf("Those years are over", "I don't look back", "after a break"), back.map { it.text })
        assertEquals(listOf(1_230L, 3_400L, 9_000L), back.map { it.startMs })
        // The empty closing stamp keeps the end before a gap (no line held through the break).
        assertEquals(6_000L, back[1].endMs)
        assertTrue(!text.contains("not timed"))
    }

    @Test fun enhancedLrcKeepsWordTimes() {
        val text = LyricsExport.export(track, LyricsExport.Format.ELRC)
        assertTrue(text.contains("<00:03.90>don't"))
        val back = LyricsParser.parse(text, 20_000)
        assertEquals(listOf(3_400L, 3_900L, 4_500L, 5_100L), back[1].words)
        assertEquals("I don't look back", back[1].text)
        // Lines without word times get estimated words (still a valid Enhanced LRC).
        assertEquals(4, back[0].words!!.size)
    }

    @Test fun srtRoundTrip() {
        val text = LyricsExport.export(track, LyricsExport.Format.SRT)
        assertTrue(text.startsWith("1\n00:00:01,230 --> 00:00:03,400\nThose years are over\n"))
        val back = LyricsParser.parse(text)
        assertEquals(3, back.size)
        assertEquals(listOf(1_230L to 3_400L, 3_400L to 6_000L, 9_000L to 11_500L), back.map { it.startMs to it.endMs })
    }

    @Test fun assHasStyleAndKaraoke() {
        val styled = track.copy(style = LyricTextStyle(fill = 0xFFFF0000.toInt(), strokeWidth = .08f, y = .8f, uppercase = true))
        val text = LyricsExport.export(styled, LyricsExport.Format.ASS, "song.mp3")
        assertTrue(text.contains("PlayResX: 1080") && text.contains("PlayResY: 1920"))
        val style = text.lines().first { it.startsWith("Style: Eterno,") }
        assertTrue(style, style.contains(",&H000000FF,"))           // red in ASS BGR
        assertTrue(style.split(',')[18].trim() == "2")              // bottom centre
        val dialogues = text.lines().filter { it.startsWith("Dialogue:") }
        assertEquals(3, dialogues.size)
        assertTrue(dialogues[0].startsWith("Dialogue: 0,0:00:01.23,0:00:03.40,Eterno,"))
        assertTrue(dialogues[1], dialogues[1].contains("{\\k50}I {\\k60}DON'T"))
        assertTrue("tags stay lower-case", !dialogues[1].contains("\\K"))
        assertTrue(dialogues[0].endsWith("THOSE YEARS ARE OVER"))
    }

    @Test fun fileNames() {
        assertEquals("Crimson Echo (slowed).lrc", LyricsExport.fileName("Crimson Echo (slowed).mp3", LyricsExport.Format.LRC))
        assertEquals("a b.srt", LyricsExport.fileName("a/b.m4a", LyricsExport.Format.SRT))
        assertEquals("letra.ass", LyricsExport.fileName("", LyricsExport.Format.ASS))
    }

    @Test fun songKeyIsStableAcrossAccentsCaseAndExtension() {
        val a = LyricsSongCache.key("Ainsi Bas (Slowed).mp3", 105_400)
        assertEquals(a, LyricsSongCache.key("ainsi bas (slowed).m4a", 105_200))
        assertEquals("ca_va_105", LyricsSongCache.key("Ça Va!.mp3", 105_000))
        assertNotEquals(a, LyricsSongCache.key("Ainsi Bas (Slowed).mp3", 120_000))   // other length = other song
        assertNull(LyricsSongCache.key("", 100_000))
        assertNull(LyricsSongCache.key("song.mp3", 0))
    }

    @Test fun cacheRoundTripOnDisk() {
        val dir = Files.createTempDirectory("lyricscache").toFile()
        try {
            val key = LyricsSongCache.key("song.mp3", 60_000)!!
            LyricsSongCache.save(dir, key, track.lines)
            val back = LyricsSongCache.load(dir, key)
            assertEquals(track.lines.map { it.text }, back.map { it.text })
            assertEquals(track.lines[1].words, back[1].words)
            // Nothing timed: nothing saved; unknown key: empty.
            LyricsSongCache.save(dir, "other", listOf(LyricLine(-1, -1, "x")))
            assertTrue(LyricsSongCache.load(dir, "other").isEmpty())
            assertTrue(LyricsSongCache.decode("not json").isEmpty())
        } finally { dir.deleteRecursively() }
    }
}
