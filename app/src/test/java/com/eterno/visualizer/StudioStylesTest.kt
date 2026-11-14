package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioStylesTest {
    private val look = StudioPreset.PHONK_PULSE.apply().copy(
        centerText = "SAULO", customColorMiddle = "#39FF6A", songTitle = "Musica A", songArtist = "Artista A")

    @Test fun roundTripKeepsTheLookButNotTheSong() {
        val list = StudioStyles.add(emptyList(), "  Verde  ", look, 1L)
        val back = StudioStyles.decode(StudioStyles.encode(list))
        assertEquals(1, back.size)
        assertEquals("Verde", back[0].name)
        assertEquals(StudioScene.PHONK_PULSE, back[0].settings.scene)
        assertEquals("SAULO", back[0].settings.centerText)
        assertEquals("", back[0].settings.songTitle)
    }

    @Test fun applyKeepsCurrentSongTexts() {
        val style = StudioStyles.add(emptyList(), "X", look, 1L).first()
        val other = VisualizerSettings().copy(songTitle = "Musica B", songArtist = "Artista B")
        val applied = StudioStyles.apply(other, style)
        assertEquals("Musica B", applied.songTitle)
        assertEquals("#39FF6A", applied.customColorMiddle)
    }

    @Test fun sameNameReplacesAndNewestFirst() {
        var list = StudioStyles.add(emptyList(), "A", look, 1L)
        list = StudioStyles.add(list, "B", look, 2L)
        list = StudioStyles.add(list, "a", look.copy(centerText = "NOVO"), 3L)
        assertEquals(listOf("a", "B"), list.map { it.name })
        assertEquals("NOVO", list[0].settings.centerText)
    }

    @Test fun garbageDecodesToEmpty() {
        assertTrue(StudioStyles.decode("not json").isEmpty())
        assertTrue(StudioStyles.decode(null).isEmpty())
    }
}
