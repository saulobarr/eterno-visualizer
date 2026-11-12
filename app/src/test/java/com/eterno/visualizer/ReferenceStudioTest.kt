package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class ReferenceStudioTest {
    @Test fun referencePresetUsesAnIndependentSceneAndPreservesLegacy() {
        val source = StudioPreset.AVEE_REFERENCE.apply()
        val legacy = StudioPreset.CRIMSON.apply()
        val aura = StudioPreset.AURA.apply()
        assertEquals(StudioScene.REFERENCE, source.scene)
        assertEquals(StudioScene.CRIMSON, legacy.scene)
        assertEquals(StudioScene.AURA, aura.scene)
        assertTrue(source.gpuPreviewEnabled)
        assertEquals("SAULO SONGS", source.centerText)
    }

    @Test fun actualReferenceArtworkHasFourSampledContourRows() {
        val bytes = AveeVizWaveMap.data()
        assertEquals(96 * 4, bytes.size)
        assertEquals(102, bytes[0].toInt() and 0xff)
        assertEquals(114, bytes[96].toInt() and 0xff)
        assertEquals(107, bytes[192].toInt() and 0xff)
        assertEquals(133, bytes[288].toInt() and 0xff)
        assertEquals(50, bytes[95].toInt() and 0xff)
    }

    @Test fun referenceShaderUsesSourceDrivenBarsAndOriginalWaveArt() {
        val source = VizReferenceShader.FRAGMENT
        assertTrue(source.contains("for(int i=0;i<16;i++)"))
        assertTrue(source.contains("uSourceRingCount"))
        assertTrue(source.contains("uSourceRingScale"))
        assertTrue(source.contains("uWaveArt"))
        assertTrue(source.contains("uBands"))
        assertTrue(source.contains("uKickAge"))
        assertTrue(source.contains("uBarsLevel"))
        assertTrue(source.contains("uRibbonsLevel"))
        assertTrue(source.contains("uRingLevel"))
    }

    @Test fun identityArtPersistedWithoutChangingV3Format() {
        val config = StudioPreset.AVEE_REFERENCE.apply().copy(
            centerLogoUri = "file:///data/user/0/com.eterno.visualizer.beta/files/eterno_reference_assets/logo_abc.png",
            profileNameImageUri = "file:///data/user/0/com.eterno.visualizer.beta/files/eterno_reference_assets/name_xyz.png",
            logoPeriodSeconds = 3.5f,
            crimson = CrimsonControls(outerBarsLevel=1.7f)
        )
        val text = VisualizerProjectStore.serialize(config)
        assertTrue(text.contains("\"version\":3"))
        val decoded = VisualizerProjectStore.deserialize(text)
        assertEquals(StudioScene.REFERENCE,decoded.scene)
        assertEquals(config.centerLogoUri,decoded.centerLogoUri)
        assertEquals(config.profileNameImageUri,decoded.profileNameImageUri)
        assertEquals(3.5f,decoded.logoPeriodSeconds,0.001f)
        assertEquals(1.7f,decoded.crimson.outerBarsLevel,0.001f)
    }

    @Test fun exactCustomExportPlanPreservesPixelsAndTiming() {
        val options=EternoExportOptions(
            size=ExportSize.PORTRAIT_1080, fps=30, bitrateMbps=16,
            endMs=5_000L, customWidth=1890, customHeight=688)
        val plan=options.plan()
        assertEquals(1890,plan.outputWidth)
        assertEquals(688,plan.outputHeight)
        assertEquals(150L,plan.frameCount)
        assertEquals(4_966_666L,plan.timeUs(149))
    }

    @Test fun oddH264DimensionsAreExplainedInsteadOfSilentlyRounded() {
        assertTrue(EternoCustomDimensions.problem(1889,688)!!.contains("1890"))
        assertNull(EternoCustomDimensions.problem(1890,688))
        assertNotNull(EternoCustomDimensions.problem(8192,8192))
        assertNotNull(EternoCustomDimensions.problem(50,688))
        var refused=false
        try{
            EternoExportOptions(endMs=3000,customWidth=1889,customHeight=688)
        }catch(_:IllegalArgumentException){refused=true}
        assertTrue(refused)
    }

    @Test fun customBitrateReflectsCanvasPixelsAndProfile() {
        val small=EternoBitratePlanner.recommend(
            1890,688,30,ExportQuality.HIGH,ExportCodec.AVC)
        val large=EternoBitratePlanner.recommend(
            2160,3840,30,ExportQuality.HIGH,ExportCodec.AVC)
        assertTrue(large>small)
        assertEquals(small,EternoBitratePlanner.recommend(
            1890,688,30,ExportQuality.HIGH,ExportCodec.AVC))
    }
}
