package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class AmbientStudioV3Test {
    private fun tmp() = kotlin.io.path.createTempDirectory("ambient-projects").toFile()

    @Test fun projectsAreNamedEternoNNAndSavedAtomically() {
        val dir = tmp()
        try {
            val store = AmbientProjectStore(dir)
            val a = store.create(AmbientConfig.preset(AmbientArt.SANTA), 1000)
            val b = store.create(AmbientConfig.preset(AmbientArt.VILLAGE), 2000)
            assertEquals("Eterno 00", a.name); assertEquals("Eterno 01", b.name)
            assertEquals(listOf(b.id, a.id), store.list().map { it.id })        // most recent first
            store.save(a.copy(config = a.config.copy(title = "Edited"), updatedAt = 3000))
            assertEquals("Edited", store.load(a.id)!!.config.title)
            assertTrue(dir.listFiles()!!.none { it.name.endsWith(".tmp") })
            store.delete(b.id); assertEquals(1, store.list().size)
            assertEquals("Eterno 01", store.create(AmbientConfig(), 4000).name) // freed name is reused
            assertEquals("Eterno 00 cópia", store.duplicate(a.id, 5000)!!.name)
            File(dir, "broken.json").writeText("{not json")
            assertEquals(3, store.list().size)                                  // a corrupt file never breaks the list
        } finally { dir.deleteRecursively() }
    }

    @Test fun oldDraftMigratesOnceIntoEterno00() {
        val dir = tmp()
        try {
            val store = AmbientProjectStore(dir)
            val draft = AmbientConfig.preset(AmbientArt.FIREPLACE).copy(title = "My draft").json()
            val p = store.migrateDraft(draft, 10)!!
            assertEquals("Eterno 00", p.name); assertEquals("My draft", p.config.title)
            assertNull(store.migrateDraft(draft, 20))                           // only once
            assertEquals(1, store.list().size)
        } finally { dir.deleteRecursively() }
    }

    @Test fun filtersHaveDistinctShaderModesAndRoundTrip() {
        val modes = AmbientFilter.values().map { it.mode }
        assertEquals(modes.size, modes.toSet().size)
        assertEquals(0, AmbientFilter.NONE.mode)
        val fs = AmbientFilterPass.AMBIENT_FILTER_FS
        for (f in AmbientFilter.values().filter { it != AmbientFilter.NONE })
            assertTrue("shader branch for ${f.name}", fs.contains("uMode==${f.mode}"))
        val c = AmbientConfig.preset(AmbientArt.SANTA).copy(filter = AmbientFilter.SUPER8, filterIntensity = .4f, filterComfort = false, stamp = "24 DEC 78")
        assertEquals(c, AmbientConfig.fromJson(c.json()))
        assertEquals(AmbientFilter.NONE, AmbientConfig.fromJson("""{"v":2,"art":"SANTA"}""").filter)
    }

    @Test fun newTemplatesAreDistinctSeamlessAndLabelled() {
        val news = listOf(AmbientArt.VHS_MEMORIES, AmbientArt.CRT_TV, AmbientArt.SUPER8, AmbientArt.VINTAGE_50S, AmbientArt.GOLDEN)
        val cfgs = news.map { AmbientConfig.preset(it) }
        assertEquals(5, cfgs.map { it.title }.toSet().size)
        assertEquals(5, cfgs.map { Triple(it.filter, it.titleFont, it.bg) }.toSet().size)   // not just colour variations
        assertTrue(news.all { it in AmbientCatalog.LAB })
        for (c in cfgs) {
            assertEquals(c, AmbientConfig.fromJson(c.json()))
            val a = FloatArray(4); val b = FloatArray(4)
            for (e in c.elements) {
                AmbientMotion.elementPose(e, 0.0, c.loopSeconds, a); AmbientMotion.elementPose(e, 1 - 1e-7, c.loopSeconds, b)
                for (k in 0..3) assertEquals(a[k], b[k], 1e-3f)
            }
        }
        // the approved templates are still there and unchanged in kind
        for (art in listOf(AmbientArt.POSTCARD, AmbientArt.CITY, AmbientArt.DECO, AmbientArt.ALPINE, AmbientArt.MOON,
                AmbientArt.SANTA, AmbientArt.FIREPLACE, AmbientArt.VILLAGE)) assertFalse(art in AmbientCatalog.LAB)
    }

    @Test fun switchingTemplateKeepsMusicTextsAndHighlightChoice() {
        val mine = AmbientConfig.preset(AmbientArt.SANTA).copy(title = "Skyloom Xmas", highlight = AmbientHighlight.OFF,
            playlist = listOf(AmbientTrack("t1", "content://a", "Song", 1_000_000)))
        val n = AmbientCatalog.switchTo(mine, AmbientArt.CRT_TV)
        assertEquals(AmbientArt.CRT_TV, n.art); assertEquals("Skyloom Xmas", n.title)
        assertEquals(mine.playlist, n.playlist); assertEquals(AmbientHighlight.OFF, n.highlight)
        assertEquals(AmbientFilter.CRT, n.filter)
    }
}

class AmbientPreviewThreadingTest {
    /**
     * Regression (Redmi, 1.3.0): choosing a template with a filter crashed the app at once.
     * The GPU preview calls its clock on the GL thread, and the clock read ExoPlayer directly
     * ("Player is accessed on the wrong thread"). The clock must use the thread-safe snapshot.
     */
    @Test fun previewClockNeverTouchesThePlayerOffItsThread() {
        val screen = File("src/main/java/com/eterno/visualizer/AmbientBetaScreen.kt").readText()
        val clock = screen.substringAfter("val previewClock").substringBefore("val previewModifier")
        assertTrue(clock.contains("estimatedPlaying") && clock.contains("estimatedPositionUs"))
        assertFalse("clock must not call ExoPlayer", Regex("playback\\.(playing|globalPositionUs)").containsMatchIn(clock))
        val gl = screen.substringAfter("private class AmbientGlPreview").substringBefore("private enum class AmbientTab")
        assertFalse(gl.contains("playback."))
        assertTrue("GL errors are caught, never crash the app", gl.contains("catch(t:Throwable)"))
        val filters = File("src/main/java/com/eterno/visualizer/AmbientFilters.kt").readText()
        assertFalse(filters.contains("check(GL.glGetError()"))
    }
}
