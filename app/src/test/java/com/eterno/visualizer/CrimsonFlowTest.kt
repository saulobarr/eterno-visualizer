package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrimsonFlowTest {
    @Test fun crimsonIsAnIndependentSceneUsingAuraSourceBands() {
        val preset = StudioPreset.CRIMSON.apply()
        assertEquals(StudioScene.CRIMSON, preset.scene)
        assertTrue(preset.gpuPreviewEnabled)
        assertTrue(preset.centerTextEnabled)
        assertTrue(CrimsonAveeShader.FRAGMENT.contains("uniform sampler2D uBands"))
        assertTrue(CrimsonAveeShader.FRAGMENT.contains("uKickAge"))
        assertTrue(CrimsonAveeShader.FRAGMENT.contains("outerBar"))
    }

    @Test fun originalAuraPresetRemainsUnchanged() {
        val preset = StudioPreset.AURA.apply()
        assertEquals(StudioScene.AURA, preset.scene)
        assertEquals(.39f, preset.radius, .0001f)
        assertEquals(.34f, preset.thickness, .0001f)
        assertTrue(AuraSignatureShader.FRAGMENT.contains("uRadiusScale"))
        assertTrue(AuraSignatureShader.FRAGMENT.contains("uPosition"))
    }

    @Test fun logoOpacityIsDeterministicAndAlternatesEverySixSeconds() {
        assertEquals(1f, CrimsonFrameLogic.logoOpacity(0, 6f, true), .0001f)
        assertEquals(0f, CrimsonFrameLogic.logoOpacity(6_000, 6f, true), .0001f)
        assertEquals(1f, CrimsonFrameLogic.logoOpacity(12_000, 6f, true), .0001f)
        assertEquals(0f, CrimsonFrameLogic.logoOpacity(48_000, 6f, false), .0001f)
        assertEquals(CrimsonFrameLogic.logoOpacity(36_350, 6f, true),
            CrimsonFrameLogic.logoOpacity(350, 6f, true), .0001f)
    }

    @Test fun logoOpacityFadesRatherThanJumping() {
        val mid = CrimsonFrameLogic.logoOpacity(5_550, 6f, true)
        assertTrue(mid > 0f && mid < 1f)
    }

    @Test fun timerUsesMediaTimeAndDoesNotDependOnFrameOrder() {
        assertEquals("0:00", CrimsonFrameLogic.timeLabel(0))
        assertEquals("0:03", CrimsonFrameLogic.timeLabel(3_990))
        assertEquals("1:02", CrimsonFrameLogic.timeLabel(62_100))
        assertEquals("0:00", CrimsonFrameLogic.timeLabel(-10))
    }

    @Test fun newFieldsRoundTripWithV3AndRetainExistingAuraProjects() {
        val preset = StudioPreset.CRIMSON.apply().copy(
            centerLogoUri = "content://com.android.providers.media.documents/document/image%3A123",
            logoPeriodSeconds = 8.5f, showTimecode = false, radius = .28f)
        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(preset))
        assertEquals(StudioScene.CRIMSON, restored.scene)
        assertEquals(preset.centerLogoUri, restored.centerLogoUri)
        assertEquals(8.5f, restored.logoPeriodSeconds, .001f)
        assertEquals(false, restored.showTimecode)
        assertEquals(.28f, restored.radius, .001f)
        val oldAura = VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(StudioPreset.AURA.apply()))
        assertEquals(StudioScene.AURA, oldAura.scene)
        assertEquals("", oldAura.centerLogoUri)
    }
}
