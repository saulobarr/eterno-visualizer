package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsTranslationTest {
    private val measure = GlyphMeasure { if (it == ' ') 0.3f else 0.6f }

    private fun track(on: Boolean, above: Boolean = false) = LyricsTrack(
        enabled = true,
        lines = listOf(LyricLine(0, 3000, "I need you", translation = "Preciso de você"),
            LyricLine(3000, 6000, "no translation here")),
        translation = LyricTranslation(enabled = on, above = above))

    @Test fun translationIsASecondBlockUnderThePhraseOnlyWhenOn() {
        val off = LyricsMotion.frame(track(false), 1500L, 16f / 9f, measure)
        val on = LyricsMotion.frame(track(true), 1500L, 16f / 9f, measure)
        val extra = "Preciso de você".count { it != ' ' }
        assertEquals(off.glyphs.size + extra, on.glyphs.size)
        val main = on.glyphs.take(off.glyphs.size)
        val tr = on.glyphs.drop(off.glyphs.size)
        assertTrue(tr.minOf { it.y } > main.maxOf { it.y })         // under the phrase
        assertTrue(tr.all { it.em < main.first().em })               // smaller
        assertTrue(tr.all { (it.tint ushr 24) == 0xFF })             // its own colour
        val up = LyricsMotion.frame(track(true, above = true), 1500L, 16f / 9f, measure)
        assertTrue(up.glyphs.drop(off.glyphs.size).maxOf { it.y } < main.minOf { it.y })
        // A line without a translation adds nothing.
        assertEquals(LyricsMotion.frame(track(false), 4500L, 16f / 9f, measure).glyphs.size,
            LyricsMotion.frame(track(true), 4500L, 16f / 9f, measure).glyphs.size)
    }

    @Test fun translationFadesWithThePhraseFromMediaTime() {
        val t = track(true)
        val n = LyricsMotion.frame(track(false), 2000L, 16f / 9f, measure).glyphs.size
        val early = LyricsMotion.frame(t, 60L, 16f / 9f, measure).glyphs.drop(n)
        val full = LyricsMotion.frame(t, 2000L, 16f / 9f, measure).glyphs.drop(n)
        assertTrue(full.first().alpha > (early.firstOrNull()?.alpha ?: 0f))
        // Pure: the same instant gives the same glyphs (preview = MP4).
        val a = LyricsMotion.frame(t, 1234L, 16f / 9f, measure).glyphs
        val b = LyricsMotion.frame(t, 1234L, 16f / 9f, measure).glyphs
        assertEquals(a.map { Triple(it.x, it.y, it.alpha) }, b.map { Triple(it.x, it.y, it.alpha) })
    }

    @Test fun lrcLinesWithTheSameTimeBecomeTheTranslationAndComeBack() {
        val lrc = "[00:01.00]I need you\n[00:01.00]Preciso de você\n[00:04.00]Stay\n[00:07.00]Go"
        val lines = LyricsParser.parse(lrc, 10_000L)
        assertEquals(3, lines.size)
        assertEquals("I need you", lines[0].text)
        assertEquals("Preciso de você", lines[0].translation)
        assertEquals(4000L, lines[0].endMs)                         // ends at the next phrase, not the translation
        assertNull(lines[1].translation)
        val back = LyricsParser.parse(LyricsWriter.toLrc(LyricsTrack(enabled = true, lines = lines)), 10_000L)
        assertEquals(lines.map { it.text to it.translation }, back.map { it.text to it.translation })
    }

    @Test fun extraOrBlankSameTimeLinesNeverSqueezeThePhrase() {
        // Original, romanisation, translation at the same time: the third line is dropped.
        val three = LyricsParser.parse("[00:01.00]君が好き\n[00:01.00]kimi ga suki\n[00:01.00]Gosto de você\n[00:05.00]next", 9_000L)
        assertEquals(2, three.size)
        assertEquals("kimi ga suki", three[0].translation)
        assertEquals(5000L, three[0].endMs)
        // A blank line first at that time does not eat the phrase.
        val blank = LyricsParser.parse("[00:10.00]\n[00:10.00]Hi\n[00:10.00]Oi\n[00:14.00]Go", 20_000L)
        assertEquals("Hi", blank[0].text)
        assertEquals("Oi", blank[0].translation)
        assertEquals(14_000L, blank[0].endMs)
    }

    @Test fun lrcTimesRoundWithoutLosingASecondSoPhrasesNeverMerge() {
        val lines = listOf(LyricLine(12_996, 14_000, "one"), LyricLine(14_000, 16_000, "two"))
        val lrc = LyricsWriter.toLrc(LyricsTrack(enabled = true, lines = lines))
        assertTrue(lrc.contains("[00:13.00]one"))
        assertEquals(listOf("one", "two"), LyricsParser.parse(lrc, 20_000L).map { it.text })
    }

    @Test fun splittingALongPhraseKeepsItsTranslationOnce() {
        val l = LyricLine(0, 4000, "this phrase is clearly much longer than the limit", translation = "tradução")
        val out = LyricsTools.splitLong(listOf(l))
        assertEquals(2, out.size)
        assertEquals(listOf("tradução", null), out.map { it.translation })
    }

    @Test fun pastedTranslationLinesUpWithThePhrasesSkippingBlankLines() {
        val lines = listOf(LyricLine(0, 1, "a"), LyricLine(1, 2, "b"), LyricLine(2, 3, "c", translation = "keep"))
        val out = LyricTranslation.paste(lines, "um\n\n  dois  \n")
        assertEquals(listOf("um", "dois", "keep"), out.map { it.translation })
    }

    @Test fun translationSurvivesSaveAndOpenAndOldProjectsHaveItOff() {
        val t = track(true).copy(translation = LyricTranslation(true, .7f, .5f, 0xFF112233.toInt(), .8f, true))
        val back = LyricsTrack.fromJson(t.toJson())
        assertEquals(t.translation, back.translation)
        assertEquals("Preciso de você", back.lines[0].translation)
        assertNull(back.lines[1].translation)
        val old = JSONObject(t.toJson().toString()).apply { remove("tr") }
        assertFalse(LyricsTrack.fromJson(old).translation.enabled)
        val bad = t.copy(lines = listOf(LyricLine(0, 1, "x", translation = "  \n "),
            LyricLine(1, 2, "y", translation = "a\nb")),
            translation = LyricTranslation(true, 9f, -1f, 0x00FFFFFF, 7f)).sanitized()
        assertNull(bad.lines[0].translation)
        assertEquals("a b", bad.lines[1].translation)
        assertEquals(1f, bad.translation.size, 0f)
        assertEquals(.1f, bad.translation.opacity, 0f)
        assertEquals(1.5f, bad.translation.gap, 0f)
        assertEquals(0xFF, bad.translation.color ushr 24)
    }
}
