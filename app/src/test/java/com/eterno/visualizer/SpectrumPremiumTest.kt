package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

/**
 * Spectrum Premium: a new scene on the approved Feline pipeline. The Feline
 * templates stay exactly where they are, with their own shaders.
 */
class SpectrumPremiumTest {
    @Test fun premiumKeepsCreatorIdentityAndOwnsItsVisuals() {
        val current = VisualizerSettings(centerText = "SAULO SONGS",
            centerLogoUri = "content://logo/ss", profileNameImageUri = "content://logo/name",
            backgroundImageUri = "content://bg/skulls")
        val visual = StudioPreset.SPECTRUM_PREMIUM.curatedFor(current)
        assertEquals(StudioScene.SPECTRUM_PREMIUM, visual.scene)
        assertEquals("", visual.templateId)
        assertEquals("SAULO SONGS", visual.centerText)
        assertEquals("content://logo/ss", visual.centerLogoUri)
        assertEquals("content://logo/name", visual.profileNameImageUri)
        assertEquals("content://bg/skulls", visual.backgroundImageUri)
        assertTrue(visual.centerTextEnabled)
        // The shader owns the spectrum, so no stacked warps over it.
        assertTrue(visual.composition.effects.isEmpty())
        assertTrue(visual.composition.elements.isEmpty())
    }

    @Test fun templateIsReachableTheWayTheEditorLooksItUp() {
        val preset = StudioPreset.values().firstOrNull {
            it.apply().scene == StudioScene.SPECTRUM_PREMIUM
        }
        assertEquals(StudioPreset.SPECTRUM_PREMIUM, preset)
        assertEquals(StudioPreset.SPECTRUM_PREMIUM, MainScreensLogic.presetFor(
            StudioScene.SPECTRUM_PREMIUM))
    }

    @Test fun approvedScenesKeepTheirOwnShaders() {
        assertEquals(StudioScene.FELINE, StudioPreset.FELINE.apply().scene)
        assertEquals(StudioScene.FELINE_REBORN, StudioPreset.FELINE_REBORN.apply().scene)
        assertEquals(0.39f, StudioPreset.FELINE.apply().radius, 1e-6f)
        assertFalse(FelineAveeShader.MASK.contains("premiumBars"))
        assertFalse(FelineRebornShader.MASK.contains("premiumBars"))
    }

    @Test fun projectRoundTripKeepsTheNewScene() {
        val restored = VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(StudioPreset.SPECTRUM_PREMIUM.apply()))
        assertEquals(StudioScene.SPECTRUM_PREMIUM, restored.scene)
        assertEquals(StudioPreset.SPECTRUM_PREMIUM.apply().radius, restored.radius, 1e-6f)
        assertEquals(StudioPreset.SPECTRUM_PREMIUM.apply().thickness, restored.thickness, 1e-6f)
    }

    @Test fun maskDeclaresEveryUniformTheRendererSets() {
        val mask = SpectrumPremiumShader.MASK
        listOf("uBands", "uLowHist", "uHasLow", "uAspect", "uOffset", "uScale",
            "uEarLevel", "uBeat", "uKick", "uKickAge", "uIntensity", "uMediaSec",
            "uThickness", "uDrop").forEach { name ->
            assertTrue("MASK:$name",
                Regex("uniform \\w+ $name;").containsMatchIn(mask))
        }
        val compose = SpectrumPremiumShader.COMPOSE
        listOf("uMask", "uGlow", "uGlowWide", "uBg", "uAtmos", "uLogoA", "uLogoB",
            "uHasAtmos", "uHasBg", "uHasLogoA", "uHasLogoB", "uLogoBIsText", "uBgMirror",
            "uAspect", "uOffset", "uMaskPixel", "uScale", "uTime", "uMediaSec",
            "uLogoPeriod", "uBeat", "uIntensity", "uKick", "uKickAge", "uRainLevel",
            "uRainPhase", "uWindPhase", "uSmokeLevel", "uLogoScale", "uLogoScaleB",
            "uImpact", "uMotion", "uLayerOpacity", "uSpectrumOpacity", "uThickness",
            "uColor0", "uColor1", "uColor2", "uFlash").forEach { name ->
            assertTrue("COMPOSE:$name",
                Regex("uniform \\w+ $name;").containsMatchIn(compose))
        }
        assertTrue(mask.startsWith("#version 300 es"))
        assertTrue(compose.startsWith("#version 300 es"))
    }

    /**
     * The promise of this scene: normal edges (no ring or frame drawn around the
     * silhouette), a ceiling that lets the bars reach the frame, and no ears
     * borrowed from Feline.
     */
    @Test fun sceneKeepsItsPromiseOfNormalEdgesAndTallBars() {
        val mask = SpectrumPremiumShader.MASK
        assertTrue(mask.contains("capTall"))
        assertTrue(mask.contains("edge * 0.95"))
        assertFalse(mask.contains("uEarMode"))
        assertFalse(mask.contains("uEarA"))
        val compose = SpectrumPremiumShader.COMPOSE
        assertFalse(compose.contains("rim"))
        assertFalse(compose.contains("R * 1.004, r"))
        assertTrue(compose.contains("radial"))
    }
}
