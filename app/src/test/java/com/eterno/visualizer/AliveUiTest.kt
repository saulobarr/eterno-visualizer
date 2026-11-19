package com.eterno.visualizer

import com.eterno.visualizer.ui.components.EternoAliveLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.9.9.0 "App com vida" (items 548, 555): timing rules of the shared UI kit. */
class AliveUiTest {
    @Test fun staggerOnlyForTheFirstItems() {
        assertEquals(0L, EternoAliveLogic.staggerDelayMs(0))
        assertEquals(3 * EternoAliveLogic.StaggerStepMs, EternoAliveLogic.staggerDelayMs(3))
        // Items scrolled in later appear at once: no waiting list that grows with the library.
        assertNull(EternoAliveLogic.staggerDelayMs(EternoAliveLogic.StaggerLimit))
        assertNull(EternoAliveLogic.staggerDelayMs(500))
        assertNull(EternoAliveLogic.staggerDelayMs(-1))
        // The whole entrance stays short.
        assertTrue(EternoAliveLogic.staggerDelayMs(EternoAliveLogic.StaggerLimit - 1)!! <= 400L)
    }

    @Test fun beatPulseIsAKick() {
        assertEquals(0f, EternoAliveLogic.beatPulse(0f), 1e-6f)
        assertEquals(1f, EternoAliveLogic.beatPulse(.06f), 1e-4f)
        // Decays after the hit and never goes negative or above 1.
        assertTrue(EternoAliveLogic.beatPulse(.3f) < EternoAliveLogic.beatPulse(.1f))
        assertTrue(EternoAliveLogic.beatPulse(.99f) < .01f)
        for (i in 0..200) {
            val v = EternoAliveLogic.beatPulse(i / 100f)
            assertTrue("pulse $v at ${i / 100f}", v in 0f..1f)
        }
        // Periodic: phase 1.3 behaves as 0.3.
        assertEquals(EternoAliveLogic.beatPulse(.3f), EternoAliveLogic.beatPulse(1.3f), 1e-5f)
    }

    @Test fun greetingByHour() {
        assertEquals("Boa noite", MainScreensLogic.greeting(0))
        assertEquals("Boa noite", MainScreensLogic.greeting(4))
        assertEquals("Bom dia", MainScreensLogic.greeting(5))
        assertEquals("Bom dia", MainScreensLogic.greeting(11))
        assertEquals("Boa tarde", MainScreensLogic.greeting(12))
        assertEquals("Boa tarde", MainScreensLogic.greeting(17))
        assertEquals("Boa noite", MainScreensLogic.greeting(18))
        assertEquals("Boa noite", MainScreensLogic.greeting(23))
    }

    @Test fun lyricsCardIsNotNamedAfterATemplate() {
        assertEquals("Lyrics", MainScreensLogic.sceneLabel(StudioScene.LYRICS))
        assertEquals(StudioPreset.FELINE.label, MainScreensLogic.sceneLabel(StudioScene.FELINE))
    }
}
