package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SongStructureTest {
    private val barUs = 2_000_000L   // 120 bpm, 4/4: one bar = 2 s

    /** Builds a synthetic analysis: [bars] bars of 2 s, one intensity value per bar, 50 ms frames. */
    private fun song(vararg sections: Pair<Int, Float>): Pair<LongArray, FloatArray> {
        val times = ArrayList<Long>()
        val values = ArrayList<Float>()
        var bar = 0
        for ((count, level) in sections) {
            repeat(count) {
                var t = 0L
                while (t < barUs) {
                    times.add(bar * barUs + t)
                    values.add(level)
                    t += 50_000L
                }
                bar++
            }
        }
        return times.toLongArray() to values.toFloatArray()
    }

    private fun grid(bars: Int): LongArray =
        LongArray(bars * 4 + 1) { it * (barUs / 4) }

    private fun detect(pair: Pair<LongArray, FloatArray>, bars: Int): List<SongSectionSpan> {
        val (times, values) = pair
        return SongStructure.detect(times, values, LongArray(0), grid(bars), bars * barUs)
    }

    @Test fun withoutAnalysisThereIsNoMap() {
        assertTrue(SongStructure.detect(LongArray(0), FloatArray(0), LongArray(0), LongArray(0), 0L).isEmpty())
        assertTrue(SongStructure.detect(LongArray(0), FloatArray(0), LongArray(0), LongArray(0), 60_000L).isEmpty())
    }

    @Test fun introBuildDropBreakDropOutro() {
        // 8 calm · 12 rising · 10 loud · 6 calm · 6 loud · 3 calm = 45 bars (1:30)
        val song = song(
            8 to .12f,
            4 to .35f, 4 to .55f, 4 to .8f,
            10 to .95f,
            6 to .14f,
            6 to .95f,
            3 to .12f
        )
        val spans = detect(song, 45)
        val kinds = spans.map { it.kind }
        assertEquals(SongSection.INTRO, kinds.first())
        assertEquals(SongSection.OUTRO, kinds.last())
        assertTrue("esperava pelo menos um drop, veio $kinds", SongSection.DROP in kinds)
        assertTrue("esperava uma quebra depois do drop, veio $kinds", SongSection.BREAK in kinds)
        assertTrue("esperava um build antes do drop, veio $kinds", SongSection.BUILD in kinds)
    }

    @Test fun theMapCoversTheWholeSongWithoutHoles() {
        val song = song(8 to .2f, 8 to .9f, 8 to .2f, 8 to .9f, 8 to .15f)
        val spans = detect(song, 40)
        assertEquals(0L, spans.first().startUs)
        assertEquals(40 * barUs, spans.last().endUs)
        spans.zipWithNext().forEach { (a, b) ->
            assertEquals("buraco entre ${a.kind} e ${b.kind}", a.endUs, b.startUs)
            assertTrue("seção vazia em ${a.kind}", a.durationUs > 0L)
        }
    }

    @Test fun adjacentSectionsAreNeverTheSameKind() {
        val song = song(6 to .2f, 6 to .85f, 6 to .3f, 6 to .9f, 6 to .1f, 6 to .75f, 6 to .12f)
        val kinds = detect(song, 42).map { it.kind }
        kinds.zipWithNext().forEach { (a, b) -> assertTrue("repetiu $a", a != b) }
    }

    @Test fun shortSectionsAreFoldedIntoTheNeighbour() {
        // One bar of silence in the middle of a drop must not become a section of its own.
        val song = song(10 to .1f, 10 to .9f, 1 to .05f, 10 to .9f, 5 to .1f)
        val spans = detect(song, 36)
        val shortest = spans.filter { it.kind != SongSection.OUTRO }.minOf { it.durationUs }
        assertTrue("seção curta demais: $shortest", shortest >= SongStructure.MIN_BARS * barUs)
    }

    @Test fun aFlatTrackIsOneSectionAndDoesNotCrash() {
        val song = song(12 to .5f)
        val spans = detect(song, 12)
        assertTrue(spans.isNotEmpty())
        assertTrue(spans.all { it.durationUs > 0L })
    }

    @Test fun aTrackShorterThanABarStillMaps() {
        val times = LongArray(10) { it * 50_000L }
        val values = FloatArray(10) { .6f }
        val spans = SongStructure.detect(times, values, LongArray(0), LongArray(0), 500_000L)
        assertEquals(1, spans.size)
        assertEquals(500_000L, spans.first().endUs)
    }

    @Test fun sameInputGivesTheSameMap() {
        val song = song(10 to .12f, 8 to .9f, 6 to .2f, 8 to .95f, 6 to .1f)
        assertEquals(detect(song, 38), detect(song, 38))
    }

    @Test fun withoutABeatGridTheFallbackStillProducesASpan() {
        val (times, values) = song(30 to .2f)
        val spans = SongStructure.detect(times, values, LongArray(0), LongArray(0), 30 * barUs)
        assertTrue(spans.isNotEmpty())
        assertEquals(30 * barUs, spans.last().endUs)
    }

    @Test fun kicksCountAsEvidenceOfADrop() {
        val (times, values) = song(12 to .45f, 12 to .5f)
        val kicks = LongArray(24) { i -> (12 * barUs) + i * (barUs / 2) }
        val withKicks = SongStructure.detect(times, values, kicks, grid(24), 24 * barUs)
        assertTrue(withKicks.isNotEmpty())
        assertEquals(24 * barUs, withKicks.last().endUs)
    }
}
