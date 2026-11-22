package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImpactMacroTest {
    @Test fun aFreshStackShowsOneHundredPercent() {
        val stack = EffectStack()
        assertEquals(1f, ImpactMacro.level(stack), 1e-4f)
        assertTrue(ImpactMacro.isUniform(stack))
    }

    @Test fun applyMovesTheFourImpactsTogether() {
        val stack = ImpactMacro.apply(EffectStack(), 1.6f)
        assertEquals(1.6f, stack.level(StackEffect.SHAKE), 1e-4f)
        assertEquals(1.6f, stack.level(StackEffect.ZOOM), 1e-4f)
        assertEquals(1.6f, stack.level(StackEffect.SPLIT), 1e-4f)
        assertEquals(1.6f, stack.level(StackEffect.MOTION_BLUR), 1e-4f)
        assertTrue(ImpactMacro.isUniform(stack))
        assertEquals(1.6f, ImpactMacro.level(stack), 1e-4f)
    }

    @Test fun flashImpactAndSparksKeepTheirOwnValues() {
        val stack = EffectStack()
            .withLevel(StackEffect.FLASH, .4f)
            .withLevel(StackEffect.IMPACT, .25f)
            .withLevel(StackEffect.SPARKS, 1.7f)
        val moved = ImpactMacro.apply(stack, .5f)
        assertEquals(.4f, moved.level(StackEffect.FLASH), 1e-4f)
        assertEquals(.25f, moved.level(StackEffect.IMPACT), 1e-4f)
        assertEquals(1.7f, moved.level(StackEffect.SPARKS), 1e-4f)
        assertEquals(.5f, moved.level(StackEffect.SHAKE), 1e-4f)
    }

    @Test fun muteAndSoloSurviveTheMacro() {
        val stack = EffectStack(muted = setOf(StackEffect.SPLIT), solo = StackEffect.SHAKE)
        val moved = ImpactMacro.apply(stack, 1.2f)
        assertEquals(setOf(StackEffect.SPLIT), moved.muted)
        assertEquals(StackEffect.SHAKE, moved.solo)
        assertEquals(1.2f, moved.gain(StackEffect.SHAKE), 1e-4f)
        // Solo still wins over the values the macro just wrote.
        assertEquals(0f, moved.gain(StackEffect.ZOOM), 1e-4f)
    }

    @Test fun differentValuesShowTheAverageAndSaySo() {
        val stack = EffectStack()
            .withLevel(StackEffect.SHAKE, 2f)
            .withLevel(StackEffect.ZOOM, 0f)
            .withLevel(StackEffect.SPLIT, 1f)
            .withLevel(StackEffect.MOTION_BLUR, 1f)
        assertFalse(ImpactMacro.isUniform(stack))
        assertEquals(1f, ImpactMacro.level(stack), 1e-4f)
        // Dragging once makes them equal again.
        assertTrue(ImpactMacro.isUniform(ImpactMacro.apply(stack, .8f)))
    }

    @Test fun valuesAreClampedToTheSliderRange() {
        val high = ImpactMacro.apply(EffectStack(), 9f)
        assertEquals(EffectStack.MAX_LEVEL, high.level(StackEffect.SHAKE), 1e-4f)
        val low = ImpactMacro.apply(EffectStack(), -3f)
        assertEquals(0f, low.level(StackEffect.ZOOM), 1e-4f)
    }

    @Test fun applyingTheSameValueTwiceChangesNothing() {
        val once = ImpactMacro.apply(EffectStack(), .7f)
        val twice = ImpactMacro.apply(once, .7f)
        assertEquals(once, twice)
    }
}
