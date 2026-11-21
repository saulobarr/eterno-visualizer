package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** L2.4: per-word colour and size. */
class WordLookTest {
    private val red = 0xFFFF0000.toInt()
    private val still = LyricAnimation(move = LyricMove.NONE, outMove = LyricMove.NONE, loop = LyricLoop.NONE, inMs = 0, outMs = 0)
    private val measure = GlyphMeasure { .5f }

    private fun frame(line: LyricLine) =
        LyricsMotion.frame(LyricsTrack(lines = listOf(line), animation = still, emphasis = false, adlibs = false), 1_500, 9f / 16f, measure)

    @Test fun wordColourAndSizeReachTheGlyphs() {
        val plain = frame(LyricLine(1_000, 3_000, "one two three"))
        val styled = frame(LyricLine(1_000, 3_000, "one two three", looks = mapOf(1 to WordLook(red, 1.5f))))
        assertEquals(11, styled.glyphs.size)
        // "two" = glyphs 3..5: full red, 1.5× bigger; the others untouched.
        for (g in styled.glyphs.subList(3, 6)) { assertEquals(red, g.tint); }
        for (g in styled.glyphs.subList(0, 3) + styled.glyphs.subList(6, 11)) assertEquals(0, g.tint)
        assertEquals(plain.glyphs[4].sx * 1.5f, styled.glyphs[4].sx, 1e-4f)
        assertEquals(plain.glyphs[0].sx, styled.glyphs[0].sx, 1e-4f)
        // The bigger word takes more room: the line is wider.
        val wPlain = plain.glyphs.last().x - plain.glyphs.first().x
        val wStyled = styled.glyphs.last().x - styled.glyphs.first().x
        assertTrue(wStyled > wPlain)
    }

    @Test fun jsonRoundTripAndOldProjects() {
        val t = LyricsTrack(lines = listOf(LyricLine(0, 1_000, "a b c", looks = mapOf(2 to WordLook(red, 1.25f)))))
        val back = LyricsTrack.fromJson(t.toJson())
        assertEquals(mapOf(2 to WordLook(red, 1.25f)), back.lines[0].looks)
        // A line saved before 0.9.14 (no 7th field) has no looks.
        val old = org.json.JSONObject(t.toJson().toString())
        old.getJSONArray("lines").getJSONArray(0).remove(6)
        assertNull(LyricsTrack.fromJson(old).lines[0].looks)
        // Defaults are never stored; sizes are clamped.
        assertNull(WordLook.fromJson(WordLook.toJson(mapOf(0 to WordLook()))))
        assertEquals(2f, WordLook(0, 9f).sanitized().size, 0f)
    }

    @Test fun setAndClearAWordLook() {
        val lines = listOf(LyricLine(0, 1_000, "a b c"))
        val set = LyricsTimeline.setWordLook(lines, 0, 1, WordLook(red))
        assertEquals(WordLook(red), set[0].looks!![1])
        assertNull(LyricsTimeline.setWordLook(set, 0, 1, WordLook())[0].looks)
        assertEquals(lines, LyricsTimeline.setWordLook(lines, 0, 9, WordLook(red)))    // no such word
    }

    @Test fun splitKeepsEachWordsLook() {
        val l = listOf(LyricLine(0, 3_000, "a b c d", words = listOf(0L, 700L, 1_400L, 2_100L),
            looks = mapOf(0 to WordLook(red), 3 to WordLook(size = 1.5f))))
        val s = LyricsTimeline.split(l, 0, 1_400)
        assertEquals("a b", s[0].text); assertEquals("c d", s[1].text)
        assertEquals(mapOf(0 to WordLook(red)), s[0].looks)
        assertEquals(mapOf(1 to WordLook(size = 1.5f)), s[1].looks)
    }

    @Test fun splitLongKeepsEachWordsLook() {
        val l = listOf(LyricLine(0, 4_000, "every single night I hear the sound again",
            looks = mapOf(1 to WordLook(red), 6 to WordLook(size = 1.5f))))
        val out = LyricsTools.splitLong(l, maxChars = 20)
        assertEquals(2, out.size)
        val n = out[0].wordCount
        assertEquals(WordLook(red), out[0].looks!![1])
        // "the" (word 6 overall) is word 6 - n of the second half.
        assertEquals(WordLook(size = 1.5f), out[1].looks!![6 - n])
        assertEquals(1, out[1].looks!!.size)
    }

    @Test fun wordUnderTheCursor() {
        val l = LyricLine(0, 3_000, "a b c", words = listOf(0L, 1_000L, 2_000L))
        assertEquals(0, LyricsTimeline.wordAt(l, 500))
        assertEquals(1, LyricsTimeline.wordAt(l, 1_000))
        assertEquals(2, LyricsTimeline.wordAt(l, 2_900))
        assertEquals(-1, LyricsTimeline.wordAt(l, 5_000))
    }
}
