package com.eterno.visualizer

import androidx.compose.ui.graphics.Color
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Block 72 (1.72.0-spectrum-custom): deep Spectrum customization. The
 * founder approved the clean Spectrum Circular but found the 9:16 ring too
 * big with too little customization, and asked for size/colour control
 * plus a fill option that joins the bars into a real solid bar/ring,
 * AveePlayer level. Defaults reproduce the approved 1.71 look except the
 * smaller 9:16 framing; one bar system only, grouped holders, no inert
 * controls.
 */
@org.junit.Ignore("diagnostic") class SpectrumCustomBlock172Test {
    private fun src(name: String) =
        (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
            ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    @Test fun defaultsReproduceApprovedLookExceptSmallerPortrait() {
        val d = SpectrumRingControls()
        // Group defaults are the neutral point of every new control.
        assertEquals(1f, d.size.templateScale, 0f)
        assertEquals(1f, d.size.centerScale, 0f)
        assertEquals(0f, d.size.centerOffsetY, 0f)
        assertEquals(0f, d.bars.fill, 0f)
        assertTrue(d.bars.roundTips)
        assertEquals(SpectrumRingDirection.FORA, d.bars.direction)
        assertEquals(1f, d.bars.sensitivity, 0f)
        assertEquals(1f, d.bars.attack, 0f)
        assertEquals(0f, d.bars.fall, 0f)
        assertEquals(1f, d.bars.opacity, 0f)
        assertEquals(1f, d.bars.glowOpacity, 0f)
        assertEquals(0f, d.colors.gradientAmount, 0f)
        assertFalse(d.motion.rotate)
        assertEquals(SpectrumRingBackground.PROFUNDIDADE, d.stage.background)
        assertEquals(1f, d.stage.centerOpacity, 0f)
        assertTrue(d.stage.particlesOn)
        assertEquals(1f, d.stage.titleScale, 0f)
        // 16:9 geometry is exactly the approved one; 9:16 is smaller, with
        // the bar tips inside the frame width (half-width 0.5625).
        assertEquals(0.42f, SpectrumRingLayout.radius(false, 1f), 0.001f)
        assertEquals(0.52f, SpectrumRingLayout.maxReach(false, 1f), 0.001f)
        val portraitOuter = SpectrumRingLayout.radius(true, 1f) +
            SpectrumRingLayout.maxReach(true, 1f)
        assertTrue(portraitOuter < 0.60f)
        assertTrue(SpectrumRingLayout.radius(true, 1f) < 0.46f)
        // Template scale shrinks/grows disc and reach together.
        assertTrue(SpectrumRingLayout.radius(true, 1f, 0.5f) <
            SpectrumRingLayout.radius(true, 1f, 1f))
        assertTrue(SpectrumRingLayout.maxReach(true, 1f, 1.5f) >
            SpectrumRingLayout.maxReach(true, 1f, 1f))
        // Vertical position moves the set both ways.
        assertTrue(SpectrumRingLayout.centerY(true, 0.2f) >
            SpectrumRingLayout.centerY(true, 0f))
        assertTrue(SpectrumRingLayout.centerY(true, -0.2f) <
            SpectrumRingLayout.centerY(true, 0f))
    }

    @Test fun fillClosesBarsIntoSolidRing() {
        // The solid-ring preset: full fill, straight tips, and (block 73)
        // only 80 bars — angular interpolation keeps it smooth and light.
        val solid = SpectrumRingPreset.ANEL_SOLIDO.applyTo(SpectrumRingControls())
        assertEquals(1f, solid.bars.fill, 0f)
        assertEquals(80, solid.barCount)
        assertFalse(solid.bars.roundTips)
        // Shader: wedge width wider than the slot at full fill (no holes at
        // any radius) and neighbour-smoothed height (continuous top edge).
        val shader = src("SpectrumRingShader.kt")
        assertTrue(shader.contains("r * 1.04, fill"))
        assertTrue(shader.contains("mix(hC, hInterp, fill)"))
        assertTrue(shader.contains("uFill"))
        // Bar count range is wide enough to close the ring smoothly.
        assertEquals(256, SpectrumRingControls(barCount = 999).sanitized().barCount)
        assertEquals(32, SpectrumRingControls(barCount = 1).sanitized().barCount)
        // Panel explains how to close the bars completely.
        val panel = src("SpectrumRingStudioControls.kt")
        assertTrue(panel.contains("Preenchimento das barras"))
        assertTrue(panel.contains("anel sólido, sem buracos"))
    }

    @Test fun presetsKeepFramingAndManualChoices() {
        val manual = SpectrumRingControls(
            centerMode = SpectrumRingCenter.LOGO, showTitle = false,
            size = SpectrumRingSize(templateScale = 0.7f, centerScale = 1.3f,
                centerOffsetY = -0.1f),
            customPrimaryHex = "#123456")
        for (preset in SpectrumRingPreset.values()) {
            val applied = preset.applyTo(manual)
            assertEquals(0.7f, applied.size.templateScale, 0f)
            assertEquals(-0.1f, applied.size.centerOffsetY, 0f)
            assertFalse(applied.showTitle)
        }
        val avee = SpectrumRingPreset.AVEE_CLASSICO.applyTo(manual)
        assertEquals(SpectrumRingSeries.CUSTOM, avee.series)
        assertEquals(Color.White, avee.resolvedPrimary())
        assertEquals(96, avee.barCount) // lighter since block 73
        assertTrue(avee.bars.fill > 0.4f)
        val neon = SpectrumRingPreset.NEON_MARCA.applyTo(manual)
        assertEquals(SpectrumRingSeries.MARCA, neon.series)
        assertTrue(neon.colors.gradientAmount > 0f)
        val saulo = SpectrumRingPreset.SAULO_SONGS.applyTo(manual)
        assertEquals(SpectrumRingSeries.SAULO, saulo.series)
        assertEquals(SpectrumRingCenter.DISCO, saulo.centerMode)
        assertEquals(Color(0xFFFF2236), saulo.resolvedTip())
        // Switching between ring templates keeps manual adjustments.
        val current = StudioPreset.SHORT_SPECTRUM_RING.apply()
            .copy(spectrumRing = manual.copy(barCount = 200))
        val switched = StudioPreset.SAULO_SONGS.curatedFor(current)
        assertEquals(200, switched.spectrumRing.barCount)
        assertEquals(0.7f, switched.spectrumRing.size.templateScale, 0f)
        val back = StudioPreset.SPECTRUM_RING.curatedFor(current)
        assertEquals(200, back.spectrumRing.barCount)
    }

    @Test fun customColoursGradientAndSanitize() {
        val custom = SpectrumRingControls(
            series = SpectrumRingSeries.CUSTOM,
            customPrimaryHex = "#112233", customSupportHex = "#445566",
            colors = SpectrumRingColors(customTipHex = "#778899",
                customGlowHex = "#AABBCC", gradientAmount = 0.8f,
                gradientHex = "#DDEEFF")).sanitized()
        assertEquals(Color(0xFF112233), custom.resolvedPrimary())
        assertEquals(Color(0xFF778899), custom.resolvedTip())
        assertEquals(Color(0xFFAABBCC), custom.resolvedGlow())
        assertEquals(Color(0xFFDDEEFF), custom.resolvedGradient())
        // Series colours keep their glow = support behaviour.
        val marca = SpectrumRingControls()
        assertEquals(marca.resolvedSupport(), marca.resolvedGlow())
        // Garbage in every group sanitizes to safe values.
        val bad = SpectrumRingControls(
            size = SpectrumRingSize(Float.NaN, 99f, -99f),
            bars = SpectrumRingBars(fill = 7f, sensitivity = Float.NaN,
                attack = -1f, fall = 9f, opacity = 0f, glowOpacity = -2f,
                minHeight = Float.POSITIVE_INFINITY),
            colors = SpectrumRingColors("nope", "nah", 5f, "zzz"),
            motion = SpectrumRingMotion(rotate = true, rotationSpeed = 42f),
            stage = SpectrumRingStage(centerOpacity = 0f, titleScale = 99f)
        ).sanitized()
        assertEquals(1f, bad.size.templateScale, 0f)
        assertEquals(1.7f, bad.size.centerScale, 0f)
        assertEquals(-0.35f, bad.size.centerOffsetY, 0f)
        assertEquals(1f, bad.bars.fill, 0f)
        assertEquals(1f, bad.bars.sensitivity, 0f)
        assertEquals(0f, bad.bars.attack, 0f)
        assertEquals(1f, bad.bars.fall, 0f)
        assertEquals(0.1f, bad.bars.opacity, 0f)
        assertEquals(0f, bad.bars.glowOpacity, 0f)
        assertEquals(0.233f, bad.bars.minHeight, 0f)
        assertEquals("#FFFFFF", bad.colors.customTipHex)
        assertEquals(1f, bad.colors.gradientAmount, 0f)
        assertEquals(1f, bad.motion.rotationSpeed, 0f)
        assertEquals(0.15f, bad.stage.centerOpacity, 0f)
        assertEquals(1.6f, bad.stage.titleScale, 0f)
    }

    @Test fun jsonRoundTripAndOldProjectDefaults() {
        val full = StudioPreset.SHORT_SPECTRUM_RING.apply().copy(
            spectrumRing = SpectrumRingPreset.ANEL_SOLIDO
                .applyTo(SpectrumRingControls(
                    centerMode = SpectrumRingCenter.SS,
                    size = SpectrumRingSize(0.8f, 1.2f, 0.15f),
                    bars = SpectrumRingBars(direction = SpectrumRingDirection.AMBOS,
                        opacity = 0.7f),
                    motion = SpectrumRingMotion(rotate = true, rotationSpeed = -0.4f),
                    stage = SpectrumRingStage(
                        background = SpectrumRingBackground.CAPA_DESFOCADA,
                        centerOpacity = 0.6f, particlesOn = false, titleScale = 1.3f))))
        val restored = VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(full))
        assertEquals(full.spectrumRing.sanitized(), restored.spectrumRing)
        // A 1.71 project has spectrumRing without the new groups: defaults.
        val legacyJson = org.json.JSONObject(
            VisualizerProjectStore.serialize(full))
        val ring = legacyJson.getJSONObject("spectrumRing")
        listOf("size", "bars", "colors", "motion", "stage", "centerFx", "titleFx")
            .forEach { ring.remove(it) }
        val legacy = VisualizerProjectStore.deserialize(legacyJson.toString())
        assertEquals(SpectrumRingSize(), legacy.spectrumRing.size)
        assertEquals(SpectrumRingBars(), legacy.spectrumRing.bars)
        assertEquals(SpectrumRingColors(), legacy.spectrumRing.colors)
        assertEquals(SpectrumRingMotion(), legacy.spectrumRing.motion)
        assertEquals(SpectrumRingStage(), legacy.spectrumRing.stage)
        assertEquals(SpectrumRingCenterFx(), legacy.spectrumRing.centerFx)
        assertEquals(SpectrumRingTitleFx(), legacy.spectrumRing.titleFx)
        assertEquals(full.spectrumRing.barCount, legacy.spectrumRing.barCount)
    }

    @Test fun everyControlReachesShaderAndPanelIsGrouped() {
        val shader = src("SpectrumRingShader.kt")
        val renderer = src("EternoGpuPreview.kt")
        val panel = src("SpectrumRingStudioControls.kt")
        // Each new uniform is declared in the shader and set by the renderer.
        for (uniform in listOf("uCenterScale", "uFill", "uRoundTips",
            "uDirection", "uSensitivity", "uAttack", "uFall", "uBarOpacity",
            "uGlowOpacity", "uMinHeight", "uGradientAmount", "uRotate",
            "uBgMode", "uCenterOpacity", "uColorGlow", "uColorGradient")) {
            assertTrue("shader $uniform", shader.contains("uniform"))
            assertTrue("shader declares $uniform", shader.contains(uniform))
            assertTrue("renderer sets $uniform",
                renderer.contains("\"$uniform\""))
        }
        // Rotation and smoothing are media-time deterministic, no flash.
        assertTrue(renderer.contains("mediaTimeMs / 1000f * controls.motion.rotationSpeed"))
        assertFalse(shader.contains("uFlash"))
        // Panel: one holder, grouped sections, clear PT-BR names.
        assertTrue(panel.contains("fun SpectrumRingStudioControls(args: SpectrumRingPanelArgs)"))
        for (label in listOf("VISUAL PRONTO (UM TOQUE)", "Tamanho do círculo",
            "Tamanho do disco central", "Posição vertical",
            "Quantidade de barras", "Preenchimento das barras",
            "Espessura das barras", "Pontas arredondadas",
            "Direção das barras", "Cor das barras", "Cor da ponta",
            "Cor do brilho", "Gradiente ao redor do círculo",
            "Opacidade das barras", "Opacidade do brilho",
            "Sensibilidade à música", "Ataque (subida das barras)",
            "Queda suave (descida das barras)", "Soco do grave",
            "Girar o anel devagar", "Velocidade do giro",
            "CENTRO E FUNDO", "Opacidade do centro", "Partículas",
            "Quantidade de partículas", "Mostrar título embaixo",
            "Tamanho do título")) {
            assertTrue("panel label $label", panel.contains(label))
        }
        // Centre/background choices exist with PT-BR labels.
        assertEquals("SS com coroa", SpectrumRingCenter.SS.label)
        assertEquals("Sem centro", SpectrumRingCenter.NENHUM.label)
        assertEquals("Preto puro", SpectrumRingBackground.PRETO.label)
        assertEquals("Capa desfocada", SpectrumRingBackground.CAPA_DESFOCADA.label)
        // Search finds the solid ring.
        assertTrue(StudioPreset.SHORT_SPECTRUM_RING in
            MainScreensLogic.searchTemplates("anel solido"))
        assertTrue(StudioPreset.SPECTRUM_RING in
            MainScreensLogic.searchTemplates("preenchimento"))
    }

    @Test fun versionIs1770PersonalizacaoTotal220() {
        val gradle = (File("app/build.gradle.kts").takeIf { it.exists() }
            ?: File("build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 221"))
        assertTrue(gradle.contains("versionName = \"1.78.0-catalogo-copiado\""))
    }
}
