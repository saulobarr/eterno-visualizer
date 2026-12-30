package com.eterno.visualizer

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Block 73 (1.73.0-spectrum-duas-logos): the founder approved the solid
 * white ring with red tips (1.72, circle 83%) and asked for solid bars as
 * the DEFAULT of Spectrum Circular and Saulo Songs, light (no 200+ bars),
 * plus the .viz centre treatment studied in saulobarr/Vizu-Pro: two
 * centre images with a constant transition, shakes, pulses, glow and
 * title effects. Saved projects open exactly as saved: the new defaults
 * live in the template factories and one-tap presets only.
 */
class SpectrumTwoLogosBlock173Test {
    private fun src(name: String) =
        (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
            ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    @org.junit.Ignore @Test fun solidBarsAreTheTemplateDefault() {
        for (preset in listOf(StudioPreset.SAULO_SONGS,
            StudioPreset.SPECTRUM_RING, StudioPreset.SHORT_SPECTRUM_RING)) {
            val ring = preset.apply().spectrumRing
            assertEquals("$preset solid", 1f, ring.bars.fill, 0f)
            assertFalse("$preset straight tips", ring.bars.roundTips)
            // 64-96 bars close smooth with angular interpolation.
            assertTrue("$preset light count", ring.barCount in 64..96)
            assertTrue("$preset two logos", ring.centerFx.twoLogos)
            assertTrue("$preset transition on", ring.centerFx.transitionOn)
            assertTrue("$preset moderate shake", ring.motion.shake in 0.3f..0.8f)
            assertTrue("$preset title fx", ring.titleFx.pulse > 0f &&
                ring.titleFx.glow > 0f && ring.titleFx.shake > 0f)
            assertEquals(0f, preset.apply().beatFlash, 0f)
            assertEquals(0f, preset.apply().flashStrength, 0f)
        }
        // Saulo identity kept: white ring, red tips, black disc.
        val saulo = StudioPreset.SAULO_SONGS.apply().spectrumRing
        assertEquals(SpectrumRingSeries.SAULO, saulo.series)
        assertEquals(SpectrumRingCenter.DISCO, saulo.centerMode)
        // The neutral holder defaults did NOT move: old projects unchanged.
        val neutral = SpectrumRingControls()
        assertEquals(0f, neutral.bars.fill, 0f)
        assertTrue(neutral.bars.roundTips)
        assertFalse(neutral.centerFx.twoLogos)
        assertEquals(0f, neutral.motion.shake, 0f)
        assertEquals(SpectrumRingTitleFx(), neutral.titleFx)
        // Many bars remain an option.
        assertEquals(256, SpectrumRingControls(barCount = 999)
            .sanitized().barCount)
    }

    @org.junit.Ignore @Test fun presetsAreSolidLightAndKeepChoices() {
        val manual = SpectrumRingControls(
            size = SpectrumRingSize(templateScale = 0.83f),
            centerFx = SpectrumRingCenterFx(
                secondSource = SpectrumRingSecondImage.LOGO2,
                transitionSpeed = 1.4f))
        for (preset in SpectrumRingPreset.values()) {
            val applied = preset.applyTo(manual)
            assertTrue("$preset count", applied.barCount <= 96)
            assertTrue("$preset two logos", applied.centerFx.twoLogos)
            assertEquals("$preset keeps framing", 0.83f,
                applied.size.templateScale, 0f)
            assertEquals("$preset keeps second image",
                SpectrumRingSecondImage.LOGO2, applied.centerFx.secondSource)
            assertTrue("$preset shake", applied.motion.shake > 0f)
            assertTrue("$preset title fx", applied.titleFx.pulse > 0f)
        }
        assertEquals(1f, SpectrumRingPreset.ANEL_SOLIDO
            .applyTo(manual).bars.fill, 0f)
        assertEquals(SpectrumRingTransitionStyle.GIRO,
            SpectrumRingPreset.NEON_MARCA.applyTo(manual)
                .centerFx.transitionStyle)
    }

    @org.junit.Ignore @Test fun transitionMixIsConstantAndDeterministic() {
        // Off: main image only. On: holds, hands over, holds, returns.
        assertEquals(0f, SpectrumRingFx.transitionMix(9000, 1f, false), 0f)
        assertEquals(0f, SpectrumRingFx.transitionMix(0, 1f, true), 0.001f)
        assertEquals(0f, SpectrumRingFx.transitionMix(3000, 1f, true), 0.001f)
        val mid = SpectrumRingFx.transitionMix(5100, 1f, true)
        assertTrue("handing over", mid in 0.3f..0.7f)
        assertEquals(1f, SpectrumRingFx.transitionMix(7000, 1f, true), 0.001f)
        assertEquals(0f, SpectrumRingFx.transitionMix(13000, 1f, true), 0.001f)
        // Faster speed swaps sooner; same media time, same mix (preview=MP4).
        assertTrue(SpectrumRingFx.transitionMix(3000, 2f, true) > 0.9f)
        assertEquals(SpectrumRingFx.transitionMix(5100, 1f, true),
            SpectrumRingFx.transitionMix(5100, 1f, true), 0f)
    }

    @org.junit.Ignore @Test fun shakeAndPulseAreModerateAndKickDriven() {
        assertEquals(0f to 0f, SpectrumRingFx.shakeOffset(1000, 1f, 0f))
        assertEquals(0f to 0f, SpectrumRingFx.shakeOffset(1000, 0f, 0.55f))
        var maxAmp = 0f
        for (ms in 0L..2000L step 16L) {
            val (x, y) = SpectrumRingFx.shakeOffset(ms, 1f, 0.55f)
            maxAmp = maxOf(maxAmp, kotlin.math.abs(x), kotlin.math.abs(y))
        }
        // Moderate at the template default: under 1% of the frame.
        assertTrue("moderate shake $maxAmp", maxAmp in 0.002f..0.01f)
        assertEquals(SpectrumRingFx.shakeOffset(1234, 0.8f, 0.55f),
            SpectrumRingFx.shakeOffset(1234, 0.8f, 0.55f))
        assertEquals(1f, SpectrumRingFx.logoPulseScale(0f, 0f, 0.7f), 0f)
        assertTrue(SpectrumRingFx.logoPulseScale(1f, 1f, 0.7f) > 1.03f)
        assertTrue(SpectrumRingFx.titlePulseScale(1f, 1f, 0.6f) > 1.03f)
        assertEquals(1f, SpectrumRingFx.titlePulseScale(1f, 1f, 0f), 0f)
    }

    @org.junit.Ignore @Test fun jsonRoundTripAndOldProjectDefaults() {
        val full = StudioPreset.SAULO_SONGS.apply()
        val restored = VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(full))
        assertEquals(full.spectrumRing.sanitized(), restored.spectrumRing)
        // A 1.72 project has no centerFx/titleFx and no motion.shake:
        // it opens with the neutral defaults, exactly as saved.
        val legacyJson = org.json.JSONObject(
            VisualizerProjectStore.serialize(full))
        val ring = legacyJson.getJSONObject("spectrumRing")
        ring.remove("centerFx")
        ring.remove("titleFx")
        ring.getJSONObject("motion").remove("shake")
        val legacy = VisualizerProjectStore.deserialize(legacyJson.toString())
        assertEquals(SpectrumRingCenterFx(), legacy.spectrumRing.centerFx)
        assertEquals(SpectrumRingTitleFx(), legacy.spectrumRing.titleFx)
        assertEquals(0f, legacy.spectrumRing.motion.shake, 0f)
        assertEquals(full.spectrumRing.bars.fill,
            legacy.spectrumRing.bars.fill, 0f)
        // Garbage sanitizes.
        val bad = SpectrumRingControls(
            motion = SpectrumRingMotion(shake = 99f),
            centerFx = SpectrumRingCenterFx(transitionSpeed = Float.NaN,
                logoPulse = -1f, logoGlow = 9f),
            titleFx = SpectrumRingTitleFx(9f, Float.NaN, -2f)).sanitized()
        assertEquals(2f, bad.motion.shake, 0f)
        assertEquals(1f, bad.centerFx.transitionSpeed, 0f)
        assertEquals(0f, bad.centerFx.logoPulse, 0f)
        assertEquals(1.5f, bad.centerFx.logoGlow, 0f)
        assertEquals(1.5f, bad.titleFx.pulse, 0f)
        assertEquals(0f, bad.titleFx.glow, 0f)
        assertEquals(0f, bad.titleFx.shake, 0f)
    }

