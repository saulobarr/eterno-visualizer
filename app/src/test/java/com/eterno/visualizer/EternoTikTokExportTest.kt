package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class EternoTikTokExportTest {
    private fun track(durationS: Int, dropAtS: Int, dropEndS: Int): Pair<LongArray, FloatArray> {
        val fps = 50
        val n = durationS * fps
        val times = LongArray(n) { it * 1_000_000L / fps }
        val energy = FloatArray(n) {
            val s = it / fps.toFloat()
            if (s >= dropAtS && s < dropEndS) .95f else .25f
        }
        return times to energy
    }

    @Test fun clipStartsJustBeforeTheDrop() {
        val (t, e) = track(180, 62, 100)
        val r = EternoTikTokExport.findDrop(t, e, 180_000L, 15_000L)!!
        assertEquals(15_000L, r.last - r.first)
        assertTrue("start ${r.first}", r.first in 59_500L..61_500L)
    }

    @Test fun shortTrackIsExportedWhole() {
        val (t, e) = track(10, 3, 8)
        assertEquals(0L..10_000L, EternoTikTokExport.findDrop(t, e, 10_000L, 15_000L))
    }

    @Test fun neverPastTheEnd() {
        val (t, e) = track(60, 55, 60)
        val r = EternoTikTokExport.findDrop(t, e, 60_000L, 30_000L)!!
        assertTrue(r.last <= 60_000L)
        assertEquals(30_000L, r.last - r.first)
    }

    private fun shaped(durationS: Int, vararg spans: Triple<Int, Int, Float>): Pair<LongArray, FloatArray> {
        val fps = 50
        val times = LongArray(durationS * fps) { it * 1_000_000L / fps }
        val energy = FloatArray(times.size) { i ->
            val s = i / fps.toFloat()
            spans.lastOrNull { s >= it.first && s < it.second }?.third ?: .3f
        }
        return times to energy
    }

    @Test fun shortDropAfterBusyVerseStillOpensOnTheDrop() {
        // Busy verse (.65) for a minute, then a drop of only 8 s. The loudest
        // 15 s window would start in the verse; the clip must open on the drop.
        val (t, e) = shaped(105, Triple(0, 60, .65f), Triple(62, 70, .95f), Triple(70, 105, .5f))
        val r = EternoTikTokExport.findDrop(t, e, 105_000L, 15_000L)!!
        assertTrue("start ${r.first}", r.first in 60_300L..60_700L)
    }

    @Test fun biggestJumpWinsOverAnEarlierLoudPart() {
        val (t, e) = shaped(120, Triple(20, 40, .8f), Triple(40, 62, .35f), Triple(62, 90, .95f))
        val r = EternoTikTokExport.findDrop(t, e, 120_000L, 15_000L)!!
        assertTrue("start ${r.first}", r.first in 60_300L..60_700L)
    }

    @Test fun dropSnapsToTheKick() {
        val (t, e) = shaped(100, Triple(50, 80, .95f))
        val kicks = longArrayOf(49_000_000L, 50_180_000L, 51_000_000L)
        val r = EternoTikTokExport.findDrop(t, e, 100_000L, 15_000L, kicks)!!
        assertEquals(50_180L - EternoTikTokExport.LEAD_IN_MS, r.first)
    }

    @Test fun flatTrackFallsBackToLoudestWindow() {
        val (t, e) = shaped(100)
        val r = EternoTikTokExport.findDrop(t, e, 100_000L, 15_000L)!!
        assertEquals(15_000L, r.last - r.first)
    }

    @Test fun unknownTrackGivesNull() {
        assertNull(EternoTikTokExport.findDrop(LongArray(0), FloatArray(0), 1000L))
    }

    @Test fun fileNameIsAsciiAndStamped() {
        val now = Calendar.getInstance().apply { set(2026, 10, 14, 21, 30) }.time
        assertEquals("Eterno_PhonkPulse_Coracao_de_Ouro_remix_20261114_2130",
            EternoTikTokExport.autoFileName("Phonk Pulse", "Coração de Ouro (remix).mp3", now))
        assertEquals("Eterno_Feline_DudePlaya_crimson_echo_noise_slowed_20261114_2130",
            EternoTikTokExport.autoFileName("Feline", "DudePlaya crimson_echo!noise (slowed) (1).m4a", now))
        assertEquals("Eterno_Feline_20261114_2130",
            EternoTikTokExport.autoFileName("Feline", "", now))
    }

    @Test fun clipStartsOneBarBeforeTheDropOnTheBeatGrid() {
        val period = 468_750L                       // 128 BPM
        val grid = LongArray(200) { 500_000L + it * period }
        // Raw clip: the drop (snapped to a kick) is on the beat at 39.875 s,
        // lead-in 1.5 s => raw start 38.375 s. Aligned: one bar earlier = 38.0 s.
        val raw = 38_375L..53_375L
        val aligned = EternoTikTokExport.alignToBar(raw, grid, 120_000L, 15_000L)
        assertEquals(38_000L, aligned.first)
        assertEquals(15_000L, aligned.last - aligned.first)
    }

    @Test fun withoutAGridTheClipIsUnchanged() {
        val raw = 38_600L..53_600L
        assertEquals(raw, EternoTikTokExport.alignToBar(raw, LongArray(0), 120_000L, 15_000L))
    }
}
