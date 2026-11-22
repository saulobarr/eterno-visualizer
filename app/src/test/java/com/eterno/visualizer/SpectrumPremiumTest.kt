package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

/**
 * Spectrum Premium: a clean scene on the approved Feline pipeline. The Feline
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

    /** The mist is part of the project, not just of the session. */
    @Test fun mistRoundTrip() {
        val custom = StudioPreset.SPECTRUM_PREMIUM.apply().copy(premiumMist = .25f)
        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(custom))
        assertEquals(.25f, restored.premiumMist, 1e-6f)
        assertTrue(StudioPreset.SPECTRUM_PREMIUM.apply().premiumMist > 0f)
    }

    @Test fun maskDeclaresEveryUniformTheRendererSets() {
        val mask = SpectrumPremiumShader.MASK
        listOf("uBands", "uLowHist", "uHasLow", "uAspect", "uOffset", "uScale", "uEarLevel",
            "uBeat", "uKick", "uKickAge", "uIntensity", "uMediaSec", "uThickness",
            "uDrop").forEach { name ->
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
            "uMist", "uColor0", "uColor1", "uColor2", "uFlash").forEach { name ->
            assertTrue("COMPOSE:$name",
                Regex("uniform \\w+ $name;").containsMatchIn(compose))
        }
        assertTrue(mask.startsWith("#version 300 es"))
        assertTrue(compose.startsWith("#version 300 es"))
    }

    /**
     * The founder's note on the Redmi: the hairline ring read as a second circle
     * around the head, so the scene is one head and exactly two ears — no ring,
     * no chunky bars, no blades.
     */
    @Test fun sceneIsOneHeadWithExactlyTwoEars() {
        val mask = SpectrumPremiumShader.MASK
        // One disc, nothing else owns the silhouette.
        assertTrue(mask.contains("float body = smoothstep(R + aa, R - aa, r);"))
        // One shape function, called twice from the mirrored x: two ears.
        assertTrue(mask.contains("float earShape(vec2 q"))
        assertEquals(2, mask.split("earShape(").size - 1)
        assertEquals(1, mask.split("earShape(vec2(ax, p.y)").size - 1)
        assertEquals(1, mask.split("body = max(body, ear);").size - 1)
        // No ring, no sliced bars, no old blade helper.
        assertFalse(mask.contains("const float N = 160.0;"))
        assertFalse(mask.contains("float blade("))
        assertFalse(mask.contains("uEarStyle"))
        // The ears lean outward as they rise, and the tip never leaves the frame.
        assertTrue(mask.contains("float xc = baseX + lean * (0.25 * s + 0.75 * s * s);"))
        assertTrue(mask.contains("float room = max(0.955 - uOffset.y - baseY, 0.0);"))
        val compose = SpectrumPremiumShader.COMPOSE
        // The circle gets one clean rim and the mist keeps crossing in front.
        assertTrue(compose.contains("float rim = exp("))
        assertTrue(compose.contains("mistPuff"))
        assertTrue(compose.contains("uMist"))
    }

    /**
     * Founder's note on the Redmi: the scene was still too weak. The ears now
     * obey the hit — a strong kick or beat lifts them to the top of the frame —
     * and a quiet passage leaves no ear at all, not a polite nub.
     */
    @Test fun earsRiseOnTheHitAndVanishInSilence() {
        val mask = SpectrumPremiumShader.MASK
        // The kick and the beat are the lift; the intensity only helps.
        assertTrue(mask.contains("0.55 * clamp(uKick"))
        assertTrue(mask.contains("0.55 * clamp(uBeat"))
        assertTrue(mask.contains("0.20 * clamp(uIntensity"))
        assertTrue(mask.contains("float drive = clamp(refLevel(row) + 0.55 * hit"))
        // Under 0.10 the ears are gone: silence reads as silence.
        assertTrue(mask.contains("float f = pow(clamp((drive - 0.10) / 0.90"))
        assertTrue(mask.contains("float len = min(1.70 * R * lvl * f"))
        // Width follows the length, so a loud ear is a solid ear, never a blade.
        assertTrue(mask.contains("float wid = clamp(len * (0.46 + 0.20"))
        // Brightness follows the hit and climbs to the tip; the root stays dark.
        assertTrue(mask.contains("float grade = clamp(0.40 + 1.10 * f"))
        assertTrue(mask.contains("float outside = smoothstep(0.86 * R, 1.02 * R, r);"))
        assertTrue(mask.contains("light = max(light, ear * outside *"))
        // Two tips, two warm points.
        assertTrue(mask.contains("vec2 tip = vec2(baseX + lean, baseY + len);"))
    }

    /**
     * Fidelity with the reference: the .viz bars read the Avee low table
     * (52.5-276 Hz, 96 bars, tilt and smoothing baked in) and it is stacked in
     * four captures at 100, 131, 151 and 200 ms. The ears read that same table,
     * one capture per layer, and fall back to the log bands only when the cache
     * has no history.
     */
    @Test fun earsReadTheReferenceLowTableInFourCaptures() {
        val mask = SpectrumPremiumShader.MASK
        assertTrue(mask.contains("float lowBar(float x, float row)"))
        assertTrue(mask.contains("95.0 / 96.0"))
        assertTrue(mask.contains("0.30 * lowBar(0.05, row)"))
        assertTrue(mask.contains("float refLevel(float row)"))
        assertTrue(mask.contains("return uHasLow > 0.5 ? lowE(row) : fallbackE();"))
        assertTrue(mask.contains("float fallbackE()"))
        // Four layers, one per capture, drawn as live ear plus three ghosts.
        assertTrue(mask.contains("for (int l = 0; l < 4; l++)"))
        assertTrue(mask.contains("float row = (float(l) + 0.5) / 4.0;"))
        assertTrue(mask.contains("float gain = l == 0 ? 1.0"))
    }
}
