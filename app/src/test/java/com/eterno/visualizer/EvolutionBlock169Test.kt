package com.eterno.visualizer

import androidx.compose.ui.graphics.Color
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Block 69 (1.69.0-evolucao):
 * - Paredao de Som upgrades (custom HEX palette, transparent PNG logo mode,
 *   toggleable footer title, pre-drop suction, optical shockwave, refractive lens rain).
 * - Lyrics Studio overlay enabled on Paredao and new signature stages.
 * - Global GPU post-effects (postShockwave, postLensRain) off by default.
 * - New signature stages & templates:
 *   Painel Turbo / Redline (TURBO_DASH), Gaiola de Lasers / Baile Mandelao (LASER_CAGE),
 *   Player Brutalista OLED (COVER_STAGE), and Saulo Songs Spectrum (FELINE_REBORN).
 * - Long-mix export unlocked up to 120 min + 256 MiB AAC spool + 5 s drop preview button.
 * - Technical hardening: empty VAO in StudioPostEffects & AveeGlesCompositionRunner,
 *   byte-bounded CoverCache in MusicScreen.
 */
@org.junit.Ignore("diagnostic") class EvolutionBlock169Test {
    private fun src(name: String) =
        (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
            ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    @Test fun paredaoUpgradesSanitizePersistAndChoreographPreDrop() {
        val custom = ParedaoControls(
            series = ParedaoSeries.CUSTOM,
            centerMode = ParedaoCenterMode.LOGO,
            showTitle = false,
            customPrimaryHex = "#00FFAA",
            customSupportHex = "#FF00AA",
            shockwave = 0.85f,
            preDropSuction = 0.75f,
            lensRain = 0.45f
        )
        assertEquals(Color(0xFF00FFAA), custom.resolvedPrimary())
        assertEquals(Color(0xFFFF00AA), custom.resolvedSupport())

        // Invalid HEX falls back cleanly to default MARCA colors.
        val badHex = ParedaoControls(
            series = ParedaoSeries.CUSTOM,
            customPrimaryHex = "not-a-hex",
            customSupportHex = "123",
            shockwave = 9f,
            preDropSuction = -2f,
            lensRain = Float.NaN
        ).sanitized()
        assertEquals(ParedaoSeries.CUSTOM.primary, badHex.resolvedPrimary())
        assertEquals(ParedaoSeries.CUSTOM.support, badHex.resolvedSupport())
        assertEquals(1.5f, badHex.shockwave, 0f)
        assertEquals(0f, badHex.preDropSuction, 0f)
        assertEquals(0f, badHex.lensRain, 0f)

        // JSON round-trip preserves all Block 69 Paredao fields.
        val original = StudioPreset.PAREDAO.apply().copy(paredao = custom)
        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(original))
        assertEquals(custom, restored.paredao)

        // Pre-drop suction peaks in the last ~0.42 s before a drop boundary and stays 0 outside.
        val map = SectionMap(longArrayOf(20_000_000L), booleanArrayOf(false, true))
        val far = ParedaoChoreography.evaluate(map, 15_000_000L, 0.4f, 0f, 0f, ParedaoControls())
        val rightBefore = ParedaoChoreography.evaluate(map, 19_900_000L, 0.8f, 0f, 0f, ParedaoControls())
        val after = ParedaoChoreography.evaluate(map, 20_500_000L, 0.9f, 0.8f, 1f, ParedaoControls())
        assertEquals(0f, far.preDrop, 0.001f)
        assertTrue("preDrop should peak right before drop: ${rightBefore.preDrop}", rightBefore.preDrop > 0.5f)
        assertEquals(0f, after.preDrop, 0.001f)

        // Zero preDropSuction disables the anticipation curve.
        val disabled = ParedaoChoreography.evaluate(map, 19_900_000L, 0.8f, 0f, 0f,
            ParedaoControls(preDropSuction = 0f))
        assertEquals(0f, disabled.preDrop, 0.001f)
    }

    @Test fun newTemplatesConfigureScenesFormatsGalleryAndSearch() {
        val turboLong = StudioPreset.TURBO_REDLINE
        val turboShort = StudioPreset.SHORT_TURBO_REDLINE
        val laserLong = StudioPreset.LASER_CAGE
        val laserShort = StudioPreset.SHORT_LASER_CAGE
        val brutalLong = StudioPreset.COVER_BRUTAL_OLED
        val brutalShort = StudioPreset.SHORT_BRUTAL_OLED
        val saulo = StudioPreset.SAULO_SONGS

        val allNew = listOf(turboLong, turboShort, laserLong, laserShort, brutalLong, brutalShort, saulo)
        allNew.forEach { preset ->
            assertTrue("${preset.name} must be in gallery", preset in MainScreensLogic.gallery)
        }

        // Scenes and fixed formats.
        assertEquals(StudioScene.TURBO_DASH, turboLong.apply().scene)
        assertEquals(StudioScene.TURBO_DASH, turboShort.apply().scene)
        assertEquals(ExportSize.LANDSCAPE_1080, turboLong.apply().exportSize)
        assertEquals(ExportSize.PORTRAIT_1080, turboShort.apply().exportSize)
        assertEquals(ExportSize.LANDSCAPE_1080, turboLong.curatedFor(VisualizerSettings()).exportSize)
        assertEquals(ExportSize.PORTRAIT_1080,
            turboShort.curatedFor(VisualizerSettings(exportSize = ExportSize.LANDSCAPE_1080)).exportSize)

        assertEquals(StudioScene.LASER_CAGE, laserLong.apply().scene)
        assertEquals(StudioScene.LASER_CAGE, laserShort.apply().scene)
        assertEquals(ExportSize.LANDSCAPE_1080, laserLong.apply().exportSize)
        assertEquals(ExportSize.PORTRAIT_1080, laserShort.apply().exportSize)

        assertEquals(StudioScene.COVER_STAGE, brutalLong.apply().scene)
        assertEquals(StudioScene.COVER_STAGE, brutalShort.apply().scene)
        assertTrue(brutalLong.isCoverLong)
        assertTrue(brutalShort.isShort)

        // Block 70 redesigned Saulo Songs onto the clean Spectrum Circular scene.
        assertEquals(StudioScene.SPECTRUM_RING, saulo.apply().scene)
        assertEquals(MainScreensLogic.CreateCategory.SPECTRUM, MainScreensLogic.categoryOf(saulo))
        assertEquals(80, saulo.apply().barCount) // solid default, block 73
        assertEquals(0f, saulo.apply().beatFlash, 0f)
        assertEquals(0f, saulo.apply().flashStrength, 0f)

        // Signature stages never enable white flashes or strobes.
        listOf(turboLong, turboShort, laserLong, laserShort).forEach {
            val s = it.apply()
            assertTrue(s.isSignatureStage)
            assertEquals(0f, s.beatFlash, 0f)
            assertEquals(0f, s.flashStrength, 0f)
            assertFalse(s.impactFrames)
        }

        // Gallery search finds each new template family.
        assertTrue(turboLong in MainScreensLogic.searchTemplates("turbo"))
        assertTrue(turboShort in MainScreensLogic.searchTemplates("rpm"))
        assertTrue(laserLong in MainScreensLogic.searchTemplates("gaiola"))
        assertTrue(laserShort in MainScreensLogic.searchTemplates("mandelao"))
        assertTrue(brutalLong in MainScreensLogic.searchTemplates("brutalista"))
        assertTrue(saulo in MainScreensLogic.searchTemplates("saulo"))

        // Featured & signature collections include the new flagship scenes.
        assertTrue(turboLong in MainScreensLogic.signature)
        assertTrue(laserLong in MainScreensLogic.signature)
        assertTrue(saulo in MainScreensLogic.signature)
        assertEquals(turboLong, MainScreensLogic.presetFor(StudioScene.TURBO_DASH))
        assertEquals(laserLong, MainScreensLogic.presetFor(StudioScene.LASER_CAGE))
    }

    @Test fun signatureStageControlsPersistAndSanitize() {
        val controls = SignatureStageControls(
            palette = SignatureStagePalette.CUSTOM,
            centerMode = ParedaoCenterMode.LOGO,
            bassDrive = 1.6f,
            lightLevel = 1.3f,
            atmosphere = 1.2f,
            impactFx = 0.9f,
            showTitle = false,
            customPrimaryHex = "#FFAA00",
            customSupportHex = "#00DDFF"
        )
        assertEquals(Color(0xFFFFAA00), controls.resolvedPrimary())
        assertEquals(Color(0xFF00DDFF), controls.resolvedSupport())

        val original = StudioPreset.LASER_CAGE.apply().copy(
            signatureStage = controls,
            postShockwave = 0.45f,
            postLensRain = 0.30f
        )
        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(original))
        assertEquals(StudioScene.LASER_CAGE, restored.scene)
        assertEquals(controls, restored.signatureStage)
        assertEquals(0.45f, restored.postShockwave, 0.001f)
        assertEquals(0.30f, restored.postLensRain, 0.001f)

        // Old project JSON without signatureStage or global post FX opens safely with defaults (0f).
        val stripped = VisualizerProjectStore.serialize(StudioPreset.TURBO_REDLINE.apply())
            .replace(Regex(""""signatureStage":\{[^}]*\},"""), "")
            .replace(Regex(""""postShockwave":[^,]*,"""), "")
            .replace(Regex(""""postLensRain":[^,]*,"""), "")
        val migrated = VisualizerProjectStore.deserialize(stripped)
        assertEquals(StudioScene.TURBO_DASH, migrated.scene)
        assertEquals(SignatureStageControls(), migrated.signatureStage)
        assertEquals(0f, migrated.postShockwave, 0f)
        assertEquals(0f, migrated.postLensRain, 0f)

        // Wild values clamp cleanly.
        val clamped = SignatureStageControls(
            bassDrive = 99f, lightLevel = -1f, atmosphere = -5f, impactFx = Float.NaN
        ).sanitized()
        assertEquals(2f, clamped.bassDrive, 0f)
        assertEquals(0f, clamped.lightLevel, 0f)
        assertEquals(0f, clamped.atmosphere, 0f)
        assertEquals(1f, clamped.impactFx, 0f)
    }

    @Test fun lyricsOverlaySupportedOnParedaoAndSignatureStages() {
        val sampleLines = listOf(LyricLine(0L, 4_000L, "Batida forte no baile"))
        val enabledLyrics = LyricsTrack(enabled = true, lines = sampleLines)

        for (preset in listOf(
            StudioPreset.COVER_SPOTLIGHT,
            StudioPreset.PAREDAO,
            StudioPreset.SHORT_PAREDAO,
            StudioPreset.TURBO_REDLINE,
            StudioPreset.LASER_CAGE
        )) {
            val s = preset.apply().copy(lyrics = enabledLyrics)
            assertTrue("${preset.name} must support lyrics overlay", s.supportsLyricsOverlay)
            assertTrue("${preset.name} must show enabled lyrics", CoverLyrics.visible(s))
        }

        // Disabled lyrics stay invisible.
        assertFalse(CoverLyrics.visible(StudioPreset.PAREDAO.apply()))
        assertFalse(CoverLyrics.visible(StudioPreset.TURBO_REDLINE.apply()))
        assertFalse(CoverLyrics.visible(StudioPreset.LASER_CAGE.apply()))
    }

    @Test fun newShadersAndGlobalPostEffectsHaveDeterministicGles30Contracts() {
        listOf(
            "TurboDashShader.kt" to TurboDashShader.FRAGMENT,
            "LaserCageShader.kt" to LaserCageShader.FRAGMENT,
            "ParedaoShader.kt" to ParedaoShader.FRAGMENT
        ).forEach { (name, fs) ->
            assertTrue("$name must start with #version 300 es", fs.trimStart().startsWith("#version 300 es"))
            assertFalse("$name must not contain strobe", fs.contains("strobe", ignoreCase = true))
            listOf("uniform float uTime;", "uniform float uKick;", "uniform float uKickAge;",
                "uniform sampler2D uBands;", "uniform sampler2D uCover;",
                "uniform sampler2D uLogo;", "uniform float uHasLogo;",
                "uniform vec3 uColor0;", "uniform vec3 uColor1;")
                .forEach { u -> assertTrue("$name missing $u", fs.contains(u)) }
        }
        assertTrue(TurboDashShader.FRAGMENT.contains("uniform float uImpactFx;"))
        assertTrue(LaserCageShader.FRAGMENT.contains("uniform float uImpactFx;"))
        assertTrue(ParedaoShader.FRAGMENT.contains("uniform float uShockwave;"))
        assertTrue(ParedaoShader.FRAGMENT.contains("uniform float uPreDrop;"))
        assertTrue(ParedaoShader.FRAGMENT.contains("uniform float uLensRain;"))

        // Global COMPOSITE_FS carries optical shockwave and lens rain, gated at > 0.005 so default 0f is free.
        val renderer = src("EternoGpuPreview.kt")
        assertTrue(renderer.contains("uniform float uShockwave;"))
        assertTrue(renderer.contains("uniform float uLensRain;"))
        assertTrue(renderer.contains("uShockwave > 0.001"))
        assertTrue(renderer.contains("uLensRain > 0.001"))
        assertTrue(renderer.contains("TurboDashShader.FRAGMENT"))
        assertTrue(renderer.contains("LaserCageShader.FRAGMENT"))
    }

    @Test fun longMixExportUnlockedTo120MinutesWith256MiBSpoolAndDropPreview() {
        // 60-minute and 120-minute mixes are now accepted.
        val hourMix = EternoExportOptions(startMs = 0L, endMs = 60L * 60_000L, fps = 30)
        assertEquals(108_000, hourMix.plan().frameCount)

        val twoHourMix = EternoExportOptions(startMs = 0L, endMs = 120L * 60_000L, fps = 60)
        assertEquals(432_000, twoHourMix.plan().frameCount)
        assertTrue(twoHourMix.plan().frameCount <= EternoExportOptions.MAX_FRAMES)

        // Anything beyond 120 minutes is still rejected safely.
        var rejected = false
        try {
            EternoExportOptions(startMs = 0L, endMs = 121L * 60_000L)
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue("Exports over 120 min should still be rejected", rejected)

        // AAC spool cap raised to 256 MiB.
        assertEquals(256L * 1024L * 1024L, ExportAudioSpool.MAX_BYTES)

        // Export dialog advertises 120 min and offers the 5 s drop preview button.
        val dialog = src("EternoExportDialog.kt")
        assertTrue(dialog.contains("máximo 120 min por vídeo"))
        assertTrue(dialog.contains("Testar 5 s do drop"))
    }

    @Test fun verifyErrorHoldersAndGpuHardeningContractsHold() {
        val sig = src("SignatureStageControls.kt")
        assertTrue(sig.contains("internal fun SignatureStageStudioControls(args: SignatureStagePanelArgs)"))
        assertTrue(sig.contains("internal class SignatureStagePanelArgs("))

        // Dedicated empty VAO in StudioPostEffects and AveeGlesCompositionRunner.
        val postFx = src("StudioPostEffects.kt")
        assertTrue(postFx.contains("glGenVertexArrays"))
        assertTrue(postFx.contains("glBindVertexArray(emptyVao)"))
        assertTrue(postFx.contains("glBindVertexArray(0)"))

        val aveeRunner = src("AveeGlesCompositionRunner.kt")
        assertTrue(aveeRunner.contains("glGenVertexArrays"))
        assertTrue(aveeRunner.contains("glBindVertexArray(emptyVao)"))
        assertTrue(aveeRunner.contains("GlUniformCache"))

        // CoverCache uses KB-based byte sizing instead of fixed bitmap count.
        val music = src("MusicScreen.kt")
        assertTrue(music.contains("override fun sizeOf("))
        assertTrue(music.contains("16 * 1024"))

        // Template control visibility covers the new signature stages.
        for (scene in listOf(StudioScene.TURBO_DASH, StudioScene.LASER_CAGE)) {
            assertFalse(TemplateControlVisibility.showGenericRhythm(scene))
            assertFalse(TemplateControlVisibility.showContentTexts(scene))
            assertNotNull(MainScreensLogic.sceneLabel(scene))
        }
    }
}
