package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Block 23 (1.23.0): new section transitions and screen effects 2. */
@org.junit.Ignore("diagnostic") class CoverScreenFx2Test {
    /** Calm, drop at 10 s, calm at 20 s, drop at 30 s. */
    private val map = SectionMap(longArrayOf(10_000_000L, 20_000_000L, 30_000_000L),
        booleanArrayOf(false, true, false, true))
    private val newStyles = listOf(CoverTransitionStyle.WHIP, CoverTransitionStyle.SPIN, CoverTransitionStyle.FLIP,
        CoverTransitionStyle.VHS, CoverTransitionStyle.RGB, CoverTransitionStyle.STROBE)

    @Test fun newTransitionShapesStayInRangeAndEnd() {
        for (style in newStyles) {
            var peak = 0f
            var a = -.5f
            while (a < 2f) {
                val v = SectionMap.shape(style, a)
                assertTrue("$style at $a", v in 0f..1f)
                peak = maxOf(peak, v)
                a += .005f
            }
            assertTrue("$style peaks", peak > .9f)
            assertEquals("$style before", 0f, SectionMap.shape(style, -.30f), 0f)
            assertTrue("$style after", SectionMap.shape(style, 2.5f) < .01f)
        }
    }

    @Test fun strobeFiresFourFadingPulses() {
        var pulses = 0
        var last = 0f
        var prevPeak = 2f
        var a = 0f
        while (a < .6f) {
            val v = SectionMap.shape(CoverTransitionStyle.STROBE, a)
            if (v > 0f && last == 0f) {
                pulses++
                assertTrue("each pulse weaker", v < prevPeak)
                prevPeak = v
            }
            last = v
            a += .001f
        }
        assertEquals(4, pulses)
    }

    @Test fun oneSidedTransitionsAlternateAndUseTheirSlot() {
        val c = CoverStageControls().copy(sectionsEnabled = true, transitionStyle = CoverTransitionStyle.WHIP,
            transitionWhen = CoverTransitionWhen.ALL, transitionStrength = 1f)
        val out = FloatArray(CoverSectionFx.SIZE)
        CoverSectionFx.evaluate(c, map, 10_000_000L, out)
        val first = out[CoverSectionFx.WHIP]
        CoverSectionFx.evaluate(c, map, 20_000_000L, out)
        val second = out[CoverSectionFx.WHIP]
        assertTrue(abs(first) > .9f && abs(second) > .9f)
        assertTrue("alternates", first * second < 0f)
        for (i in 1 until CoverSectionFx.SIZE) if (i != CoverSectionFx.WHIP) assertEquals(0f, out[i], 0f)
        // Far from any boundary nothing moves.
        CoverSectionFx.evaluate(c, map, 15_000_000L, out)
        assertEquals(0f, out[CoverSectionFx.WHIP], 1e-4f)
        val slots = mapOf(CoverTransitionStyle.SPIN to CoverSectionFx.SPIN, CoverTransitionStyle.FLIP to CoverSectionFx.FLIP,
            CoverTransitionStyle.VHS to CoverSectionFx.VHS, CoverTransitionStyle.RGB to CoverSectionFx.RGB,
            CoverTransitionStyle.STROBE to 1)
        for ((style, slot) in slots) {
            CoverSectionFx.evaluate(c.copy(transitionStyle = style, transitionStrength = .5f), map, 10_020_000L, out)
            assertTrue("$style", abs(out[slot]) > .2f && abs(out[slot]) <= .5f)
        }
    }

    @Test fun dropsOnlyAlsoAlternatesTheSide() {
        val c = CoverStageControls().copy(sectionsEnabled = true, transitionStyle = CoverTransitionStyle.FLIP,
            transitionWhen = CoverTransitionWhen.DROPS, transitionStrength = 1f)
        val out = FloatArray(CoverSectionFx.SIZE)
        CoverSectionFx.evaluate(c, map, 10_000_000L, out)
        val first = out[CoverSectionFx.FLIP]
        CoverSectionFx.evaluate(c, map, 30_000_000L, out)
        val second = out[CoverSectionFx.FLIP]
        assertTrue(abs(first) > .9f && abs(second) > .9f)
        assertTrue("drops alternate", first * second < 0f)
    }

    @Test fun dropsOnlySkipsTheCalmingBoundary() {
        val c = CoverStageControls().copy(sectionsEnabled = true, transitionStyle = CoverTransitionStyle.RGB,
            transitionWhen = CoverTransitionWhen.DROPS, transitionStrength = 1f)
        val out = FloatArray(CoverSectionFx.SIZE)
        CoverSectionFx.evaluate(c, map, 20_000_000L, out)
        assertEquals(0f, out[CoverSectionFx.RGB], 1e-4f)
        CoverSectionFx.evaluate(c, map, 30_000_000L, out)
        assertTrue(out[CoverSectionFx.RGB] > .9f)
    }

    @Test fun rollZoomKeepsTheFrameCovered() {
        assertEquals(1f, CoverSectionFx.rollCover(0f, 16f / 9f), 1e-6f)
        for (aspect in listOf(16f / 9f, 9f / 16f, 1f)) {
            val r = CoverSectionFx.SPIN_ROLL
            val s = CoverSectionFx.rollCover(r, aspect)
            // Corners of the viewport, rotated, must lie inside the frame scaled by s.
            val hw = aspect / 2f
            val hh = .5f
            for ((x, y) in listOf(hw to hh, hw to -hh)) {
                val rx = x * cos(r) - y * sin(r)
                val ry = x * sin(r) + y * cos(r)
                assertTrue("$aspect x", abs(rx) <= hw * s + 1e-5f)
                assertTrue("$aspect y", abs(ry) <= hh * s + 1e-5f)
            }
        }
    }

    @Test fun screenEffects2SaveLoadAndClamp() {
        val c = CoverStageControls().copy(vhsWarp = .3f, vhsBars = .4f, fxBloom = .5f, fxHalftone = .6f,
            fxDof = .7f, fxDuotone = .8f, transitionStyle = CoverTransitionStyle.STROBE)
        val back = CoverStageJson.read(CoverStageJson.write(c))
        assertEquals(c.vhsWarp, back.vhsWarp, 1e-6f)
        assertEquals(c.vhsBars, back.vhsBars, 1e-6f)
        assertEquals(c.fxBloom, back.fxBloom, 1e-6f)
        assertEquals(c.fxHalftone, back.fxHalftone, 1e-6f)
        assertEquals(c.fxDof, back.fxDof, 1e-6f)
        assertEquals(c.fxDuotone, back.fxDuotone, 1e-6f)
        assertEquals(CoverTransitionStyle.STROBE, back.transitionStyle)
        val wild = c.copy(fxDof = 4f, fxBloom = -1f, vhsWarp = Float.NaN).sanitized()
        assertEquals(1f, wild.fxDof, 0f)
        assertEquals(0f, wild.fxBloom, 0f)
        assertEquals(0f, wild.vhsWarp, 0f)
        // Old projects open with every new effect off.
        val old = CoverStageJson.read(org.json.JSONObject())
        assertEquals(0f, old.fxDof + old.fxBloom + old.fxDuotone + old.fxHalftone + old.vhsWarp + old.vhsBars, 0f)
    }

    @Test fun newLooksUseTheNewEffects() {
        val dream = CoverLooks.apply(CoverLook.DREAM, CoverStageControls())
        assertTrue(dream.fxDof > 0f && dream.shakeDepth > 0f)
        assertEquals(CoverTransitionStyle.FLIP, dream.transitionStyle)
        val tape = CoverLooks.apply(CoverLook.WORN_TAPE, CoverStageControls())
        assertTrue(tape.vhsWarp > 0f && tape.vhsBars > 0f)
        assertEquals(CoverTransitionStyle.VHS, tape.transitionStyle)
    }
}
