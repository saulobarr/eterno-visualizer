package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicLibraryLogicTest {
    private fun t(id: Long, title: String, artist: String = "A", album: String = "B", folder: String = "Music",
                  dur: Long = 120_000, date: Long = id) =
        LocalTrack(id, "content://t/$id", title, artist, album, folder, dur, date, "$title.mp3")

    @Test fun cleansTagsAndFolders() {
        assertEquals(null, MusicLibraryLogic.cleanTag("<unknown>"))
        assertEquals("ainsi bas", MusicLibraryLogic.cleanTitle(null, "ainsi bas.m4a"))
        assertEquals("Phonk", MusicLibraryLogic.folderName("Music/Phonk/"))
        assertEquals("Download", MusicLibraryLogic.folderName("/storage/emulated/0/Download/x.mp3"))
        assertEquals("Outras", MusicLibraryLogic.folderName(null))
    }

    @Test fun searchIgnoresAccentsCaseAndWordOrder() {
        val list = listOf(t(1, "Insómnia (Slowed)", artist = "Craig"), t(2, "Love Me Not", artist = "Ravyn Lenae"))
        assertEquals(listOf(1L), MusicLibraryLogic.search(list, "insomnia").map { it.id })
        assertEquals(listOf(2L), MusicLibraryLogic.search(list, "lenae love").map { it.id })
        assertEquals(2, MusicLibraryLogic.search(list, "  ").size)
    }

    @Test fun sortAndGroups() {
        val list = listOf(t(1, "b", artist = "X", dur = 10), t(2, "a", artist = "Y", dur = 30), t(3, "c", artist = "X", dur = 20))
        assertEquals(listOf(3L, 2L, 1L), MusicLibraryLogic.sort(list, MusicLibraryLogic.Sort.RECENT).map { it.id })
        assertEquals(listOf(2L, 1L, 3L), MusicLibraryLogic.sort(list, MusicLibraryLogic.Sort.NAME).map { it.id })
        val g = MusicLibraryLogic.groups(list, MusicLibraryLogic.View.ARTISTS)
        assertEquals("X", g[0].first); assertEquals(2, g[0].second.size)
        assertEquals("2:05", MusicLibraryLogic.clock(125_000))
    }
}
