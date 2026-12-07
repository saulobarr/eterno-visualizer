package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GenerativeWorldTest {
    @Test
    fun legacyGenerativeWorldProjectsStillRoundTrip() {
        // The four generative templates left the gallery in 1.1.0; saved projects
        // (and Lyrics backgrounds) still use the scene and must keep every world.
        for (world in GenerativeWorld.values()) {
            val s = VisualizerSettings(scene = StudioScene.GENERATIVE_WORLD, generativeWorld = world,
                worldEnergy = 1.2f, worldChaos = .8f, gpuPreviewEnabled = true)
            val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(s))
            assertEquals(StudioScene.GENERATIVE_WORLD, restored.scene)
            assertEquals(world, restored.generativeWorld)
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
