package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsWorldsTest {
    @Test
    fun everyBackgroundModeHasAShaderBranch() {
        // uMode is the ordinal: a mode without a branch would draw black.
        LyricBackgroundMode.values().filter { it.world }.forEach {
            assertTrue("${it.name} sem ramo no BG_FS", LyricsRenderer.BG_FS.contains("uMode == ${it.ordinal})"))
        }
    }

    @Test
    fun everyParticleTypeHasAShaderBranch() {
        // EMBERS is the shader's final else; every other type needs its own branch.
        BgParticleType.values().filter { it != BgParticleType.EMBERS }.forEach {
            assertTrue("${it.name} sem ramo no PART_FS", LyricsRenderer.PART_FS.contains("uType == ${it.ordinal})"))
        }
    }

    @Test
    fun oldOrdinalsDidNotMove() {
        // Stored by name, drawn by ordinal: the 0.9.x entries keep their place.
        assertEquals(8, LyricBackgroundMode.VHS_ANALOG_HELL.ordinal)
        assertEquals(11, BgParticleType.LIGHTNING.ordinal)
        assertTrue(LyricBackgroundMode.values().filter { it.ordinal <= 8 }.all { it.palette == null })
        // Every later world has a palette; 1.67.0 VIDEO is not a world (it draws like an image).
        assertTrue(LyricBackgroundMode.values().filter { it.ordinal > 8 && it != LyricBackgroundMode.VIDEO }
            .all { it.palette?.size == 3 && it.world })
    }

    @Test
    fun onlyTheOldWorldsPulseByDefault() {
        assertTrue(LyricBackgroundMode.CYBER_OVERDRIVE.legacyWorld)
        assertFalse(LyricBackgroundMode.AURORA.legacyWorld)
        assertFalse(LyricBackgroundMode.CLOUDS.legacyWorld)
        assertFalse(LyricBackgroundMode.IMAGE.world)
    }

    @Test
    fun newModesAndLayersSurviveSaving() {
        val bg = LyricBackground(mode = LyricBackgroundMode.NEBULA,
            particles = listOf(BgParticles(BgParticleType.CONFETTI), BgParticles(BgParticleType.HEARTS, angle = 20f)))
        val back = LyricBackground.fromJson(JSONObject(bg.toJson().toString()))
        assertEquals(LyricBackgroundMode.NEBULA, back.mode)
        assertEquals(listOf(BgParticleType.CONFETTI, BgParticleType.HEARTS), back.particles.map { it.type })
        assertTrue(BgParticleType.PETALS.windy && !BgParticleType.HEARTS.windy)
    }
}
