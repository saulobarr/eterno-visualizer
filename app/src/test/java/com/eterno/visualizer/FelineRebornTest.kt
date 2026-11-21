package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

/**
 * Feline Reborn (item 636): a new scene on the Feline pipeline. The approved
 * Feline template must stay exactly where it was, with its own shaders.
 */
class FelineRebornTest {
    @Test fun reviveKeepsCreatorIdentityAndDoesNotTouchFeline() {
        val current = VisualizerSettings(centerText = "SAULO SONGS",
            centerLogoUri = "content://logo/ss", profileNameImageUri = "content://logo/name",
            backgroundImageUri = "content://bg/skulls")
        val visual = StudioPreset.FELINE_REBORN.curatedFor(current)
        assertEquals(StudioScene.FELINE_REBORN, visual.scene)
        assertEquals("", visual.templateId)
        assertEquals("SAULO SONGS", visual.centerText)
        assertEquals("content://logo/ss", visual.centerLogoUri)
        assertEquals("content://logo/name", visual.profileNameImageUri)
        assertEquals("content://bg/skulls", visual.backgroundImageUri)
        assertTrue(visual.centerTextEnabled)
        // Same rule as Feline: the shader owns the visuals, no stacked warps.
        assertTrue(visual.composition.effects.isEmpty())
        assertTrue(visual.composition.elements.isEmpty())
    }

    @Test fun originalFelineRemainsItsOwnTemplate() {
        assertEquals(StudioScene.FELINE, StudioPreset.FELINE.apply().scene)
        assertEquals(StudioScene.FELINE, StudioPreset.FELINE.curatedFor(VisualizerSettings()).scene)
        assertTrue(FelineAveeShader.MASK.contains("uEarMode"))
    }

    @Test fun logoAndNameAreSeparateSwitchesThatSurviveTheProject() {
        // Defaults keep every existing project unchanged: both identity parts on.
        val defaults = VisualizerSettings()
        assertTrue(defaults.centerLogoEnabled)
        assertTrue(defaults.centerNameTextEnabled)

        val onlyLogo = defaults.copy(centerNameTextEnabled = false)
        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(onlyLogo))
        assertFalse(restored.centerNameTextEnabled)
        assertTrue(restored.centerLogoEnabled)
        assertTrue(restored.centerTextEnabled)

        val onlyText = defaults.copy(centerLogoEnabled = false)
        val restoredText = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(onlyText))
        assertFalse(restoredText.centerLogoEnabled)
        assertTrue(restoredText.centerNameTextEnabled)
    }

    @Test fun projectRoundTripKeepsTheNewScene() {
        val restored = VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(StudioPreset.FELINE_REBORN.apply()))
        assertEquals(StudioScene.FELINE_REBORN, restored.scene)
        assertEquals(StudioPreset.FELINE_REBORN.apply().radius, restored.radius, 1e-6f)
    }

    @Test fun everyRebornPassDeclaresTheUniformsTheRendererSets() {
        val mask = FelineRebornShader.MASK
        listOf("uLowHist", "uHasLow", "uBands", "uAspect", "uOffset", "uScale", "uEarLevel",
            "uBeat", "uKick", "uKickAge", "uIntensity", "uMediaSec", "uThickness", "uEarMode",
            "uEarA", "uEarB").forEach { name ->
            assertTrue("MASK:$name",
                Regex("uniform \\w+ $name(\\[\\d+\\])?;").containsMatchIn(mask))
        }
        val compose = FelineRebornShader.COMPOSE
        listOf("uMask", "uGlow", "uGlowWide", "uBg", "uAtmos", "uLogoA", "uLogoB", "uHasAtmos",
            "uHasBg", "uHasLogoA", "uHasLogoB", "uLogoBIsText", "uBgMirror", "uAspect", "uOffset",
            "uMaskPixel", "uScale", "uTime", "uMediaSec", "uLogoPeriod", "uBeat", "uIntensity",
            "uKick", "uKickAge", "uRainLevel", "uRainPhase", "uWindPhase", "uSmokeLevel",
            "uLogoScale", "uLogoScaleB", "uImpact", "uMotion", "uLayerOpacity", "uSpectrumOpacity",
            "uThickness", "uColor0", "uColor1", "uColor2", "uFlash").forEach { name ->
            assertTrue("COMPOSE:$name",
                Regex("uniform \\w+ $name;").containsMatchIn(compose))
        }
        assertTrue(mask.startsWith("#version 300 es"))
        assertTrue(compose.startsWith("#version 300 es"))
    }

    @Test fun rebornKeepsTheSoftCeilingAndSharesFelinesBeatPost() {
        listOf(FelineRebornShader.MASK).forEach {
            assertTrue(it.contains("float capTop("))
            assertTrue(it.contains("top = capTop("))
        }
        // One beat post for both scenes: no duplicated camera/impact logic.
        assertTrue(FelineAveeShader.POST.contains("uImpactFrame"))
        assertTrue(FelineAveeShader.POST.contains("uSplit"))
    }

    @Test fun spectrumStylesNoLongerOfferTheRemovedAveeStyle() {
        assertTrue(SpectrumStyle.values().none { it.name == "AVEE" })
        assertEquals(listOf("LINEAR", "MIRROR", "CIRCULAR", "RING", "WAVE", "ORBIT"),
            SpectrumStyle.values().map { it.name })
    }
}
