package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsKeywordsTest {
    private val on = LyricKeyword(enabled = true)

    @Test
    fun longestWordOfTheLine() {
        assertEquals(setOf(2), LyricKeywords.pick("eu vou sobreviver hoje", on.copy(pick = LyricKeywordPick.LONGEST), emptySet()))
        // Ties: the first one. Short lines (nothing over 3 letters): none.
        assertEquals(setOf(0), LyricKeywords.pick("noite fogo calma", on.copy(pick = LyricKeywordPick.LONGEST), emptySet()))
        assertEquals(emptySet<Int>(), LyricKeywords.pick("eu e tu", on.copy(pick = LyricKeywordPick.LONGEST), emptySet()))
    }

    @Test
    fun repeatedWordsAreTheHook() {
        val lines = listOf("Eterno, eterno é o amor", "o amor que fica", "ETERNO pra sempre", "você você você aqui",
            "sempre sempre").mapIndexed { i, t -> LyricLine(i * 1000L, i * 1000L + 900, t) }
        val hook = LyricKeywords.hookWords(lines)
        // "você" is a stop word; "amor" only twice.
        assertEquals(setOf("eterno"), hook.intersect(setOf("eterno", "você", "amor")))
        assertTrue("sempre" in hook)
        assertEquals(setOf(0, 1), LyricKeywords.pick("Eterno, eterno é o amor", on.copy(pick = LyricKeywordPick.REPEATED), hook))
        assertTrue(LyricKeywords.hookWords(lines) === hook) // cached by the line list
    }

    @Test
    fun offOrMarkedPicksNothingExtra() {
        assertEquals(emptySet<Int>(), LyricKeywords.pick("uma frase longa", LyricKeyword(), emptySet()))
        assertEquals(emptySet<Int>(), LyricKeywords.pick("uma frase longa", on, emptySet()))
    }

    @Test
    fun effectsStartWhenSungAndSettle() {
        val out = FloatArray(4)
        val pop = on.copy(fx = LyricKeywordFx.POP, fxAmount = 1f)
        LyricKeywords.motion(pop, -50f, 1f, 0, out); assertEquals(1f, out[0])
        LyricKeywords.motion(pop, 0f, 1f, 0, out); assertEquals(1.4f, out[0], 1e-5f)
        LyricKeywords.motion(pop, 3000f, 1f, 0, out); assertTrue(out[0] < 1.001f)
        LyricKeywords.motion(on.copy(fx = LyricKeywordFx.BOUNCE), 5000f, 1f, 0, out); assertTrue(kotlin.math.abs(out[2]) < 1e-3f)
    }

    @Test
    fun keywordGrowsInTheFrame() {
        val measure = GlyphMeasure { .55f }
        fun maxScale(track: LyricsTrack): Float = LyricsMotion.frame(track, 1500L, 9f / 16f, measure).glyphs.maxOf { it.sx }
        val base = LyricsTrack(enabled = true, lines = listOf(LyricLine(1000, 4000, "eu vou sobreviver")),
            animation = LyricAnimation(move = LyricMove.NONE))
        val kwTrack = base.copy(extras = LyricExtras(keyword = on.copy(pick = LyricKeywordPick.LONGEST, size = 1.5f, fx = LyricKeywordFx.NONE)))
        assertEquals(1f, maxScale(base), 1e-4f)
        assertEquals(1.5f, maxScale(kwTrack), 1e-4f)
    }

    @Test
    fun keywordSurvivesSaving() {
        val kw = LyricKeyword(true, LyricKeywordPick.REPEATED, 1.6f, 0xFF00FFAA.toInt(), .9f, LyricKeywordFx.WAVE, .5f)
        val ex = LyricExtras(keyword = kw)
        assertEquals(ex, LyricExtras.fromJson(JSONObject(ex.toJson().toString())))
        assertEquals(LyricKeyword(), LyricExtras.fromJson(JSONObject("{}")).keyword)
    }
}
