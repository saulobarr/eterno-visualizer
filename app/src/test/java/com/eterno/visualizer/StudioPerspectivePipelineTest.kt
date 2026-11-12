package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class StudioPerspectivePipelineTest {
    @Test fun nativeFovUsesDedicatedGlesPostMode() {
        val glsl = StudioPostEffects.FRAGMENT_SHADER
        assertTrue(glsl.contains("uMode==16"))
        assertTrue(glsl.contains("float depth=1.0+"))
        assertTrue(glsl.contains("sampleTex(q)"))
        assertFalse(StudioPostEffects.supports(EffectKind.RANDOMDISPLACEMENT))
    }

    @Test fun studioFovCanBeSavedInExistingProject() {
        val visual = VisualizerSettings(
            composition = CompositionProject().addElement(NativeElementKind.FOV))
        val restored = VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(visual))
        assertEquals(NativeElementKind.FOV, restored.composition.elements.single().kind)
    }
}
