package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Test

class EffectStackTest {
    @Test fun soloWinsThenMuteThenLevel() {
        var s = EffectStack().withLevel(StackEffect.SPLIT, 1.5f).withMuted(StackEffect.SHAKE, true)
        assertEquals(1.5f, s.gain(StackEffect.SPLIT), 0f)
        assertEquals(0f, s.gain(StackEffect.SHAKE), 0f)
        assertEquals(1f, s.gain(StackEffect.ZOOM), 0f)
        s = s.toggleSolo(StackEffect.SPLIT)
        assertEquals(0f, s.gain(StackEffect.ZOOM), 0f)
        assertEquals(1.5f, s.gain(StackEffect.SPLIT), 0f)
        assertEquals(null, s.toggleSolo(StackEffect.SPLIT).solo)
    }

    @Test fun survivesTheProjectFile() {
        val stack = EffectStack().withLevel(StackEffect.SPARKS, .4f)
            .withMuted(StackEffect.FLASH, true).toggleSolo(StackEffect.ZOOM)
        val restored = VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(VisualizerSettings(effectStack = stack)))
        assertEquals(stack, restored.effectStack)
    }

    @Test fun cameraFollowsTheStack() {
        val out = FloatArray(PostCamera.SIZE)
        val muted = EffectStack().withMuted(StackEffect.ZOOM, true).withMuted(StackEffect.SPLIT, true)
        PostCamera.compute(3f, 0f, 0f, 1f, .03f, 0f, 1f, 0f, CameraShakePreset.PHONK, out, muted)
        assertEquals(1f, out[3], 0f)
        assertEquals(0f, out[5], 0f); assertEquals(0f, out[6], 0f)
    }

    @Test fun ownAmountEffectsAreSwitchesAndImpactCapsAt100() {
        val s = EffectStack().withLevel(StackEffect.SPARKS, .3f).withLevel(StackEffect.IMPACT, 1.8f)
        assertEquals(1f, s.gain(StackEffect.SPARKS), 0f)   // amount comes from sparkDensity
        assertEquals(1f, s.gain(StackEffect.FLASH), 0f)    // amount comes from beatFlash
        assertEquals(1f, s.gain(StackEffect.IMPACT), 0f)
        assertEquals(0f, s.withMuted(StackEffect.SPARKS, true).gain(StackEffect.SPARKS), 0f)
        assertEquals(0f, s.toggleSolo(StackEffect.ZOOM).gain(StackEffect.FLASH), 0f)
    }

    @Test fun cameraCustomizedOnlyForCameraEffects() {
        org.junit.Assert.assertFalse(EffectStack().cameraCustomized())
        org.junit.Assert.assertFalse(EffectStack().withLevel(StackEffect.SPARKS, .2f).cameraCustomized())
        org.junit.Assert.assertTrue(EffectStack().withLevel(StackEffect.ZOOM, 1.4f).cameraCustomized())
        org.junit.Assert.assertTrue(EffectStack().withMuted(StackEffect.SPLIT, true).cameraCustomized())
    }
}
