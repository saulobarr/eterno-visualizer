package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GenerativeWorldTest {
    @Test
    fun allFourGenerativePresetsConfigureSceneAndRoundTrip() {
        val presets = listOf(
            StudioPreset.VOID_SINGULARITY to GenerativeWorld.VOID_SINGULARITY,
            StudioPreset.LIQUID_CHROME to GenerativeWorld.LIQUID_CHROME,
            StudioPreset.CYBER_OVERDRIVE to GenerativeWorld.CYBER_OVERDRIVE,
            StudioPreset.VHS_ANALOG_HELL to GenerativeWorld.VHS_ANALOG_HELL
        )
        for ((preset, expectedWorld) in presets) {
            val s = preset.apply()
            assertEquals(StudioScene.GENERATIVE_WORLD, s.scene)
            assertEquals(expectedWorld, s.generativeWorld)
            assertTrue(s.worldEnergy in 0.2f..2f)
            assertTrue(s.worldChaos in 0f..2f)
            val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(s))
            assertEquals(StudioScene.GENERATIVE_WORLD, restored.scene)
            assertEquals(expectedWorld, restored.generativeWorld)
            assertEquals(s.worldEnergy, restored.worldEnergy, 1e-4f)
            assertEquals(s.worldChaos, restored.worldChaos, 1e-4f)
        }
    }

    @Test
    fun generativeShaderMeetsGles30AndMediaTimeDeterminismContract() {
        val frag = GenerativeWorldShader.FRAGMENT
        assertTrue(frag.trimStart().startsWith("#version 300 es"))
        assertTrue(frag.contains("uniform float uMediaSec;"))
        assertTrue(frag.contains("uniform vec4 uAudio4;"))
        assertTrue(frag.contains("uniform float uQuality;"))
        assertTrue(frag.contains("sdChromeOrb"))
        assertTrue(frag.contains("sdHex"))
    }
}
