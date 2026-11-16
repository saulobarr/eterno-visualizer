package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutomationTest {
    private val keys = listOf(ParamKey(1000, 0f, KeyEase.LINEAR), ParamKey(3000, 1f, KeyEase.HOLD), ParamKey(5000, .5f))

    @Test fun interpolatesWithEachEaseAndHoldsAtEnds() {
        assertEquals(0f, Automation.valueAt(keys, 0)!!, 0f)
        assertEquals(.5f, Automation.valueAt(keys, 2000)!!, 1e-6f)    // linear
        assertEquals(1f, Automation.valueAt(keys, 4500)!!, 0f)        // hold
        assertEquals(.5f, Automation.valueAt(keys, 9000)!!, 0f)
        assertNull(Automation.valueAt(emptyList(), 10))
        val smooth = listOf(ParamKey(0, 0f, KeyEase.SMOOTH), ParamKey(1000, 1f))
        assertEquals(.15625f, Automation.valueAt(smooth, 250)!!, 1e-5f)
    }

    @Test fun setSnapsAndRemoves() {
        var k = Automation.setKey(emptyList(), 1000, .3f)
        k = Automation.setKey(k, 1080, .6f)            // within snap: replaces
        assertEquals(1, k.size); assertEquals(.6f, k[0].value, 0f); assertEquals(1000L, k[0].timeMs)
        k = Automation.setKey(k, 4000, .9f)
        assertEquals(listOf(1000L, 4000L), k.map { it.timeMs })
        assertEquals(listOf(4000L), Automation.removeKey(k, 950).map { it.timeMs })
    }

    @Test fun settingsAtTimeAndPersistence() {
        val s = VisualizerSettings(automation = mapOf(AnimatableParam.GLOW.id to listOf(ParamKey(0, .2f, KeyEase.LINEAR), ParamKey(2000, .8f))))
        assertEquals(.5f, s.atTime(1000).glowStrength, 1e-6f)
        val back = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(s))
        assertEquals(s.automation, back.automation)
        // unknown ids and out-of-range values are cleaned
        val clean = Automation.sanitize(mapOf("nope" to listOf(ParamKey(0, 1f)), "glow" to listOf(ParamKey(0, 9f))))
        assertEquals(setOf("glow"), clean.keys); assertEquals(1f, clean["glow"]!![0].value, 0f)
    }

    @Test fun stackAndAtmosphereParamsRoundTrip() {
        var s = VisualizerSettings()
        s = AnimatableParam.STACK_ZOOM.write(s, 1.5f)
        assertEquals(1.5f, s.effectStack.level(StackEffect.ZOOM), 0f)
        assertEquals(1.5f, AnimatableParam.STACK_ZOOM.read(s), 0f)
        s = AnimatableParam.RAIN.write(s, 9f)
        assertEquals(2f, s.crimson.particleLevel, 0f)
        assertEquals(AnimatableParam.STACK_BLUR, Automation.forStack(StackEffect.MOTION_BLUR))
        assertNull(Automation.forStack(StackEffect.SPARKS))
        val m = mapOf("glow" to listOf(ParamKey(1000, .1f)), "rain" to listOf(ParamKey(5000, 1f)))
        assertEquals(5000L, Automation.nextKeyTime(m, 1000))
        assertEquals(1000L, Automation.previousKeyTime(m, 5000))
        assertNull(Automation.nextKeyTime(m, 5000))
    }
}
