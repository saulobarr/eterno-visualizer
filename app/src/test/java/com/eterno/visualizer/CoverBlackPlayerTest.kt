package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.61.0: Player Preto, the founder's black-and-red reference, Shorts and long. */
@org.junit.Ignore("diagnostic") class CoverBlackPlayerTest {
    private val shorts = StudioPreset.SHORT_BLACK_PLAYER
    private val long = StudioPreset.COVER_BLACK_PLAYER

    @Test fun templatesAreInTheirCategoriesAndTheGallery() {
        assertEquals(MainScreensLogic.CreateCategory.SHORTS, MainScreensLogic.categoryOf(shorts))
        assertEquals(MainScreensLogic.CreateCategory.LONG, MainScreensLogic.categoryOf(long))
        assertTrue(shorts in MainScreensLogic.gallery)
        assertTrue(long in MainScreensLogic.gallery)
        assertTrue(shorts in MainScreensLogic.featured)
        listOf(shorts, long).forEach {
            assertEquals(StudioScene.COVER_STAGE, it.apply().scene)
            assertTrue(it.apply().cover.playerOn)
        }
    }

    @Test fun blackAndRedWithTheExistingEffects() {
        listOf(shorts, long).forEach {
            val c = it.apply().cover
            // The reference: black backdrop, small cover player, red accent, waveform tape.
            assertEquals(CoverPlayerStyle.PREVIEW, c.playerStyle)
            assertTrue(c.playerBackdrop)
            assertEquals("#FF2A2A", c.playerAccentHex)
            assertTrue(c.playerBars && c.playerControls)
            // Deep but clean, all from effects the app already has.
            assertTrue(c.fxOutline > 0f && c.extrasColorHex == "#FF2A2A")
            assertEquals(CoverRingStyle.GLOW, c.ringStyle)
            assertEquals(CoverParticleStyle.EMBERS, c.particleStyle)
            assertTrue(c.fxBloom > 0f && c.fxSheen > 0f)
            assertEquals(CoverShakeTrigger.STRONG_KICK, c.shakeTrigger)
            assertTrue(c.player3d.breathe > 0f)
            assertEquals(CoverDropStyle.PHONK, c.dropFx.style)
            assertTrue(c.sectionsEnabled)
            // No strong flash by default, and the black stage is cheap to render.
            assertEquals(0f, it.apply().beatFlash, 0f)
            assertFalse(it.apply().impactFrames)
        }
        // Shorts loops seamlessly; the long one starts straight.
        assertTrue(shorts.apply().cover.hookFx.loop)
        assertFalse(long.apply().cover.hookFx.on)
    }

    @Test fun accentPaintsThePreviewPlayer() {
        val shader = CoverPlayerShader.FRAGMENT
        // Progress, tape window and bars follow the accent (white keeps the old look).
        assertTrue(shader.contains("o = over(o, uAccent, fillq(sdSeg(q, vec2(x0, ly), vec2(xp0, ly))"))
        assertTrue(shader.contains("o = over(o, mix(vec3(0.97), uAccent, 0.9), filled * open);"))
        assertTrue(shader.contains("mix(vec3(0.80), uAccent * 0.62, 0.85)"))
    }

    @Test fun templatesSurviveSaveAndOpen() {
        listOf(shorts, long).forEach {
            val c = it.apply().cover
            assertEquals(c.sanitized(), CoverStageJson.read(CoverStageJson.write(c)))
        }
    }
}