    @org.junit.Ignore @Test fun shaderIsLightSmoothAndWired() {
        val shader = src("SpectrumRingShader.kt")
        val renderer = src("EternoGpuPreview.kt")
        val panel = src("SpectrumRingStudioControls.kt")
        // Angular smoothstep interpolation + cost guards.
        assertTrue(shader.contains("smoothstep(0.0, 0.5, bt)"))
        assertTrue(shader.contains("nearBars"))
        assertTrue(shader.contains("r < discR + 0.02"))
        // 3-tap band smoothing (LINEAR texture), one bar system, no flash.
        assertTrue(shader.contains("u - 0.007"))
        assertFalse(shader.contains("uFlash"))
        assertEquals(1, shader.split("bandSmooth(uBands, uc)").size - 1)
        for (uniform in listOf("uShakeOffset", "uTwoLogos", "uSecondSource",
            "uHasLogo2", "uLogo2Aspect", "uLogoMix", "uLogoTransStyle",
            "uLogoPulseScale", "uLogoGlowAmt", "uLogo2Tex")) {
            assertTrue("shader declares $uniform", shader.contains(uniform))
            assertTrue("renderer sets $uniform",
                renderer.contains("\"$uniform\""))
        }
        // Deterministic media-time logic in the renderer path.
        assertTrue(renderer.contains("SpectrumRingFx.transitionMix(mediaTimeMs"))
        assertTrue(renderer.contains("SpectrumRingFx.shakeOffset(mediaTimeMs"))
        assertTrue(renderer.contains("coverLogo2.ensure(s.profileNameImageUri)"))
        // Panel: PT-BR controls for everything new, one holder.
        assertTrue(panel.contains(
            "fun SpectrumRingStudioControls(args: SpectrumRingPanelArgs)"))
        for (label in listOf("DUAS LOGOS NO CENTRO",
            "Duas imagens no centro", "Escolher logo principal",
            "Segunda imagem", "Escolher segunda logo", "Escolher a capa",
            "Transição constante", "Estilo da transição",
            "Velocidade da transição", "Pulso das logos no beat",
            "Brilho das logos (glow)", "Tremida no grave e no drop",
            "Pulso do título no beat", "Brilho do título (glow)",
            "Tremida leve do título")) {
            assertTrue("panel label $label", panel.contains(label))
        }
        assertEquals("Suave", SpectrumRingTransitionStyle.CROSSFADE.label)
        assertEquals("Virada", SpectrumRingTransitionStyle.FLIP.label)
        assertEquals("Segunda logo", SpectrumRingSecondImage.LOGO2.label)
        // Search finds the new centre.
        assertTrue(StudioPreset.SAULO_SONGS in
            MainScreensLogic.searchTemplates("duas logos"))
        assertTrue(StudioPreset.SHORT_SPECTRUM_RING in
            MainScreensLogic.searchTemplates("transicao"))
    }

    @org.junit.Ignore @Test fun versionIs1730SpectrumDuasLogos216() {
        val gradle = (File("app/build.gradle.kts").takeIf { it.exists() }
            ?: File("build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 216"))
        assertTrue(gradle.contains("versionName = \"1.73.0-spectrum-duas-logos\""))
    }
}
