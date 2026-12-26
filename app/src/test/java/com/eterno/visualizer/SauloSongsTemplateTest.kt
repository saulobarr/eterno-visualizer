package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Saulo Songs template: cloud visualizer look on the Reborn GPU pipeline. */
class SauloSongsTemplateTest {
    @Test fun presetCarriesTheCloudLook() {
        val s = StudioPreset.SAULO_SONGS.apply()
        assertEquals(StudioScene.FELINE_REBORN, s.scene)
        assertEquals(72, s.barCount)
        assertEquals("SAULO SONGS", s.centerText)
        assertEquals("#FFFFFF", s.customColorTop)
        assertEquals("#FF2E3E", s.customColorMiddle)
        assertEquals(ShakeMode.IMPACT, s.shakeMode)
        assertEquals(CameraShakePreset.PHONK, s.cameraPreset)
        assertTrue(s.shakeStrength > 0f)
        // Liquify / glitch / mirror approximations live in the Reborn FX pass.
        assertTrue(s.rebornDistortion > 0f)
        assertTrue(s.rebornGlitch > 0f)
        assertTrue(s.rebornMirror > 0f)
        // Balanced exposure: ACES roll-off on, grain present, no flash.
        assertEquals(CinemaMode.PHONK_OVERDRIVE, s.cinemaMode)
        assertTrue(s.filmGrain > 0f)
        assertEquals(0f, s.flashStrength, 1e-6f)
    }

    @Test fun curatedKeepsCreatorIdentityAndGalleryListsIt() {
        val current = StudioPreset.FELINE.apply().copy(
            centerLogoUri = "content://logo/ss",
            backgroundImageUri = "content://photo/skulls")
        val next = StudioPreset.SAULO_SONGS.curatedFor(current)
        assertEquals("content://logo/ss", next.centerLogoUri)
        assertEquals("content://photo/skulls", next.backgroundImageUri)
        assertTrue(StudioPreset.SAULO_SONGS in MainScreensLogic.gallery)
        assertTrue(StudioPreset.SAULO_SONGS in MainScreensLogic.featured)
    }
}
