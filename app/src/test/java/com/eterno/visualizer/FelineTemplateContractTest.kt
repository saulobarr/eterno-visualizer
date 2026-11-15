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

    @Test fun bothShapesHaveASoftCeilingInsideTheFrame() {
        listOf(FelineAveeShader.MASK, FelineAveeShader.MASK_LIQUID).forEach {
            assertTrue(it.contains("float capTop("))
            assertTrue(it.contains("top = capTop("))
        }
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

    @Test fun everyPassDeclaresTheUniformsTheRendererSets() {
        val passes = mapOf(
            "MASK" to (FelineAveeShader.MASK to listOf("uLowHist", "uBands", "uHasLow", "uAspect",
                "uOffset", "uScale", "uEarLevel", "uBeat")),
            "COMPOSE" to (FelineAveeShader.COMPOSE to listOf("uMask", "uGlow", "uBg", "uLogoA",
                "uLogoB", "uHasBg", "uHasLogoA", "uHasLogoB", "uLogoBIsText", "uAspect", "uOffset",
                "uMaskPixel", "uScale", "uTime", "uMediaSec", "uLogoPeriod", "uBeat", "uIntensity",
                "uKick", "uKickAge", "uRainLevel", "uSmokeLevel", "uLogoScale", "uLogoScaleB",
                "uImpact", "uMotion", "uLayerOpacity", "uSpectrumOpacity", "uColor0", "uColor1",
                "uColor2")),
            "POST" to (FelineAveeShader.POST to listOf("uScene", "uAspect", "uMediaSec", "uBeat",
                "uKick", "uKickAge", "uShakeAmp", "uShakeRot", "uShakeSmooth", "uZoomAmp",
                "uImpact", "uMotion", "uTime")))
        for ((pass, pair) in passes) {
            val (source, names) = pair
            assertTrue(pass, source.startsWith("#version 300 es"))
            assertTrue("$pass has the integer hash", source.contains("uint hashU"))
            for (name in names) assertTrue("$pass:$name", Regex("uniform \\w+ $name;")
                .containsMatchIn(source))
        }
    }

    @Test fun phonkPulseIsItsOwnTemplateOnTheSharedPipeline() {
        val visual = StudioPreset.PHONK_PULSE.curatedFor(VisualizerSettings(
            centerText = "SAULO", centerLogoUri = "content://logo/1"))
        assertEquals(StudioScene.PHONK_PULSE, visual.scene)
        assertEquals("content://logo/1", visual.centerLogoUri)
        assertTrue(visual.composition.effects.isEmpty())
        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(visual))
        assertEquals(StudioScene.PHONK_PULSE, restored.scene)
        val mask = FelineAveeShader.MASK_LIQUID
        assertTrue(mask.startsWith("#version 300 es"))
        for (name in listOf("uLowHist", "uHasLow", "uBands", "uAspect", "uOffset", "uScale",
                "uEarLevel", "uBeat", "uKick", "uKickAge", "uIntensity"))
            assertTrue("MASK_LIQUID:$name", Regex("uniform \\w+ $name;").containsMatchIn(mask))
    }
}
