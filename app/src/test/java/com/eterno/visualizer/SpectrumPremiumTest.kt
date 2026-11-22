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
            "uMist", "uColor0", "uColor1", "uColor2", "uFlash").forEach { name ->
            assertTrue("COMPOSE:$name",
                Regex("uniform \\w+ $name;").containsMatchIn(compose))
        }
        assertTrue(mask.startsWith("#version 300 es"))
        assertTrue(compose.startsWith("#version 300 es"))
    }

    /**
     * The promise of this scene, after the founder's Redmi test: one round
     * circle like Feline's, the spectrum as a continuous ring drawn behind it,
     * no ears, no blades and no sliced 64-bar wall.
     */
    @Test fun sceneIsOneCleanCircleWithTheRingBehindIt() {
        val mask = SpectrumPremiumShader.MASK
        // One disc, nothing else owns the silhouette.
        assertTrue(mask.contains("float body = smoothstep(R + aa, R - aa, r);"))
        // Fine lines, not chunky bars: no blades, no 64-slot slicing, no ears.
        assertFalse(mask.contains("float blade("))
        assertFalse(mask.contains("bu * 64.0"))
        assertFalse(mask.contains("uEarStyle"))
        assertFalse(mask.contains("bandSmooth(0.055"))
        assertTrue(mask.contains("const float N = 160.0;"))
        assertTrue(mask.contains("float line = 1.0 - smoothstep(lineW"))
        assertTrue(mask.contains("bandSmooth(cu)"))
        // The lines start at the disc edge and the disc is drawn over them.
        assertTrue(mask.contains("smoothstep(R - 0.010 * R, R + 0.004 * R, r)"))
        assertTrue(mask.contains("body = max(body, lineBody);"))
        val compose = SpectrumPremiumShader.COMPOSE
        // The circle gets one clean rim, and the ring is colored by its radius.
        assertTrue(compose.contains("float rim = exp("))
        assertTrue(compose.contains("float bandT = clamp((r - R)"))
        assertTrue(compose.contains("mistPuff"))
        assertTrue(compose.contains("uMist"))
    }

    /**
     * Founder's note after the Redmi test: on a strong kick the ring stayed
     * low and polite. The hit now drives every line at once, the reach opens
     * up to the top, and any sound at all keeps a tremble going.
     */
    @Test fun barsPunchWithTheHitAndNeverFreeze() {
        val mask = SpectrumPremiumShader.MASK
        // The kick and the beat slam the whole ring outward.
        assertTrue(mask.contains("0.62 * clamp(uKick"))
        assertTrue(mask.contains("0.58 * clamp(uBeat"))
        // Reach is no longer a quarter of the circle on a strong hit.
        assertTrue(mask.contains("1.25 * lvl * h * shoulder"))
        assertTrue(mask.contains("0.70 * lvl * punch * shoulder"))
        // Each line trembles on its own clock, and a nearly silent passage still
        // moves a little instead of freezing.
        assertTrue(mask.contains("float tremble = sin("))
        assertTrue(mask.contains("float shake = (0.018 + 0.090 * punch)"))
        assertTrue(mask.contains("smoothstep(0.006, 0.090, hv)"))
        // The .viz floor: silence reads almost empty, never a full ring.
        assertTrue(mask.contains("float reach = 0.020 +"))
        // Brightness follows height, so a loud line burns instead of staying gray.
        assertTrue(mask.contains("float grade = clamp(0.55 + 0.75 * h"))
    }
}
