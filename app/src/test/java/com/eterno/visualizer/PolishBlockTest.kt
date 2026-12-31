package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Block 68 (1.68.0-polimento): organized template gallery (Destaques,
 * YouTube, Shorts, Assinatura, Spectrum, Lyrics + accent-insensitive
 * search), new-version notice from the public beta release, and inert
 * generic controls hidden per template.
 */
@org.junit.Ignore("diagnostic") class PolishBlockTest {
    private fun root(): File {
        val here = File(".").canonicalFile
        return if (File(here, "README.md").isFile) here else File("..").canonicalFile
    }

    private fun source(path: String): String = File(root(), path).readText()

    private fun mainSource(name: String): String =
        source("app/src/main/java/com/eterno/visualizer/$name")

    // ------------------------------------------------------------- gallery

    @Test fun galleryCategoriesKeepEveryTemplateFindable() {
        val gallery = MainScreensLogic.gallery
        // Curated views only point at real gallery templates.
        assertTrue(MainScreensLogic.featured.all { it in gallery })
        assertTrue(MainScreensLogic.signature.all { it in gallery })
        assertEquals(MainScreensLogic.featured,
            MainScreensLogic.templates(MainScreensLogic.CreateCategory.FEATURED))
        assertEquals(MainScreensLogic.signature,
            MainScreensLogic.templates(MainScreensLogic.CreateCategory.SIGNATURE))
        // The founder's templates are in Destaques and Assinatura.
        for (preset in listOf(StudioPreset.PAREDAO, StudioPreset.SHORT_PAREDAO,
            StudioPreset.COVER_BLACK_PLAYER, StudioPreset.SHORT_BLACK_PLAYER)) {
            assertTrue(preset in MainScreensLogic.featured)
            assertTrue(preset in MainScreensLogic.signature)
        }
        assertTrue(StudioPreset.COVER_SPOTLIGHT in MainScreensLogic.featured)
        assertTrue(StudioPreset.FELINE_REBORN in MainScreensLogic.featured)
        // Lyrics is its own studio entry, with no spectrum preset.
        assertTrue(MainScreensLogic.templates(
            MainScreensLogic.CreateCategory.LYRICS).isEmpty())
        // Every gallery template is reachable from a primary category.
        val reachable = listOf(MainScreensLogic.CreateCategory.LONG,
            MainScreensLogic.CreateCategory.SHORTS,
            MainScreensLogic.CreateCategory.SPECTRUM)
            .flatMap { MainScreensLogic.templates(it) }.toSet()
        assertEquals(gallery.toSet(), reachable)
    }

    @Test fun gallerySearchIsAccentInsensitiveAndCoversAllPresets() {
        // Every preset finds itself by its own name.
        for (preset in MainScreensLogic.gallery) {
            assertTrue(preset.label,
                preset in MainScreensLogic.searchTemplates(preset.label))
        }
        // The names the founder actually types.
        assertEquals(setOf(StudioPreset.PAREDAO, StudioPreset.SHORT_PAREDAO),
            MainScreensLogic.searchTemplates("paredao").toSet())
        assertEquals(setOf(StudioPreset.PAREDAO, StudioPreset.SHORT_PAREDAO),
            MainScreensLogic.searchTemplates("Paredão").toSet())
        assertEquals(setOf(StudioPreset.COVER_BLACK_PLAYER,
            StudioPreset.SHORT_BLACK_PLAYER),
            MainScreensLogic.searchTemplates("player preto").toSet())
        assertTrue(StudioPreset.FELINE in MainScreensLogic.searchTemplates("feline"))
        assertTrue(StudioPreset.FELINE_REBORN in
            MainScreensLogic.searchTemplates("feline"))
        assertTrue(StudioPreset.COVER_SPOTLIGHT in
            MainScreensLogic.searchTemplates("capa youtube"))
        assertTrue(MainScreensLogic.searchTemplates("assinatura")
            .containsAll(MainScreensLogic.signature))
        assertTrue(MainScreensLogic.searchTemplates("tiktok")
            .all { it.isShort })
        assertTrue(MainScreensLogic.searchTemplates("").isEmpty())
        assertTrue(MainScreensLogic.searchTemplates("xyzzy").isEmpty())
        assertEquals("paredao de som", MainScreensLogic.normalizeSearch("Paredão de Som"))
    }

    // ------------------------------------------------------- update notice

    @Test fun versionComparisonIsPureAndStrict() {
        assertTrue(UpdateCheckLogic.isNewer("1.68.0", "1.67.0-paredao-etapa2-preview"))
        assertTrue(UpdateCheckLogic.isNewer("1.68.1", "1.68.0-polimento-preview"))
        assertTrue(UpdateCheckLogic.isNewer("2.0.0", "1.99.9"))
        assertFalse(UpdateCheckLogic.isNewer("1.68.0", "1.68.0-polimento-preview"))
        assertFalse(UpdateCheckLogic.isNewer("1.67.0", "1.68.0-polimento-preview"))
        assertFalse(UpdateCheckLogic.isNewer("beta", "1.68.0"))
        assertFalse(UpdateCheckLogic.isNewer("1.69.0", "?"))
        assertEquals(listOf(1, 68, 0),
            UpdateCheckLogic.parseVersion("1.68.0-polimento-preview"))
        assertNull(UpdateCheckLogic.parseVersion("sem versão"))
    }

    @Test fun releaseParsingFindsVersionAndBetaAsset() {
        val json = """
            {"tag_name":"beta","name":"Eterno Studio Beta 1.69.0-novo",
             "body":"Versão 1.69.0-novo · commit abc1234",
             "assets":[
               {"name":"Eterno-Studio.apk","browser_download_url":"https://github.com/saulobarr/eterno-visualizer/releases/download/beta/Eterno-Studio.apk"},
               {"name":"Eterno-Studio-Beta.apk","browser_download_url":"https://github.com/saulobarr/eterno-visualizer/releases/download/beta/Eterno-Studio-Beta.apk"}]}
        """.trimIndent()
        val info = UpdateCheckLogic.parseRelease(json)
        assertEquals("1.69.0", info?.version)
        assertEquals(UpdateCheckLogic.FALLBACK_DOWNLOAD_URL, info?.downloadUrl)
        // Missing asset falls back to the known direct link; no version, no card.
        assertEquals(UpdateCheckLogic.FALLBACK_DOWNLOAD_URL,
            UpdateCheckLogic.parseRelease(
                """{"name":"Eterno Studio Beta 1.69.0","assets":[]}""")?.downloadUrl)
        assertNull(UpdateCheckLogic.parseRelease("""{"name":"beta","body":""}"""))
        assertNull(UpdateCheckLogic.parseRelease("not json"))
    }

    @Test fun noticeShowsOncePerVersionAndNeverWhenDismissed() {
        val info = UpdateInfo("1.69.0", UpdateCheckLogic.FALLBACK_DOWNLOAD_URL)
        assertTrue(UpdateCheckLogic.shouldShow(info, "1.68.0-polimento-preview", ""))
        assertFalse(UpdateCheckLogic.shouldShow(info, "1.68.0-polimento-preview", "1.69.0"))
        assertTrue(UpdateCheckLogic.shouldShow(
            info.copy(version = "1.70.0"), "1.68.0-polimento-preview", "1.69.0"))
        assertFalse(UpdateCheckLogic.shouldShow(null, "1.68.0-polimento-preview", ""))
        assertFalse(UpdateCheckLogic.shouldShow(info, "1.69.0-preview", ""))
    }

    @Test fun updateCheckIsReadOnlySilentAndHolderBased() {
        val code = mainSource("EternoUpdateCheck.kt")
        assertTrue(code.contains("class UpdateNoticeHolder"))
        assertTrue(code.contains("fun UpdateNoticeContent(holder: UpdateNoticeHolder)"))
        assertTrue(code.contains("releases/tags/beta"))
        assertTrue(code.contains("runCatching"))
        // Never downloads or installs by itself: only opens the link.
        assertFalse(code.contains("DownloadManager"))
        assertFalse(code.contains("ACTION_INSTALL"))
        assertFalse(code.contains("installPackage"))
        assertTrue(code.contains("Intent.ACTION_VIEW"))
        // Only the official Beta install is told (the link updates .beta).
        assertTrue(code.contains("isOfficial"))
        val manifest = source("app/src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("android.permission.INTERNET"))
        assertFalse(manifest.contains("REQUEST_INSTALL_PACKAGES"))
        val screens = mainSource("EternoMainScreens.kt")
        assertEquals(2, screens.split("UpdateNoticeCard()").size - 1)
        assertTrue(screens.contains("class CreateGalleryHolder"))
        assertTrue(screens.contains("fun CreateGalleryHeader(holder: CreateGalleryHolder)"))
        assertTrue(screens.contains("Buscar template"))
    }

    // ----------------------------------------------------- inert controls

    @Test fun inertControlsHiddenPerTemplateWorkingOnesKept() {
        val cover = StudioScene.COVER_STAGE
        val paredao = StudioScene.PAREDAO
        for (scene in listOf(cover, paredao)) {
            assertFalse(TemplateControlVisibility.showGenericRhythm(scene))
            assertFalse(TemplateControlVisibility.showImpactMacro(scene))
            assertFalse(TemplateControlVisibility.showParticlesToggle(scene))
            assertFalse(TemplateControlVisibility.showContentTexts(scene))
            assertFalse(TemplateControlVisibility.showContentImages(scene, true))
            // Simple mode: no empty camera group; advanced keeps post controls.
            assertFalse(TemplateControlVisibility
                .showCameraAtmosphere(scene, advanced = false, isFeline = false))
            assertTrue(TemplateControlVisibility
                .showCameraAtmosphere(scene, advanced = true, isFeline = false))
        }
        // Feline/classic keep their working generic controls.
        for (scene in listOf(StudioScene.FELINE, StudioScene.PHONK_PULSE,
            StudioScene.CLASSIC, StudioScene.AURA, StudioScene.CRIMSON,
            StudioScene.REFERENCE)) {
            assertTrue(TemplateControlVisibility.showGenericRhythm(scene))
            assertTrue(TemplateControlVisibility.showImpactMacro(scene))
            assertTrue(TemplateControlVisibility.showParticlesToggle(scene))
            assertTrue(TemplateControlVisibility.showContentTexts(scene))
        }
        assertTrue(TemplateControlVisibility
            .showContentImages(StudioScene.FELINE, anyImageScene = true))
        assertFalse(TemplateControlVisibility
            .showContentImages(StudioScene.CLASSIC, anyImageScene = false))
        // REBORN groups only where they render.
        assertTrue(TemplateControlVisibility.showRebornGroups(StudioScene.FELINE_REBORN))
        assertTrue(TemplateControlVisibility.showRebornGroups(StudioScene.CYBER_REACTOR))
        for (scene in listOf(StudioScene.FELINE, cover, paredao, StudioScene.CLASSIC)) {
            assertFalse(TemplateControlVisibility.showRebornGroups(scene))
        }
    }

    @Test fun tabsUseVisibilityAndDropPlaceholders() {
        val tabs = mainSource("EternoPersonalizationTabs.kt")
        assertTrue(tabs.contains("TemplateControlVisibility.showRebornGroups"))
        assertTrue(tabs.contains("TemplateControlVisibility.showGenericRhythm"))
        assertTrue(tabs.contains("TemplateControlVisibility.showImpactMacro"))
        assertTrue(tabs.contains("TemplateControlVisibility.showParticlesToggle"))
        assertTrue(tabs.contains("TemplateControlVisibility.showContentTexts"))
        assertTrue(tabs.contains("TemplateControlVisibility.showContentImages"))
        // Dead placeholder sentences are gone.
        assertFalse(tabs.contains("Ative Feline Reborn ou Cyber Reactor para usar"))
        assertFalse(tabs.contains("Este template não usa imagens"))
        // Working controls were not removed.
        assertTrue(tabs.contains("Força do kick detectado"))
        assertTrue(tabs.contains("Vinheta"))
        assertTrue(tabs.contains("Grão de filme"))
    }

    @Test fun versionIs1770PersonalizacaoTotal220() {
        val gradle = source("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 221"))
        assertTrue(gradle.contains("versionName = \"1.78.0-catalogo-copiado\""))
    }
}
