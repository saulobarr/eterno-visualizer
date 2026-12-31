package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.Ignore("diagnostic") class CoverThumbnailTest {
    private val sec = 1_000_000L

    private fun moment(kicks: List<Pair<Long, Float>>, dropStartMs: Long?, durationUs: Long = 180 * sec,
                       intro: Float = 2f, outro: Float = 2.5f): Long {
        val times = LongArray(100) { it * durationUs / 100 }
        val energy = FloatArray(100) { if (it == 63) 1f else .2f }
        return CoverThumbnailMath.momentUs(times, energy, kicks.map { it.first }.toLongArray(),
            kicks.map { it.second }.toFloatArray(), durationUs, dropStartMs, intro, outro)
    }

    @Test fun picksTheStrongestKickJustAfterTheDrop() {
        // Drop at 60 s (clip starts 1.5 s before it).
        val kicks = listOf(10 * sec to 1f, 60 * sec to .7f, 61 * sec + 500_000L to .95f, 66 * sec to 1f)
        val t = moment(kicks, 58_500L)
        assertEquals(61 * sec + 500_000L + CoverThumbnailMath.AFTER_KICK_US, t)
    }

    @Test fun withoutADropUsesTheMiddleOfTheSong() {
        val kicks = listOf(5 * sec to 1f, 90 * sec to .8f, 170 * sec to 1f)
        assertEquals(90 * sec + CoverThumbnailMath.AFTER_KICK_US, moment(kicks, null))
    }

    @Test fun withoutKicksUsesTheLoudestFrame() {
        val t = moment(emptyList(), null)
        assertEquals(63 * 180 * sec / 100, t)
    }

    @Test fun neverInsideTheIntroOrOutro() {
        val d = 20 * sec
        val t = moment(listOf(19 * sec + 900_000L to 1f), dropStartMs = 17_500L, durationUs = d, intro = 2f, outro = 2.5f)
        assertTrue(t <= d - 3 * sec)
        val early = moment(listOf(500_000L to 1f), dropStartMs = 0L, durationUs = d)
        assertTrue(early >= 2 * sec + 500_000L)
    }

    @Test fun splitTitleBalancesTwoLines() {
        assertEquals(listOf("PHONK"), CoverThumbnailMath.splitTitle("  PHONK "))
        assertEquals(listOf("SLOW MO"), CoverThumbnailMath.splitTitle("SLOW MO"))
        assertEquals(listOf("SLOWED", "REVERB"), CoverThumbnailMath.splitTitle("SLOWED REVERB"))
        assertEquals(listOf("MONTAGEM", "CORAL ETERNO"), CoverThumbnailMath.splitTitle("MONTAGEM CORAL ETERNO"))
        assertEquals(emptyList<String>(), CoverThumbnailMath.splitTitle("   "))
    }

    @Test fun accentKeepsTheHueOfVividPixels() {
        val red = 0xFFC02020.toInt(); val grey = 0xFF808080.toInt()
        val pixels = IntArray(7000) { if (it % 3 == 0) red else grey }
        val a = CoverThumbnailMath.accent(pixels, step = 1)
        val r = a shr 16 and 0xff; val g = a shr 8 and 0xff; val b = a and 0xff
        assertTrue("accent $r $g $b", r > 200 && g < 60 && b < 60)
        // Grey frame: the fallback pink.
        assertEquals(0xFFFF2D6F.toInt(), CoverThumbnailMath.accent(IntArray(100) { grey }, step = 1))
    }

    @Test fun qualityLadderStartsHighAndStaysReadable() {
        val q = CoverThumbnailMath.QUALITIES
        assertTrue(q.first() >= 90 && q.last() >= 70)
        assertTrue((1 until q.size).all { q[it] < q[it - 1] })
        assertEquals(1280, CoverThumbnailMath.WIDTH); assertEquals(720, CoverThumbnailMath.HEIGHT)
    }
}
