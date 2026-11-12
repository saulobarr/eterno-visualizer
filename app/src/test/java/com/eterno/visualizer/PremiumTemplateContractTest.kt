package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class PremiumTemplateContractTest {
    private val premium = listOf(
        StudioPreset.NEBULA_PULSE,StudioPreset.NEON_GRID,
        StudioPreset.LIQUID_AURA,StudioPreset.KALEIDO_BLOOM,
        StudioPreset.CINEMATIC_EQ
    )

    @Test fun eachHasEditableIndependentSceneLayersAndThreePostFx() {
        for (preset in premium) {
            val visual=preset.curatedFor(VisualizerSettings(centerText="Tester"))
            val project=visual.composition
            assertEquals(preset.name,visual.templateId)
            assertEquals(6,project.elements.size)
            assertTrue(project.elements.any { it.kind==NativeElementKind.IMAGE })
            assertTrue(project.elements.any { it.kind==NativeElementKind.BARS })
            assertTrue(project.elements.any { it.kind==NativeElementKind.PARTICLES })
            assertTrue(project.effects.any { it.kind==EffectKind.RANDOMDISPLACEMENT })
            assertEquals(3,project.effects.count( { StudioPostEffects.supports(it.kind) }))
            assertTrue(project.elements.first().key in project.orderedVisualKeys())
        }
    }

    @Test fun templatesAndTransitionRoundtripWithoutBreakingOldVisuals() {
        assertEquals(15,StudioTransitionKind.values().size)
        for(preset in premium){
            val source=preset.curatedFor(VisualizerSettings(centerText="Visual"))
            val result=VisualizerProjectStore.deserialize(
                VisualizerProjectStore.serialize(source))
            assertEquals(source.templateId,result.templateId)
            assertEquals(source.templateTransition,result.templateTransition)
            assertEquals(source.composition.elements,result.composition.elements)
            assertEquals(source.composition.orderedVisualKeys(),
                result.composition.orderedVisualKeys())
        }
        assertEquals("",VisualizerSettings().templateId)
    }
}
