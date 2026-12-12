package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsTransitionsTest {
    private val track = LyricsTrack(lines = listOf(
        LyricLine(1000, 2000, "a", role = LyricRole.VERSE),
        LyricLine(2100, 3000, "b", role = LyricRole.VERSE),
        LyricLine(6000, 7000, "c", role = LyricRole.CHORUS),
        LyricLine(7100, 8000, "d", role = LyricRole.CHORUS),
        LyricLine(-1, -1, "sem tempo")))
    private val out = FloatArray(LyricTransitionMath.SIZE)

    @Test
    fun cuesFollowTheChosenMoment() {
        fun cues(c: LyricTransitionCue) = LyricTransitionMath.cues(track, LyricTransition(LyricTransitionStyle.FLASH, c, gapSec = 2f))
        assertArrayEquals(longArrayOf(6000L), cues(LyricTransitionCue.PARTS))
        assertArrayEquals(longArrayOf(6000L), cues(LyricTransitionCue.PAUSES))
        assertArrayEquals(longArrayOf(2100L, 6000L, 7100L), cues(LyricTransitionCue.LINES))
    }

    @Test
    fun peaksAtTheLineAndFadesAround() {
        val tr = LyricTransition(LyricTransitionStyle.ZOOM_BLUR, seconds = 1f)
        val cues = longArrayOf(6000L)
        LyricTransitionMath.evaluate(tr, cues, 6000L, out)
        assertEquals(3f, out[LyricTransitionMath.STYLE]); assertEquals(1f, out[LyricTransitionMath.AMOUNT], 1e-6f)
        LyricTransitionMath.evaluate(tr, cues, 5750L, out)
        assertEquals(.5f, out[LyricTransitionMath.AMOUNT], 1e-6f); assertEquals(-.5f, out[LyricTransitionMath.PHASE], 1e-6f)
        LyricTransitionMath.evaluate(tr, cues, 5400L, out)
        assertEquals(0f, out[LyricTransitionMath.AMOUNT]); assertEquals(0f, out[LyricTransitionMath.STYLE])
    }

    @Test
    fun mixCyclesRealStyles() {
        val tr = LyricTransition(LyricTransitionStyle.MIX)
        val seen = (0 until 12).map { LyricTransitionMath.styleAt(tr, it) }.toSet()
        assertEquals(LyricTransitionStyle.values().count { it.shader > 0f }, seen.size)
        assertTrue(seen.none { it == LyricTransitionStyle.NONE || it == LyricTransitionStyle.MIX })
    }

    @Test
    fun noneDoesNothing() {
        LyricTransitionMath.evaluate(LyricTransition(), longArrayOf(6000L), 6000L, out)
        assertArrayEquals(FloatArray(LyricTransitionMath.SIZE), out, 0f)
        assertTrue(!LyricTransition(LyricTransitionStyle.FLASH, amount = 0f).active)
    }

    @Test
    fun shaderValuesStayFixed() {
        // The CAMERA_FS branches read these numbers.
        assertEquals(listOf(0f, 1f, 2f, 3f, 4f, 5f, 6f, 0f), LyricTransitionStyle.values().map { it.shader })
    }

    @Test
    fun transitionSurvivesSaving() {
        val ex = LyricExtras(transition = LyricTransition(LyricTransitionStyle.GLITCH, LyricTransitionCue.LINES, .9f, .7f, 3f))
        assertEquals(ex, LyricExtras.fromJson(JSONObject(ex.toJson().toString())))
        assertEquals(LyricTransition(), LyricExtras.fromJson(JSONObject("{}")).transition)
        assertEquals(LyricTransition.MAX_SEC, LyricTransition(seconds = 99f).sanitized().seconds)
    }

    /** Close lines: windows meet halfway, so the envelope never jumps from one frame to the next. */
    @Test
    fun closeCuesNeverCutEachOther() {
        val tr = LyricTransition(LyricTransitionStyle.FLASH, seconds = 1.5f)
        val cues = longArrayOf(5000L, 6000L, 7000L, 9500L)
        var prev = 0f
        var t = 3500L
        while (t < 11_500L) {
            LyricTransitionMath.evaluate(tr, cues, t, out)
            val a = out[LyricTransitionMath.AMOUNT]
            assertTrue("t=$t jump ${a - prev}", kotlin.math.abs(a - prev) < .02f)
            prev = a; t += 5L
        }
        LyricTransitionMath.evaluate(tr, cues, 6000L, out)
        assertEquals(1f, out[LyricTransitionMath.AMOUNT], 1e-6f)
    }

    /** Glitch pattern changes stay under ~12 Hz whatever the window. */
    @Test
    fun glitchStepsStaySlow() {
        for (sec in listOf(.2f, .6f, 1.5f)) {
            LyricTransitionMath.evaluate(LyricTransition(LyricTransitionStyle.GLITCH, seconds = sec), longArrayOf(5000L), 5000L, out)
            val steps = (out[LyricTransitionMath.SEED] / 8f).toInt()
            assertTrue("$sec s: $steps", steps in 2..8 && steps / sec <= 12f)
        }
    }
}
