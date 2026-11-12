package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class CrimsonStudioQualityTest {

    @Test fun crimsonControlsPersistAndDoNotChangeOtherPresets() {
        val configured = StudioPreset.CRIMSON.apply().copy(
            crimson = CrimsonControls(
                ringLevel = .8f,
                outerBarsLevel = 1.65f,
                outerBarsWidth = 1.4f,
                ribbonLevel = 1.75f,
                particleLevel = 1.25f,
                atmosphereLevel = .85f,
                logoScale = 1.15f,
                kickRippleLevel = .6f
            ), customColorMiddle = "#11CCAA"
        )
        val recovered = VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(configured))
        assertEquals(configured.crimson, recovered.crimson)
        assertEquals("#11CCAA", recovered.customColorMiddle)
        assertEquals(StudioScene.CRIMSON, recovered.scene)
        val aura = StudioPreset.AURA.apply()
        assertEquals(CrimsonControls(), aura.crimson)
        assertEquals(StudioScene.AURA, aura.scene)
    }

    @Test fun invalidValuesCannotPoisonShaderUniforms() {
        val cleaned = CrimsonControls(
            ringLevel = Float.NaN,
            outerBarsLevel = Float.POSITIVE_INFINITY,
            outerBarsWidth = -10f,
            logoScale = 9f,
            particleLevel = -30f).sanitized()
        assertEquals(1f, cleaned.ringLevel, 0f)
        assertEquals(1f, cleaned.outerBarsLevel, 0f)
        assertEquals(.4f, cleaned.outerBarsWidth, 0f)
        assertEquals(1.7f, cleaned.logoScale, 0f)
        assertEquals(0f, cleaned.particleLevel, 0f)
    }

    @Test fun visualShaderHasDedicatedControlsForEveryCrimsonComponent() {
        val shader = CrimsonAveeShader.FRAGMENT
        listOf("uBands", "uRingLevel", "uBarsLevel", "uBarsWidth",
            "uRibbonsLevel", "uParticlesLevel", "uAtmosphereLevel",
            "uRippleLevel", "uKickAge", "sideBars", "sideSilk",
            "textureEnergy").forEach { assertTrue("shader missing $it", shader.contains(it)) }
    }

    @Test fun existingExportDimensionsAndPlanStayCompatible() {
        assertEquals(1440, ExportSize.PORTRAIT_1440.width)
        assertEquals(2560, ExportSize.PORTRAIT_1440.height)
        assertEquals(ExportLayout.PORTRAIT, ExportSize.PORTRAIT_1440.layout)
        assertEquals(ExportLayout.SQUARE, ExportSize.SQUARE_1080.layout)
        assertEquals(ExportLayout.LANDSCAPE, ExportSize.LANDSCAPE_1080.layout)
        val plan = ExportPlan(ExportSize.LANDSCAPE_1080, 60, 5_000_000L)
        assertEquals(300L, plan.frameCount)
        assertEquals(4_983_333L, plan.timeUs(299))
    }

    @Test fun highQualityAndFpsRaiseBitrateWithoutGoingOverBound() {
        val hd30 = EternoBitratePlanner.recommend(
            ExportSize.PORTRAIT_1080, 30, ExportQuality.HIGH, ExportCodec.AVC)
        val hd60 = EternoBitratePlanner.recommend(
            ExportSize.PORTRAIT_1080, 60, ExportQuality.HIGH, ExportCodec.AVC)
        val square = EternoBitratePlanner.recommend(
            ExportSize.SQUARE_1080, 30, ExportQuality.HIGH, ExportCodec.AVC)
        val hevc = EternoBitratePlanner.recommend(
            ExportSize.PORTRAIT_1080, 30, ExportQuality.HIGH, ExportCodec.HEVC)
        assertTrue(hd30 >= 15)
        assertTrue(hd60 > hd30)
        assertTrue(square < hd30)
        assertTrue(hevc < hd30)
        assertTrue(EternoBitratePlanner.recommend(
            ExportSize.PORTRAIT_2160, 60, ExportQuality.MAX, ExportCodec.AVC) <= 90)
    }

    @Test fun lowerQualityAlwaysUsesLessRequestedBitrate() {
        val values = ExportQuality.values().map {
            EternoBitratePlanner.recommend(ExportSize.PORTRAIT_1440, 30,
                it, ExportCodec.AVC)
        }
        assertEquals(values.sorted(), values)
    }
}
