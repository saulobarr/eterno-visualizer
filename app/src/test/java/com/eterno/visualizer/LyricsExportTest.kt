package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

/** L2.3: ASS export (LRC/SRT live in LyricsWriter) and the per-song lyrics cache. */
class LyricsExportTest {
    private val track = LyricsTrack(lines = listOf(
        LyricLine(1_230, 3_400, "Those years are *over*"),
        LyricLine(3_400, 6_000, "I don't look back", words = listOf(3_400L, 3_900L, 4_500L, 5_100L)),
        LyricLine(-1, -1, "not timed"),
        LyricLine(9_000, 11_500, "after a break"),
    ))

    @Test fun assTimesAndColours() {
        assertEquals("0:00:01.23", LyricsExport.assTime(1_230))
        assertEquals("1:02:03.00", LyricsExport.assTime(3_723_004))
        assertEquals("&H00FFFFFF", LyricsExport.assColor(0xFFFFFFFF.toInt()))
        assertEquals("&H00563412", LyricsExport.assColor(0xFF123456.toInt()))   // BGR order
        assertEquals("&H80000000", LyricsExport.assColor(0xFF000000.toInt(), .5f))
    }

    @Test fun assThroughTheWriterHasStyleAndKaraoke() {
        val styled = track.copy(style = LyricTextStyle(fill = 0xFFFF0000.toInt(), strokeWidth = .08f, y = .8f, uppercase = true))
        val text = LyricsWriter.write(styled, LyricFormat.ASS)
        assertTrue(text.contains("PlayResX: 1080") && text.contains("PlayResY: 1920"))
        val style = text.lines().first { it.startsWith("Style: Eterno,") }
        assertTrue(style, style.contains(",&H000000FF,"))            // red in ASS BGR
        assertEquals("2", style.split(',')[18].trim())                // bottom centre
        val dialogues = text.lines().filter { it.startsWith("Dialogue:") }
        assertEquals(3, dialogues.size)                               // untimed line skipped
        assertTrue(dialogues[0].startsWith("Dialogue: 0,0:00:01.23,0:00:03.40,Eterno,"))
        assertTrue(dialogues[1], dialogues[1].contains("{\\k50}I {\\k60}DON'T"))
        assertTrue("tags stay lower-case", !dialogues[1].contains("\\K"))
        // Emphasis asterisks are ours, not lyrics (same rule as LRC/SRT).
        assertTrue(dialogues[0], dialogues[0].endsWith("THOSE YEARS ARE OVER"))
        assertEquals("ass", LyricFormat.ASS.extension)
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
            LyricsSongCache.save(dir, "other", listOf(LyricLine(-1, -1, "x")))
            assertTrue(LyricsSongCache.load(dir, "other").isEmpty())
            assertTrue(LyricsSongCache.decode("not json").isEmpty())
        } finally { dir.deleteRecursively() }
    }
}
