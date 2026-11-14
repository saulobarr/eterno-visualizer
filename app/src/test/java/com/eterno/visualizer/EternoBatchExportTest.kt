package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.Calendar

class EternoBatchExportTest {
    private val now = Calendar.getInstance().apply { set(2026, 10, 14, 21, 30) }.time

    @Test fun namesAreUniqueAndCapped() {
        val songs = listOf("content://a" to "Song.mp3", "content://b" to "Song (1).mp3",
            "content://c" to "Outra.m4a")
        val plan = EternoBatchExport.plan("Phonk Pulse", songs, now)
        assertEquals("Eterno_PhonkPulse_Song_20261114_2130_TikTok", plan[0].fileName)
        assertEquals("Eterno_PhonkPulse_Song_20261114_2130_TikTok_2", plan[1].fileName)
        assertEquals("Eterno_PhonkPulse_Outra_20261114_2130_TikTok", plan[2].fileName)
        val many = (1..30).map { "content://$it" to "M$it.mp3" }
        assertEquals(EternoBatchExport.MAX_SONGS, EternoBatchExport.plan("Feline", many, now).size)
    }

    @Test fun perSongSettingsHideClockAndRetitle() {
        val base = VisualizerSettings().copy(showTimecode = true, songCardEnabled = true,
            songTitle = "Velha", songArtist = "X")
        val s = EternoBatchExport.settingsFor(base, "Nova Musica (2).mp3")
        assertFalse(s.showTimecode)
        assertEquals("Nova Musica", s.songTitle)
        assertEquals("", s.songArtist)
        val noCard = EternoBatchExport.settingsFor(base.copy(songCardEnabled = false), "Y.mp3")
        assertEquals("Velha", noCard.songTitle)
    }

    @Test fun progressAndSummary() {
        assertEquals(0, EternoBatchExport.overall(0, 4, 0))
        assertEquals(50, EternoBatchExport.overall(2, 4, 0))
        assertEquals(100, EternoBatchExport.overall(3, 4, 100))
        assertEquals("3 vídeos salvos", EternoBatchExport.summary(3, 3))
        assertEquals("2 de 3 vídeos salvos", EternoBatchExport.summary(2, 3))
        assertEquals("1 vídeo salvo", EternoBatchExport.summary(1, 1))
    }
}
