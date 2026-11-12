package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuraFoundationTest {

    @Test fun newAuraPresetHasItsOwnSceneAndNativeSpectrum() {
        val s = StudioPreset.AURA.curatedFor(VisualizerSettings())
        assertEquals(StudioScene.AURA, s.scene)
        assertTrue(s.gpuPreviewEnabled)
        assertFalse(s.centerTextEnabled)
        assertTrue(s.composition.layer(LayerId.SPECTRUM).visible)
        assertFalse(s.composition.layer(LayerId.PARTICLES).visible)
    }

    @Test fun auraProjectCanRoundTripWithoutLosingOriginalFields() {
        val original = StudioPreset.AURA.curatedFor(VisualizerSettings()).copy(
            customColorTop = "#123ABC", beatSyncOffsetMs = 35, fluidStrength = .92f
        )
        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(original))
        assertEquals(StudioScene.AURA, restored.scene)
        assertEquals("#123ABC", restored.customColorTop)
        assertEquals(35, restored.beatSyncOffsetMs)
        assertEquals(.92f, restored.fluidStrength, .0001f)
    }

    @Test fun unknownPaletteFallsBackOnlyThatField() {
        val json = JSONObject(VisualizerProjectStore.serialize(
            VisualizerSettings(barCount = 128, sensitivity = 1.78f)))
            .put("palette", "FUTURE_PALETTE")
        val restored = VisualizerProjectStore.deserialize(json.toString())
        assertEquals(SpectrumPalette.ETERNAL, restored.palette)
        assertEquals(128, restored.barCount)
        assertEquals(1.78f, restored.sensitivity, .001f)
    }

    @Test fun unknownSceneFailsClosedInsteadOfReturningDefaults() {
        val json = JSONObject(VisualizerProjectStore.serialize(VisualizerSettings()))
            .put("scene", "SCENE_FROM_FUTURE_APP")
        var protected = false
        try {
            VisualizerProjectStore.deserialize(json.toString())
        } catch (_: IllegalArgumentException) {
            protected = true
        }
        assertTrue(protected)
    }

    @Test fun futureSnapshotFailsClosedInsteadOfAutosaveOverwrite() {
        val json = JSONObject(VisualizerProjectStore.serialize(VisualizerSettings()))
            .put("version", 5)
        var protected = false
        try {
            VisualizerProjectStore.deserialize(json.toString())
        } catch (_: IllegalArgumentException) {
            protected = true
        }
        assertTrue(protected)
    }

    @Test fun invalidJsonFailsClosed() {
        var protected = false
        try {
            VisualizerProjectStore.deserialize("{truncated")
        } catch (_: IllegalArgumentException) {
            protected = true
        }
        assertTrue(protected)
    }

    @Test fun originalV3ProjectKeepsSceneAndCustomColors() {
        val original = VisualizerSettings(scene = StudioScene.TIDAL_FLOW,
            colorMode = StudioColorMode.GRADIENT, customColorMiddle = "#1736AA")
        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(original))
        assertEquals(StudioScene.TIDAL_FLOW, restored.scene)
        assertEquals(StudioColorMode.GRADIENT, restored.colorMode)
        assertEquals("#1736AA", restored.customColorMiddle)
    }

    @Test fun featuresOfSilenceAreAllZero() {
        val out = AuraAudioFeatures()
        AuraFeatureSampler.sample(FloatArray(64), out)
        assertEquals(0f, out.sub, 0f)
        assertEquals(0f, out.high, 0f)
        assertEquals(0f, out.loud, 0f)
        assertEquals(0f, out.centroid, 0f)
    }

    @Test fun frequencyBandsAreIndependent() {
        val levels = FloatArray(64)
        for (i in 0 until 6) levels[i] = 1f
        val out = AuraAudioFeatures()
        AuraFeatureSampler.sample(levels, out)
        assertEquals(1f, out.sub, .001f)
        assertEquals(0f, out.mid, .001f)
        assertEquals(0f, out.air, .001f)
    }

    @Test fun featureSamplerIsStatelessForSeekAndReuse() {
        val levels = FloatArray(64) { (it % 9) / 9f }
        val out = AuraAudioFeatures()
        AuraFeatureSampler.sample(levels, out)
        val baseline = listOf(out.sub, out.bass, out.lowMid, out.mid, out.high, out.air,
            out.loud, out.centroid)
        AuraFeatureSampler.sample(FloatArray(64), out)
        AuraFeatureSampler.sample(levels, out)
        assertEquals(baseline, listOf(out.sub, out.bass, out.lowMid, out.mid, out.high,
            out.air, out.loud, out.centroid))
    }

    @Test fun corruptSpectrumBinsNeverBecomeNaN() {
        val levels = FloatArray(64) { Float.NaN }
        levels[3] = Float.POSITIVE_INFINITY
        val out = AuraAudioFeatures()
        AuraFeatureSampler.sample(levels, out)
        assertEquals(0f, out.sub, 0f)
        assertEquals(0f, out.centroid, 0f)
    }

    @Test fun auraTargetPreservesPortraitAspectAtFullExportResolution() {
        val actual = AuraTargetSizing.calculate(1440, 2560, 1f, 2560)
        assertEquals(1440, actual.width)
        assertEquals(2560, actual.height)
    }

    @Test fun auraTargetScalesBothDimensionsTogetherInPreview() {
        val actual = AuraTargetSizing.calculate(1440, 2560, 1f, 1280)
        assertEquals(720, actual.width)
        assertEquals(1280, actual.height)
    }

    @Test fun auraTargetOnSquareCanvasStaysSquare() {
        val actual = AuraTargetSizing.calculate(1080, 1080, .80f, 1280)
        assertEquals(864, actual.width)
        assertEquals(864, actual.height)
    }

    @Test fun signatureShaderContainsSpectrumAndKickMotionNotGenericBars() {
        val code = AuraSignatureShader.FRAGMENT
        assertTrue(code.contains("uBands"))
        assertTrue(code.contains("uKickAge"))
        assertTrue(code.contains("ringR"))
        assertTrue(code.contains("uRingOpacity"))
    }
}
