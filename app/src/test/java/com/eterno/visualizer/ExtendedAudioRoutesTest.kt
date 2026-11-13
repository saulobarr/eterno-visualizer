package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class ExtendedAudioRoutesTest {
    @Test fun snareHatAndDropSelectIndependentTimelinedEvents() {
        val a=LayerConfig(LayerId.PARTICLES,audioRoute=AudioRoute.SNARE)
        val b=a.copy(audioRoute=AudioRoute.HI_HAT)
        val c=a.copy(audioRoute=AudioRoute.DROP)
        assertEquals(.8f,CompositionAudio.sample(a,1f,1f,.8f,.3f,.6f).kick,.001f)
        assertEquals(.3f,CompositionAudio.sample(b,1f,1f,.8f,.3f,.6f).kick,.001f)
        assertEquals(.6f,CompositionAudio.sample(c,1f,1f,.8f,.3f,.6f).kick,.001f)
        assertEquals(0f,CompositionAudio.sample(a,1f,1f).total,0f)
    }
    @Test fun newAudioRoutePreservesProjectSchemaVersionThree() {
        val changed=CompositionProject().withLayer(
            LayerConfig(LayerId.SPECTRUM,audioRoute=AudioRoute.HI_HAT))
        val visual=VisualizerSettings(composition=changed)
        val recovered=VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(visual))
        assertEquals(AudioRoute.HI_HAT,
            recovered.composition.layer(LayerId.SPECTRUM).audioRoute)
    }
}
