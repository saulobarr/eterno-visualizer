package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MainScreensLogicTest {
    private val a = StudioProject("a", "Ainsi Bas", 3_000L, StudioScene.PHONK_PULSE, audioName = "ainsi.m4a")
    private val b = StudioProject("b", "Be My Baby", 2_000L, StudioScene.FELINE, exportedAt = 2_500L)
    private val c = StudioProject("c", "Crimson velho", 1_000L, StudioScene.CRIMSON)
    private val all = listOf(c, a, b)

    @Test fun statusUsesExportAndRunningJob() {
        assertEquals(ProjectStatus.DRAFT, MainScreensLogic.status(a, null))
        assertEquals(ProjectStatus.EXPORTED, MainScreensLogic.status(b, null))
        assertEquals(ProjectStatus.QUEUED, MainScreensLogic.status(a, "a"))
    }

    @Test fun filterSearchAndSort() {
        val recent = MainScreensLogic.filter(all, "", MainScreensLogic.Filter.ALL, MainScreensLogic.Sort.RECENT, null)
        assertEquals(listOf("a", "b", "c"), recent.map { it.id })
        val drafts = MainScreensLogic.filter(all, "", MainScreensLogic.Filter.DRAFTS, MainScreensLogic.Sort.NAME, null)
        assertEquals(listOf("a", "c"), drafts.map { it.id })
        val exported = MainScreensLogic.filter(all, "", MainScreensLogic.Filter.EXPORTED, MainScreensLogic.Sort.NAME, null)
        assertEquals(listOf("b"), exported.map { it.id })
        // search matches the project name or the song file
        assertEquals(listOf("a"), MainScreensLogic.filter(all, "AINSI.M4A", MainScreensLogic.Filter.ALL,
            MainScreensLogic.Sort.RECENT, null).map { it.id })
    }

    @Test fun everySceneHasAThumbnail() {
        for (scene in StudioScene.values()) MainScreensLogic.presetFor(scene)
    }

    /**
     * 1.17.0 categories; block 68 adds curated Destaques/Assinatura views
     * and the Lyrics entry. The primary categories (YouTube/Shorts/
     * Spectrum) still partition the gallery: none lost, none duplicated.
     */
    @Test fun createCategoriesCoverTheWholeGallery() {
        val primary = listOf(MainScreensLogic.CreateCategory.LONG,
            MainScreensLogic.CreateCategory.SHORTS,
            MainScreensLogic.CreateCategory.SPECTRUM)
        val listed = primary.flatMap { MainScreensLogic.templates(it) }
        assertEquals(MainScreensLogic.gallery.sorted(), listed.sorted())
        assertEquals(listed.size, listed.toSet().size)
        assertTrue(primary.all { MainScreensLogic.templates(it).isNotEmpty() })
        assertTrue(MainScreensLogic.templates(MainScreensLogic.CreateCategory.SHORTS).all { it.isShort })
        assertTrue(MainScreensLogic.templates(MainScreensLogic.CreateCategory.LONG)
            .all { (it.apply().isCoverStage || it.apply().isParedao ||
                it.apply().isSignatureStage || it.apply().isKaleidoPlayer) && !it.isShort })
        assertTrue(MainScreensLogic.templates(MainScreensLogic.CreateCategory.SPECTRUM).none { it.apply().isCoverStage })
    }
}
