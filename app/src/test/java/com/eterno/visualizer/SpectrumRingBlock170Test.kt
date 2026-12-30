package com.eterno.visualizer

import androidx.compose.ui.graphics.Color
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Block 70 (1.70.0-spectrum): Spectrum Circular, AveePlayer-style.
 * The founder reported the Spectrum tab stacking bars over bars ("barras e
 * bars ao mesmo tempo"), including Saulo Songs and Feline Reborn. Root
 * cause: the Reborn mask drew dense radial bars + an inner echo spectrum +
 * a peak line + four ear layers at once, and Saulo Songs was built on it.
 * Now: one clean mirrored bar ring scene, Saulo Songs redesigned on it,
 * Reborn without echo/ears over its bars, classic bars mirrored and thin.
 */
class SpectrumRingBlock170Test {
    private fun src(name: String) =
        (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
            ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    @Test fun sauloSongsIsCleanRingWithChannelIdentity() {
        val saulo = StudioPreset.SAULO_SONGS.apply()
        assertEquals(StudioScene.SPECTRUM_RING, saulo.scene)
        assertTrue(saulo.isSpectrumRing)
        assertEquals(SpectrumRingSeries.SAULO, saulo.spectrumRing.series)
        assertEquals(SpectrumRingCenter.DISCO, saulo.spectrumRing.centerMode)
        assertEquals(72, saulo.spectrumRing.barCount)
        assertEquals(Color.White, saulo.spectrumRing.resolvedPrimary())
        assertEquals(Color(0xFFFF2236), saulo.spectrumRing.resolvedTip())
        assertTrue(saulo.spectrumRing.mirrored)
        assertFalse(saulo.spectrumRing.peakDots)
        assertEquals(0f, saulo.beatFlash, 0f)
        assertEquals(0f, saulo.flashStrength, 0f)
        assertFalse(saulo.impactFrames)
        assertEquals(MainScreensLogic.CreateCategory.SPECTRUM,
            MainScreensLogic.categoryOf(StudioPreset.SAULO_SONGS))
    }

    @Test fun circularPresetsFormatsGalleryAndSearch() {
        val long = StudioPreset.SPECTRUM_RING
        val short = StudioPreset.SHORT_SPECTRUM_RING
        assertEquals(StudioScene.SPECTRUM_RING, long.apply().scene)
        assertEquals(ExportSize.LANDSCAPE_1080, long.apply().exportSize)
        assertEquals(ExportSize.PORTRAIT_1080, short.apply().exportSize)
        // Fixed formats survive curation; controls survive format switches.
        val custom = long.apply().copy(
            spectrumRing = SpectrumRingControls(barCount = 96, glow = 1.2f))
        val switched = short.curatedFor(custom)
        assertEquals(ExportSize.PORTRAIT_1080, switched.exportSize)
        assertEquals(96, switched.spectrumRing.barCount)
        assertEquals(1.2f, switched.spectrumRing.glow, 0f)
        assertTrue(long in MainScreensLogic.gallery)
        assertTrue(short in MainScreensLogic.gallery)
        assertTrue(long in MainScreensLogic.searchTemplates("aveeplayer"))
        assertTrue(short in MainScreensLogic.searchTemplates("spectrum circular"))
        assertEquals(StudioPreset.SPECTRUM_RING,
            MainScreensLogic.presetFor(StudioScene.SPECTRUM_RING))
    }

    @Test fun controlsSanitizeAndPersist() {
        val bad = SpectrumRingControls(
            series = SpectrumRingSeries.CUSTOM, barCount = 999,
            barThickness = Float.NaN, barLength = 9f, circleSize = 0f,
            glow = -1f, particles = 9f, bassPunch = Float.POSITIVE_INFINITY,
            customPrimaryHex = "nope", customSupportHex = "#00FFAA").sanitized()
        assertEquals(128, bad.barCount)
        assertEquals(0.42f, bad.barThickness, 0f)
        assertEquals(1.8f, bad.barLength, 0f)
        assertEquals(0.55f, bad.circleSize, 0f)
        assertEquals(0f, bad.glow, 0f)
        assertEquals(1.6f, bad.particles, 0f)
        assertEquals(1f, bad.bassPunch, 0f)
        assertEquals(SpectrumRingSeries.CUSTOM.primary, bad.resolvedPrimary())
        assertEquals(Color(0xFF00FFAA), bad.resolvedSupport())

        val original = StudioPreset.SPECTRUM_RING.apply().copy(spectrumRing = bad)
        val restored = VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(original))
        assertEquals(bad, restored.spectrumRing)
        assertEquals(StudioScene.SPECTRUM_RING, restored.scene)
    }

    @Test fun oldProjectsOpenAndOldSauloMigrates() {
        // A pre-1.70 project has no spectrumRing object: defaults apply.
        val oldJson = VisualizerProjectStore.serialize(
            StudioPreset.FELINE_REBORN.apply())
        val old = VisualizerProjectStore.deserialize(oldJson)
        assertEquals(StudioScene.FELINE_REBORN, old.scene)
        assertEquals(SpectrumRingControls(), old.spectrumRing)

        // An old Saulo Songs project (saved on Feline Reborn) opens on the
        // new ring, keeping name, logos, background and bar choices.
        val legacy = StudioPreset.FELINE_REBORN.apply().copy(
            templateId = StudioPreset.SAULO_SONGS.name,
            centerText = "SAULO SONGS", barCount = 88, thickness = 0.6f,
            radius = 0.43f, songTitle = "Minha música")
        val migrated = VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(legacy))
        assertEquals(StudioScene.SPECTRUM_RING, migrated.scene)
        assertEquals(SpectrumRingSeries.SAULO, migrated.spectrumRing.series)
        assertEquals(88, migrated.spectrumRing.barCount)
        assertEquals("Minha música", migrated.songTitle)
        assertEquals("SAULO SONGS", migrated.centerText)
        assertEquals(0f, migrated.beatFlash, 0f)
    }

    @Test fun layoutKeepsRingInsideFrameBothFormats() {
        for (portrait in listOf(true, false)) {
            for (size in listOf(0.55f, 1f, 1.45f)) {
                val r = SpectrumRingLayout.radius(portrait, size)
                val reach = SpectrumRingLayout.maxReach(portrait, size)
                assertTrue(r > 0.15f)
                assertTrue(reach > 0.15f)
                assertTrue(r + reach <= 0.97f)
            }
        }
        // 9:16 disc sits above centre, clear of the caption zone.
        assertTrue(SpectrumRingLayout.centerY(true) > SpectrumRingLayout.centerY(false))
    }

    @Test fun shaderIsOneBarSystemWithFallbackAndNoFlash() {
        val shader = src("SpectrumRingShader.kt")
        assertTrue(shader.contains("#version 300 es"))
        // One capsule-SDF bar system, mirrored, rounded tips.
        assertTrue(shader.contains("uMirrored"))
        assertTrue(shader.contains("length(vec2(dx, dy)) - halfW"))
        assertFalse(shader.contains("uFlash"))
        assertFalse(shader.lowercase().contains("strobe"))
        val renderer = src("EternoGpuPreview.kt")
        assertTrue(renderer.contains("drawSpectrumRing(s)"))
        assertTrue(renderer.contains("link:SPECTRUM_RING"))
        // Generic spectrum/particles layers never stack over the ring.
        assertTrue(renderer.contains("s.isSpectrumRing) &&"))
        // Panel: one holder parameter, no giant composable.
        val panel = src("SpectrumRingStudioControls.kt")
        assertTrue(panel.contains("fun SpectrumRingStudioControls(args: SpectrumRingPanelArgs)"))
        assertTrue(panel.contains("Quantidade de barras"))
        assertTrue(panel.contains("Espessura das barras"))
        assertTrue(panel.contains("Tamanho do círculo"))
        // Inert generic groups hidden for the ring scene.
        assertTrue(TemplateControlVisibility.isCoverOrParedao(StudioScene.SPECTRUM_RING))
        assertFalse(TemplateControlVisibility.showGenericRhythm(StudioScene.SPECTRUM_RING))
    }

    @Test fun rebornNoLongerStacksEchoAndEarsOverBars() {
        val reborn = src("FelineRebornShader.kt")
        assertFalse(reborn.contains("Inner echo"))
        assertFalse(reborn.contains("earShape"))
        // Feline keeps its ears: they are that template's identity.
        assertTrue(src("FelineAveeShader.kt").contains("earShape"))
        // Classic bars: mirrored reading, thin with a gap from the ring.
        val renderer = src("EternoGpuPreview.kt")
        assertTrue(renderer.contains("mirrored reading (lows meet at the top"))
        assertTrue(renderer.contains("thickness * .58f"))
    }

    @Test fun diagAnnotationChannel() {
        println("::error::DIAG spectrum ring test ran")
        System.err.println("::error::DIAG spectrum ring test ran err")
    }

    @Test fun versionIs1700Spectrum213() {
        val gradle = (File("app/build.gradle.kts").takeIf { it.exists() }
            ?: File("build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 213"))
        assertTrue(gradle.contains("versionName = \"1.70.0-spectrum\""))
    }
}
