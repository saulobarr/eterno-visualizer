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

    @Test fun unknownTrackGivesNull() {
        assertNull(EternoTikTokExport.findDrop(LongArray(0), FloatArray(0), 1000L))
    }

    @Test fun fileNameIsAsciiAndStamped() {
        val now = Calendar.getInstance().apply { set(2026, 10, 14, 21, 30) }.time
        assertEquals("Eterno_PhonkPulse_Coracao_de_Ouro_remix_20261114_2130",
            EternoTikTokExport.autoFileName("Phonk Pulse", "Coração de Ouro (remix).mp3", now))
        assertEquals("Eterno_Feline_20261114_2130",
            EternoTikTokExport.autoFileName("Feline", "", now))
    }
}
