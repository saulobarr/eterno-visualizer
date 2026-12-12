package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsExtrasTest {
    private val lines = listOf(
        LyricLine(3_000, 5_000, "um"),
        LyricLine(5_200, 7_000, "dois"),
        LyricLine(20_000, 22_000, "três"),   // 13 s of silence before it
        LyricLine(24_000, 26_000, "quatro"), // 2 s gap: no countdown
        LyricLine(-1, -1, "sem tempo"))

    @Test
    fun offHasNoCues() {
        assertEquals(0, LyricCountdownCues.cues(lines, LyricExtras()).size)
    }

    @Test
    fun firstCountsOnlyBeforeTheFirstLine() {
        assertArrayEquals(longArrayOf(3_000_000L), LyricCountdownCues.cues(lines, LyricExtras(countdown = LyricCountdown.FIRST)))
    }

    @Test
    fun gapsCountAfterLongSilences() {
        val ex = LyricExtras(countdown = LyricCountdown.GAPS, countGapSec = 8f)
        assertArrayEquals(longArrayOf(3_000_000L, 20_000_000L), LyricCountdownCues.cues(lines, ex))
        // A longer gap setting drops the second cue.
        assertArrayEquals(longArrayOf(3_000_000L), LyricCountdownCues.cues(lines, ex.copy(countGapSec = 20f)))
    }

    @Test
    fun aLineAtTheVeryStartGetsNoCountdown() {
        val early = listOf(LyricLine(400, 2_000, "já"))
        assertEquals(0, LyricCountdownCues.cues(early, LyricExtras(countdown = LyricCountdown.FIRST)).size)
    }

    @Test
    fun countdownLandsOnTheBeatsBeforeTheLine() {
        val out = FloatArray(CoverHook.STATE_SIZE)
        val grid = LongArray(10) { it * 500_000L } // 120 BPM
        val cues = longArrayOf(3_000_000L)
        CoverHook.evaluate(LyricCountdownCues.FX, 1_600_000L, 0L, 0L, cues, grid, 120f, out)
        assertEquals(3f, out[CoverHook.DIGIT])
        CoverHook.evaluate(LyricCountdownCues.FX, 2_700_000L, 0L, 0L, cues, grid, 120f, out)
        assertEquals(1f, out[CoverHook.DIGIT])
        CoverHook.evaluate(LyricCountdownCues.FX, 3_100_000L, 0L, 0L, cues, grid, 120f, out)
        assertEquals(0f, out[CoverHook.DIGIT])
        // Countdown only: no black, flash or zoom from the hook.
        assertEquals(0f, out[CoverHook.BLACK]); assertEquals(1f, out[CoverHook.ZOOM])
    }

    @Test
    fun extrasSurviveSavingAndOldProjectsLoad() {
        val ex = LyricExtras(LyricCountdown.GAPS, 0xFF00FF88.toInt(), 12f)
        assertEquals(ex, LyricExtras.fromJson(JSONObject(ex.toJson().toString())))
        val track = LyricsTrack(enabled = true, lines = lines.take(2), extras = ex)
        assertEquals(ex, LyricsTrack.fromJson(JSONObject(track.toJson().toString())).extras)
        val old = JSONObject(track.toJson().toString()).apply { remove("x") }
        assertEquals(LyricExtras(), LyricsTrack.fromJson(old).extras)
        assertEquals(LyricExtras.MAX_GAP, LyricExtras(countGapSec = 999f).sanitized().countGapSec)
    }

    @Test
    fun fadeCoversTheSceneExtras() {
        val src = java.io.File("src/main/java/com/eterno/visualizer/EternoGpuPreview.kt").takeIf { it.exists() }
            ?: java.io.File("app/src/main/java/com/eterno/visualizer/EternoGpuPreview.kt")
        val body = src.readText().substringAfter("drawLyricsExtras(s, width, height)").take(200)
        assertTrue(body.contains("lyricsRenderer.drawFadeOver("))
    }
}
