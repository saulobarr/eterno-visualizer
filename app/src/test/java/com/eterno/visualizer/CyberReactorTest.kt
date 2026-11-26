package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CyberReactorTest {
    @Test
    fun cyberReactorPresetConfiguresSceneAndGridDefaults() {
        val s = StudioPreset.CYBER_REACTOR.apply()
        assertEquals(StudioScene.CYBER_REACTOR, s.scene)
        assertEquals(RebornBackground.GRID, s.rebornBackground)
        assertTrue(s.rebornFloorReflection)
        assertTrue(s.rebornDolly > 0f)
        assertEquals(StudioPreset.CYBER_REACTOR, MainScreensLogic.presetFor(StudioScene.CYBER_REACTOR))
    }

    @Test
    fun cyberReactorSettingsRoundTripThroughProjectStore() {
        val original = StudioPreset.CYBER_REACTOR.apply()
        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(original))
        assertEquals(StudioScene.CYBER_REACTOR, restored.scene)
        assertEquals(RebornBackground.GRID, restored.rebornBackground)
        assertTrue(restored.rebornFloorReflection)
    }

    @Test
    fun cyberReactorShadersDeclareGles30AndMediaTimeUniforms() {
        assertTrue(CyberReactorShader.MASK.trimStart().startsWith("#version 300 es"))
        assertTrue(CyberReactorShader.COMPOSE.trimStart().startsWith("#version 300 es"))
        assertTrue(CyberReactorShader.MASK.contains("uniform float uMediaSec;"))
        assertTrue(CyberReactorShader.MASK.contains("uniform float uDrop;"))
        assertTrue(CyberReactorShader.COMPOSE.contains("uniform float uFloor;"))
    }
}
