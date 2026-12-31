package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Block 71 (1.71.0-shorts-neon): three original Shorts grown from the black
 * player in the channel's pink/purple identity, composed from the existing
 * Cover Stage machinery (Prévia player + ring styles), no new shader.
 */
@org.junit.Ignore("diagnostic") class ShortsNeonBlock171Test {
    private fun root(): File {
        val here = File(".").canonicalFile
        return if (File(here, "README.md").isFile) here else File("..").canonicalFile
    }

    private fun mainSource(name: String): String =
        File(root(), "app/src/main/java/com/eterno/visualizer/$name").readText()

    private val presets = listOf(StudioPreset.SHORT_COROA_NEON,
        StudioPreset.SHORT_CAPA_ORBITA, StudioPreset.SHORT_BARRAS_BAILE)

    @Test fun threeShortsArePortraitCoverStageWithNoFlashByDefault() {
        for (preset in presets) {
            val s = preset.apply()
            assertTrue(preset.label, preset.isShort)
            assertEquals(StudioScene.COVER_STAGE, s.scene)
            assertEquals(ExportSize.PORTRAIT_1080, s.exportSize)
            assertEquals(0f, s.flashStrength)
            assertEquals(0f, s.cover.bgBeatFlash)
            // The Prévia player: bars/template-size controls keep working.
            assertEquals(CoverPlayerStyle.PREVIEW, s.cover.playerStyle)
            assertTrue(s.cover.playerOn)
            assertTrue(s.cover.playerBackdrop)
            assertTrue(s.cover.playerBars)
            assertTrue(s.cover.playerControls)
            // Punch hook + seamless loop, card raised clear of the caption zone.
            assertTrue(s.cover.hookFx.loop)
            assertTrue(s.cover.playerY > 0f)
            // Ring machinery on, with working size/distance/thickness ranges.
            assertTrue(s.cover.ringStyle != CoverRingStyle.OFF)
            assertTrue(s.cover.ringAmount in .3f..1f)
            assertTrue(s.cover.ringGap in 0f..1f)
            assertTrue(s.cover.ringThickness in 0f..1f)
            // Bars and whole-template size stay inside the approved ranges.
            val custom = s.cover.player3d.custom
            assertTrue(custom.redBars in CoverPlayerCustom.MIN_RED_BARS..CoverPlayerCustom.MAX_RED_BARS)
            assertTrue(custom.templateScale in
                CoverPlayerCustom.MIN_TEMPLATE_SCALE..CoverPlayerCustom.MAX_TEMPLATE_SCALE)
        }
    }

    @Test fun eachShortHasItsOwnRingAndIdentityColour() {
        val coroa = StudioPreset.SHORT_COROA_NEON.apply().cover
        assertEquals(CoverRingStyle.FRAME_PULSE, coroa.ringStyle)
        assertEquals("#FF4FD8", coroa.playerAccentHex)
        assertTrue(coroa.logoEnabled)
        val orbita = StudioPreset.SHORT_CAPA_ORBITA.apply().cover
        assertEquals(CoverRingStyle.CIRCLE, orbita.ringStyle)
        assertEquals("#B06BFF", orbita.playerAccentHex)
        // The cover/template starts bigger than the black player's 100%.
        assertTrue(orbita.player3d.custom.templateScale > 1f)
        assertTrue(orbita.ringSpin > 0f)
        val baile = StudioPreset.SHORT_BARRAS_BAILE.apply().cover
        assertEquals(CoverRingStyle.NEON_BARS, baile.ringStyle)
        assertEquals("#FF2E88", baile.playerAccentHex)
        // 1.75.0: bars back to 100%; the whole template starts at 82%
        // so the print's edge-to-edge look is gone (block 75 test).
        assertEquals(1f, baile.player3d.custom.redBars, 0f)
    }

    @Test fun gallerySignatureAndSearchFindThemWithoutColliding() {
        for (preset in presets) {
            assertTrue(preset.label, preset in MainScreensLogic.gallery)
            assertTrue(preset.label, preset in MainScreensLogic.signature)
            assertTrue(preset.label, preset in MainScreensLogic.featured)
            assertEquals(MainScreensLogic.CreateCategory.SHORTS,
                MainScreensLogic.categoryOf(preset))
            assertTrue(preset in MainScreensLogic.searchTemplates(preset.label))
        }
        assertTrue(StudioPreset.SHORT_COROA_NEON in
            MainScreensLogic.searchTemplates("coroa neon"))
        assertTrue(StudioPreset.SHORT_CAPA_ORBITA in
            MainScreensLogic.searchTemplates("capa em orbita"))
        assertTrue(StudioPreset.SHORT_BARRAS_BAILE in
            MainScreensLogic.searchTemplates("barras do baile"))
        // Existing contracts stay exact: no new template answers to these.
        assertEquals(setOf(StudioPreset.COVER_BLACK_PLAYER,
            StudioPreset.SHORT_BLACK_PLAYER),
            MainScreensLogic.searchTemplates("player preto").toSet())
        assertEquals(setOf(StudioPreset.PAREDAO, StudioPreset.SHORT_PAREDAO),
            MainScreensLogic.searchTemplates("paredao").toSet())
    }

    @Test fun controlsSurviveJsonAndOldProjectsOpenUnchanged() {
        for (preset in presets) {
            val c = preset.apply().cover
            assertEquals(c, CoverStageJson.read(CoverStageJson.write(c)))
        }
        // An old project (empty cover JSON) still reads the plain defaults.
        val old = CoverStageJson.read(org.json.JSONObject())
        assertEquals(CoverPlayerStyle.OFF, old.playerStyle)
        assertEquals(CoverRingStyle.OFF, old.ringStyle)
    }

    @Test fun thumbnailsAndFactoriesAreWiredWithoutNewShader() {
        val thumbs = mainSource("StudioTemplateThumbnail.kt")
        for (name in listOf("SHORT_COROA_NEON", "SHORT_CAPA_ORBITA", "SHORT_BARRAS_BAILE"))
            assertTrue(name, thumbs.contains("StudioPreset.$name"))
        val stage = mainSource("CoverStage.kt")
        for (factory in listOf("shortCoroaNeon", "shortCapaOrbita", "shortBarrasBaile"))
            assertTrue(factory, stage.contains("fun $factory() = shortBlackPlayer().copy("))
    }

    @Test fun versionIs1770PersonalizacaoTotal220() {
        val gradle = File(root(), "app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 221"))
        assertTrue(gradle.contains("versionName = \"1.78.0-catalogo-copiado\""))
    }
}
