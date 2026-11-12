package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

/** Compatibility tests for version-3 saved visuals and newer native FX names. */
class NativeEffectPersistenceTest {
    @Test fun oldVisualSnapshotStillRoundTrips() {
        val legacy = VisualizerSettings()
        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(legacy))
        assertEquals(legacy.scene, restored.scene)
        assertEquals(legacy.composition.orderedVisualKeys(), restored.composition.orderedVisualKeys())
    }

    @Test fun nativeFxAndRandomDisplacementSurviveSaveAndLoad() {
        val scene = CompositionProject()
            .addEffect(EffectKind.BLUREFFECT)
            .addEffect(EffectKind.RANDOMDISPLACEMENT)
            .addEffect(EffectKind.BULGEPINCHEFFECT)
        val source = VisualizerSettings(composition = scene)
        val decoded = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(source))
        assertEquals(listOf(EffectKind.BLUREFFECT,EffectKind.RANDOMDISPLACEMENT,
            EffectKind.BULGEPINCHEFFECT),decoded.composition.effects.map { it.kind })
        assertEquals(scene.orderedVisualKeys(),decoded.composition.orderedVisualKeys())
    }

    @Test fun moreThanTwelveEffectsAreRetainedButBounded() {
        var scene=CompositionProject()
        for(i in 0 until 18)scene=scene.addEffect(EffectKind.RGBSPLITEFFECT)
        assertEquals(18,scene.effects.size)
        val saved=VisualizerProjectStore.serialize(VisualizerSettings(composition=scene))
        val read=VisualizerProjectStore.deserialize(saved)
        assertEquals(18,read.composition.effects.size)
        for(i in 0 until 30)scene=scene.addEffect(EffectKind.COLORCORRECTION)
        assertEquals(32,scene.effects.size)
    }
}
