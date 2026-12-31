package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.Ignore("diagnostic") class CoverLooksTest {
    private val mine = CoverStageControls.vitrine().copy(
        coverSize = .5f, bgBrightness = .3f, authorText = "Saulo Xongs", authorCorner = CoverCorner.BOTTOM_RIGHT,
        songCorner = CoverCorner.TOP_LEFT, logoEnabled = true, logoCorner = CoverCorner.TOP_RIGHT,
        logoAnim = CoverLogoAnim.GLOW, introSeconds = 4f, vhsNoise = .9f)

    @Test fun everyLookKeepsTheSquareBackgroundAndIdentity() {
        CoverLook.values().forEach { look ->
            val out = CoverLooks.apply(look, mine)
            assertEquals(look.name, CoverLayout.VITRINE, out.layout)
            assertEquals(look.name, .5f, out.coverSize, 0f)
            assertEquals(look.name, .3f, out.bgBrightness, 0f)
            assertEquals(look.name, "Saulo Xongs", out.authorText)
            assertEquals(look.name, CoverCorner.BOTTOM_RIGHT, out.authorCorner)
            assertEquals(look.name, CoverCorner.TOP_LEFT, out.songCorner)
            assertEquals(look.name, CoverLogoAnim.GLOW, out.logoAnim)
            assertEquals(look.name, 4f, out.introSeconds, 0f)
        }
    }

    @Test fun looksReplaceTheEffects() {
        val storm = CoverLooks.apply(CoverLook.STORM, mine)
        assertEquals(CoverParticleStyle.LIGHTNING, storm.particleStyle)
        assertEquals(CoverShakeStyle.WHIP, storm.shakeStyle)
        // An effect the look does not use goes back to the style's default.
        assertEquals(0f, storm.vhsNoise, 0f)
        val vhs = CoverLooks.apply(CoverLook.VHS_90, mine)
        assertTrue(vhs.vhsTape > 0f && vhs.fxCrt > 0f)
        assertEquals(CoverParticleStyle.OFF, vhs.particleStyle)
    }

    @Test fun channelKitDressesANewProjectOnItsOwnSquare() {
        val saved = VisualizerSettings(cover = CoverLooks.apply(CoverLook.BRASA, mine), centerLogoUri = "content://logo")
        val kit = CoverChannelKit.decode(CoverChannelKit.encode(CoverKit(saved.cover, saved.centerLogoUri)))!!
        val fresh = VisualizerSettings(cover = CoverStageControls.spotlight())
        val out = CoverChannelKit.applyTo(kit, fresh)
        assertEquals(CoverLayout.SPOTLIGHT, out.cover.layout)
        assertEquals(CoverStageControls.spotlight().coverSize, out.cover.coverSize, 0f)
        assertEquals(CoverParticleStyle.EMBERS, out.cover.particleStyle)
        assertEquals("Saulo Xongs", out.cover.authorText)
        assertEquals(true, out.cover.logoEnabled)
        assertEquals("content://logo", out.centerLogoUri)
        assertEquals(fresh, CoverChannelKit.applyTo(null, fresh))
        assertNull(CoverChannelKit.decode("lixo"))
    }

    @Test fun logoMotionFollowsTheKickAndMediaTime() {
        val out = FloatArray(CoverLogo.SIZE)
        val pulse = CoverStageControls(logoAnim = CoverLogoAnim.PULSE, logoAnimAmount = 1f)
        CoverLogo.motion(pulse, 3f, 0f, out); assertEquals(1f, out[0], 0f)
        CoverLogo.motion(pulse, 3f, 1f, out); assertEquals(1.16f, out[0], 1e-5f)
        val float = CoverStageControls(logoAnim = CoverLogoAnim.FLOAT)
        val a = FloatArray(CoverLogo.SIZE); val b = FloatArray(CoverLogo.SIZE)
        CoverLogo.motion(float, 0.8f, 0f, a); CoverLogo.motion(float, 0.8f, 0f, b)
        assertEquals(a[2], b[2], 0f)
        assertTrue(a[2] > 0f)
        val glitch = CoverStageControls(logoAnim = CoverLogoAnim.GLITCH, logoAnimAmount = .5f)
        CoverLogo.motion(glitch, 1f, .01f, out); assertEquals(0f, out[4], 0f)
        CoverLogo.motion(glitch, 1f, 1f, out); assertEquals(.5f, out[4], 1e-6f)
    }

    @Test fun haloIsTheSameShareOfAnyLogoSize() {
        // The halo texel stays ~6% of the logo: 2^lod / side.
        listOf(128, 512, 1024).forEach { side ->
            val lod = CoverLogo.haloLod(side, side / 2)
            assertEquals(.06f, Math.pow(2.0, lod.toDouble()).toFloat() / side, 1e-4f)
        }
    }

    @Test fun logoSettingsRoundTripAndOldProjectsStayOff() {
        val old = CoverStageJson.read(JSONObject().put("fxGrain", .1))
        assertEquals(false, old.logoEnabled)
        val c = CoverStageControls(logoEnabled = true, logoCorner = CoverCorner.BOTTOM_RIGHT, logoSize = .7f,
            logoMargin = .2f, logoOpacity = .5f, logoAnim = CoverLogoAnim.SWING, logoAnimAmount = .9f)
        assertEquals(c.sanitized(), CoverStageJson.read(CoverStageJson.write(c)))
    }
}
