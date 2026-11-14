package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class FelineTemplateContractTest {
    @Test fun felineKeepsCreatorIdentityAndUsesNoStackedDistortion() {
        val current = VisualizerSettings(centerText = "SAULO SONGS",
            centerLogoUri = "content://logo/ss", profileNameImageUri = "content://logo/name",
            backgroundImageUri = "content://bg/skulls")
        val visual = StudioPreset.FELINE.curatedFor(current)
        assertEquals(StudioScene.FELINE, visual.scene)
        assertEquals("", visual.templateId)
        assertEquals("SAULO SONGS", visual.centerText)
        assertEquals("content://logo/ss", visual.centerLogoUri)
        assertEquals("content://logo/name", visual.profileNameImageUri)
        assertEquals("content://bg/skulls", visual.backgroundImageUri)
        assertTrue(visual.centerTextEnabled)
        // The removed templates broke because of stacked full-screen warps.
        assertTrue(visual.composition.effects.isEmpty())
        assertTrue(visual.composition.elements.isEmpty())
    }

    @Test fun backgroundImageSurvivesProjectRoundTrip() {
        val source = StudioPreset.FELINE.curatedFor(
            VisualizerSettings(backgroundImageUri = "content://bg/1"))
        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(source))
        assertEquals("content://bg/1", restored.backgroundImageUri)
        assertEquals(StudioScene.FELINE, restored.scene)
    }

    @Test fun logoSizesImpactAndMotionArePersisted() {
        val source = StudioPreset.FELINE.curatedFor(VisualizerSettings()).copy(
            crimson = CrimsonControls(logoScale = .7f, secondLogoScale = 1.4f,
                kickRippleLevel = 1.8f, motionLevel = .3f))
        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(source))
        assertEquals(.7f, restored.crimson.logoScale, 1e-4f)
        assertEquals(1.4f, restored.crimson.secondLogoScale, 1e-4f)
        assertEquals(1.8f, restored.crimson.kickRippleLevel, 1e-4f)
        assertEquals(.3f, restored.crimson.motionLevel, 1e-4f)
        assertEquals(1.7f, CrimsonControls(secondLogoScale = 9f).sanitized().secondLogoScale, 0f)
    }

    @Test fun projectsSavedWithRemovedTemplatesOpenInFeline() {
        val json = org.json.JSONObject(VisualizerProjectStore.serialize(
            VisualizerSettings(centerText = "Antigo", scene = StudioScene.AURORA_DREAM)))
            .put("templateId", "KALEIDO_BLOOM").toString()
        val restored = VisualizerProjectStore.deserialize(json)
        assertEquals(StudioScene.FELINE, restored.scene)
        assertEquals("Antigo", restored.centerText)
        assertTrue(restored.composition.effects.isEmpty())
    }

    @Test fun shaderDeclaresEveryUniformTheRendererSets() {
        val names = listOf("uBands", "uBg", "uLogoA", "uLogoB", "uHasBg", "uHasLogoA",
            "uHasLogoB", "uAspect", "uOffset", "uScale", "uTime", "uMediaSec", "uLogoPeriod",
            "uBass", "uKick", "uKickAge", "uEarLevel", "uRainLevel", "uSmokeLevel",
            "uLogoScale", "uLogoScaleB", "uImpact", "uMotion", "uIntensity", "uLow", "uHasLow", "uBeat", "uLogoBIsText", "uLayerOpacity", "uSpectrumOpacity", "uColor0", "uColor1", "uColor2")
        for (name in names) assertTrue(name, Regex("uniform \\w+ $name;")
            .containsMatchIn(FelineAveeShader.FRAGMENT))
        assertTrue(FelineAveeShader.FRAGMENT.startsWith("#version 300 es"))
    }
}
