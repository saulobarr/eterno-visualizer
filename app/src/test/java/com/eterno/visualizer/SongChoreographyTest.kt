package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SongChoreographyTest {
    private fun section(kind: SongSection, fromSec: Int, toSec: Int) =
        SongSectionSpan(kind, fromSec * 1_000_000L, toSec * 1_000_000L)

    private val song = listOf(
        section(SongSection.INTRO, 0, 10),
        section(SongSection.BUILD, 10, 20),
        section(SongSection.DROP, 20, 40),
        section(SongSection.BREAK, 40, 48),
        section(SongSection.OUTRO, 48, 60)
    )

    @Test fun withoutSectionsNothingIsWritten() {
        val settings = VisualizerSettings()
        assertTrue(SongChoreography.keys(emptyList()).isEmpty())
        assertEquals(settings, SongChoreography.apply(settings, emptyList()))
    }

    @Test fun eachSectionHoldsItsLevelUntilTheNextOne() {
        val keys = SongChoreography.keys(song)
        // Two keys per section: the level at the start and the same level at the end.
        assertEquals(10, keys.size)
        val times = keys.map { it.timeMs }
        assertEquals(times.sorted().distinct(), times)
        assertTrue(times.containsAll(listOf(0L, 10_000L, 19_999L, 20_000L, 39_999L, 40_000L)))
        // The middle of a drop keeps the drop's level, it does not slide towards the break.
        val dropLevel = keys.first { it.timeMs == 20_000L }.value
        assertEquals(dropLevel, keys.first { it.timeMs == 39_999L }.value, 1e-4f)
    }

    @Test fun theDropIsTheLoudestAndTheEdgesAreQuiet() {
        val keys = SongChoreography.keys(song)
        assertEquals(SongChoreography.INTRO, keys.first().value, 1e-4f)
        assertEquals(SongChoreography.OUTRO, keys.last().value, 1e-4f)
        val drop = keys.first { it.timeMs == 20_000L }
        assertTrue(drop.value > keys.first { it.timeMs == 10_000L }.value)
        assertTrue(drop.value > keys.first { it.timeMs == 40_000L }.value)
        assertTrue("drop deve ser quase o máximo", drop.value >= 1.9f)
    }

    @Test fun theBuildRisesTowardsTheDrop() {
        val keys = SongChoreography.keys(song)
        val start = keys.first { it.timeMs == 10_000L }
        val ramp = keys.first { it.timeMs == 19_999L }
        assertTrue(ramp.value > start.value)
        assertEquals(SongChoreography.BUILD_TO, ramp.value, 1e-4f)
    }

    @Test fun everyValueStaysInsideTheSliderRange() {
        SongChoreography.keys(song).forEach {
            assertTrue("${it.value} fora de 0..2", it.value in 0f..EffectStack.MAX_LEVEL)
        }
    }

    @Test fun applyingWritesTheFourImpactTracksAndKeepsTheOthers() {
        val settings = VisualizerSettings()
            .copy(automation = mapOf(AnimatableParam.GLOW.id to listOf(ParamKey(0L, .2f))))
        val out = SongChoreography.apply(settings, song)
        SongChoreography.PARAMS.forEach { p ->
            assertEquals(SongChoreography.keys(song), out.automation[p.id])
        }
        assertEquals(listOf(ParamKey(0L, .2f)), out.automation[AnimatableParam.GLOW.id])
    }

    @Test fun theRendererSeesTheChoreographyAtAnyTime() {
        val out = SongChoreography.apply(VisualizerSettings(), song)
        val inDrop = out.atTime(30_000L)
        SongChoreography.PARAMS.forEach { p ->
            assertEquals(SongChoreography.DROP, p.read(inDrop), 1e-3f)
        }
        val inIntro = out.atTime(5_000L)
        assertEquals(SongChoreography.INTRO,
            AnimatableParam.STACK_SHAKE.read(inIntro), 1e-3f)
        // Between two keys the curve is interpolated, never a jump.
        val between = AnimatableParam.STACK_ZOOM.read(out.atTime(45_000L))
        assertTrue(between in SongChoreography.BREAK..SongChoreography.DROP)
    }

    @Test fun applyingTwiceGivesTheSameResult() {
        val once = SongChoreography.apply(VisualizerSettings(), song)
        assertEquals(once, SongChoreography.apply(once, song))
    }

    @Test fun aSingleSectionHoldsOneLevelForTheWholeClip() {
        val keys = SongChoreography.keys(listOf(section(SongSection.GROOVE, 0, 30)))
        assertEquals(2, keys.size)
        assertEquals(listOf(0L, 29_999L), keys.map { it.timeMs })
        keys.forEach { assertEquals(SongChoreography.GROOVE, it.value, 1e-4f) }
    }
}
