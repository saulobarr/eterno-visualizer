package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class StudioTransitionClockTest {
    @Test fun transitionsAlternateLogoAndNameAtMediaTime() {
        val f=StudioTransitionClock.Frame()
        StudioTransitionClock.sampleInto(1300,6000,750,20000,f)
        assertTrue(f.fromLogo)
        assertEquals(0f,f.progress,0f)
        StudioTransitionClock.sampleInto(2700,6000,750,20000,f)
        assertTrue(f.fromLogo)
        assertTrue(f.progress>0f)
        StudioTransitionClock.sampleInto(3300,6000,750,20000,f)
        assertFalse(f.fromLogo)
        assertEquals(0f,f.progress,0f)
    }

    @Test fun sameTimeAlwaysProducesSameFrameRegardlessOfCallOrder() {
        val f=StudioTransitionClock.Frame()
        StudioTransitionClock.sampleInto(2748,6000,900,30000,f)
        val expected=f.progress
        StudioTransitionClock.sampleInto(19999,6000,900,30000,f)
        StudioTransitionClock.sampleInto(2748,6000,900,30000,f)
        assertEquals(expected,f.progress,0f)
    }

    @Test fun introOutroScaleDownSafelyOnLongTrack() {
        val f=StudioTransitionClock.Frame()
        StudioTransitionClock.sampleInto(0,6000,850,20000,f)
        assertEquals(0f,f.envelope,0f)
        StudioTransitionClock.sampleInto(8000,6000,850,20000,f)
        assertEquals(1f,f.envelope,0f)
        StudioTransitionClock.sampleInto(19999,6000,850,20000,f)
        assertTrue(f.envelope<.01f)
    }
}
