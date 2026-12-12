package com.eterno.visualizer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsCinemaTest {
    private val track = LyricsTrack(lines = listOf(
        LyricLine(1000, 2000, "a", role = LyricRole.VERSE),
        LyricLine(3000, 4000, "b", role = LyricRole.CHORUS),
        LyricLine(4200, 5000, "c", role = LyricRole.CHORUS),
        LyricLine(6000, 7000, "d", role = LyricRole.VERSE),
        LyricLine(8000, 9000, "e", role = LyricRole.CHORUS)))

    @Test
    fun chorusRunsMergeConsecutiveLines() {
        assertArrayEquals(longArrayOf(3000L, 5000L, 8000L, 9000L), LyricCinemaMath.chorusSpans(track))
    }

    @Test
    fun chorusBarsSlideInBeforeAndOutAfter() {
        val c = LyricCinema(bars = LyricCinemaBars.CHORUS, barSize = .1f, slideSec = .5f)
        val spans = LyricCinemaMath.chorusSpans(track)
        assertEquals(0f, LyricCinemaMath.barHeight(c, 2400L, spans, 0f), 0f)
        assertEquals(.05f, LyricCinemaMath.barHeight(c, 2750L, spans, 0f), 1e-5f) // halfway in
        assertEquals(.1f, LyricCinemaMath.barHeight(c, 3000L, spans, 0f), 1e-6f) // fully in as the chorus starts
        assertEquals(.1f, LyricCinemaMath.barHeight(c, 5000L, spans, 0f), 1e-6f)
        assertEquals(0f, LyricCinemaMath.barHeight(c, 5600L, spans, 0f), 0f)
        assertEquals(.1f, LyricCinemaMath.barHeight(c, 8500L, spans, 0f), 1e-6f)
    }

    @Test
    fun alwaysAndKickModes() {
        val spans = LongArray(0)
        assertEquals(.12f, LyricCinemaMath.barHeight(LyricCinema(bars = LyricCinemaBars.ALWAYS), 0L, spans, 0f), 1e-6f)
        val k = LyricCinema(bars = LyricCinemaBars.KICK, barSize = .1f)
        assertEquals(.1f * LyricCinemaMath.KICK_REST, LyricCinemaMath.barHeight(k, 0L, spans, 0f), 1e-6f)
        assertEquals(.1f, LyricCinemaMath.barHeight(k, 0L, spans, 1f), 1e-6f)
        assertEquals(0f, LyricCinemaMath.barHeight(LyricCinema(), 0L, spans, 1f), 0f)
    }

    @Test
    fun jsonRoundTripAndSanitize() {
        val c = LyricCinema(LyricCinemaBars.CHORUS, .15f, 0xFF101010.toInt(), 1.2f, .7f, .4f, .1f, .06f, 0xFFAABBCC.toInt(), .3f)
        assertEquals(c, LyricExtras.fromJson(LyricExtras(cinema = c).toJson()).cinema)
        val s = LyricCinema(barSize = 5f, rays = Float.NaN, lightX = -9f, slideSec = 0f, barColor = 0x00FF0000).sanitized()
        assertEquals(LyricCinema.MAX_BAR, s.barSize); assertEquals(0f, s.rays); assertEquals(-.2f, s.lightX)
        assertEquals(.1f, s.slideSec); assertEquals(0xFFFF0000.toInt(), s.barColor)
        assertFalse(LyricCinema().active)
        assertTrue(LyricCinema(flare = .2f).active)
    }

    @Test
    fun phasesStayWrapped() {
        val out = FloatArray(3)
        LyricCinemaMath.phases(3_600_000L * 3, out) // three hours in
        assertTrue(out.all { it >= 0f && it < 6.2832f })
    }
}
