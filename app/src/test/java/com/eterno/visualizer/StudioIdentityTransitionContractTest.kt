package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class StudioIdentityTransitionContractTest {
    @Test fun gpuShaderHasFifteenDifferentGeometryModes() {
        val shader=StudioIdentityTransition.FRAG
        assertEquals(15,StudioTransitionKind.values().size)
        for(i in 0..14)assertTrue("shader mode "+i,shader.contains("uMode=="+i))
        assertFalse(shader.contains("mix(fromColor,toColor,p)"))
        assertTrue(shader.contains("mask"))
    }
    @Test fun easedTransitionIsDeterministicAndSerialized() {
        val frame=StudioTransitionClock.Frame()
        val visual=VisualizerSettings(templateTransition=StudioTransitionKind.RIPPLE,
            templateTransitionDurationMs=1200,templateTransitionEasing=StudioTransitionEasing.CUBIC)
        val loaded=VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(visual))
        assertEquals(visual.templateTransitionDurationMs,loaded.templateTransitionDurationMs)
        assertEquals(visual.templateTransitionEasing,loaded.templateTransitionEasing)
        assertEquals(visual.templateTransition,loaded.templateTransition)
        StudioTransitionClock.sampleInto(2700,6000,1200,20000,frame,
            StudioTransitionEasing.CUBIC)
        val expected=frame.progress
        StudioTransitionClock.sampleInto(300,6000,1200,20000,frame,
            StudioTransitionEasing.CUBIC)
        StudioTransitionClock.sampleInto(2700,6000,1200,20000,frame,
            StudioTransitionEasing.CUBIC)
        assertEquals(expected,frame.progress,0f)
    }
}
