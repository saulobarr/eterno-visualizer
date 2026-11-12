package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class StudioPostEffectsContractTest {
    @Test fun allNativePostKindsHaveDistinctModes() {
        val kinds = EffectKind.values().filter(StudioPostEffects::supports)
        assertEquals(15, kinds.size)
        assertEquals(15, kinds.map(StudioPostEffects::modeFor).distinct().size)
        assertEquals(-1, StudioPostEffects.modeFor(EffectKind.RANDOMDISPLACEMENT))
    }

    @Test fun shaderDeclaresDeterministicMediaTime() {
        val shader = StudioPostEffects.FRAGMENT_SHADER
        assertTrue(shader.contains("#version 300 es"))
        assertTrue(shader.contains("uniform float uStrength,uScale,uRotation,uTime"))
        assertFalse(shader.contains("uHistory"))
        assertTrue(shader.contains("fragColor"))
    }
}
