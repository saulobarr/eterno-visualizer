package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class LyricsFadeLogoTest {
    private val fade = LyricFade(inSec = 2f, outSec = 4f)

    @Test
    fun pictureFadesInAndOutAtTheWindowEdges() {
        assertEquals(1f, LyricFadeMath.cover(fade, 10_000, 10_000, 70_000), 1e-6f)
        assertEquals(.5f, LyricFadeMath.cover(fade, 11_000, 10_000, 70_000), 1e-6f)
        assertEquals(0f, LyricFadeMath.cover(fade, 40_000, 10_000, 70_000), 1e-6f)
        assertEquals(.5f, LyricFadeMath.cover(fade, 68_000, 10_000, 70_000), 1e-6f)
        assertEquals(1f, LyricFadeMath.cover(fade, 70_000, 10_000, 70_000), 1e-6f)
        // Unknown length: fade in only.
        assertEquals(0f, LyricFadeMath.cover(fade, 500_000, 0, 0), 1e-6f)
        assertEquals(0f, LyricFadeMath.cover(LyricFade(), 0, 0, 60_000), 1e-6f)
    }

    @Test
    fun audioGainFollowsThePictureCurve() {
        val lenUs = 60_000_000L
        for (ms in longArrayOf(0, 500, 1_000, 1_999, 30_000, 57_000, 59_500, 60_000)) {
            val gain = LyricFadeMath.level(ms * 1000L, lenUs, 2_000_000L, 4_000_000L)
            assertEquals(1f - LyricFadeMath.cover(fade, ms, 0, 60_000), gain, 1e-5f)
        }
    }

    @Test
    fun logoWaitsForItsDelayThenEntersAndLeaves() {
        val logo = LyricLogo(uri = "x", intro = LogoIntro.FADE, outro = LogoIntro.SLIDE_DOWN, introSec = 1f, delaySec = 2f)
        val m = FloatArray(LyricLogoMotion.SIZE)
        LyricLogoMotion.compute(logo, 1_500, 0, 60_000, 0f, m)
        assertEquals(0f, m[LyricLogoMotion.ALPHA], 1e-6f)
        LyricLogoMotion.compute(logo, 2_500, 0, 60_000, 0f, m)
        assertEquals(.5f, m[LyricLogoMotion.ALPHA], 1e-6f)
        LyricLogoMotion.compute(logo, 10_000, 0, 60_000, 0f, m)
        assertEquals(1f, m[LyricLogoMotion.ALPHA], 1e-6f)
        assertEquals(0f, m[LyricLogoMotion.DY], 1e-6f)
        LyricLogoMotion.compute(logo, 59_500, 0, 60_000, 0f, m)
        assertEquals(.5f, m[LyricLogoMotion.ALPHA], 1e-6f)
        assertTrue(m[LyricLogoMotion.DY] < 0f)
        // No known end: no exit.
        LyricLogoMotion.compute(logo, 59_500, 0, 0, 0f, m)
        assertEquals(1f, m[LyricLogoMotion.ALPHA], 1e-6f)
    }

    @Test
    fun kickAnimationsReactOnlyToTheKick() {
        val logo = LyricLogo(uri = "x", anim = LogoAnim.PULSE)
        val m = FloatArray(LyricLogoMotion.SIZE)
        LyricLogoMotion.compute(logo, 5_000, 0, 0, 0f, m)
        assertEquals(1f, m[LyricLogoMotion.SCALE], 1e-6f)
        LyricLogoMotion.compute(logo, 5_000, 0, 0, 1f, m)
        assertEquals(1.16f, m[LyricLogoMotion.SCALE], 1e-6f)
        assertTrue(LyricLogoMotion.needsKick(logo))
        assertTrue(!LyricLogoMotion.needsKick(logo.copy(anim = LogoAnim.BREATHE)))
    }

    @Test
    fun floatKeepsTheOldLook() {
        val m = FloatArray(LyricLogoMotion.SIZE)
        LyricLogoMotion.compute(LyricLogo(uri = "x", anim = LogoAnim.FLOAT), 1_234, 0, 0, 0f, m)
        assertEquals(sin(1.234f * 1.6f) * .012f, m[LyricLogoMotion.DY], 1e-6f)
    }

    @Test
    fun sameTimeSameMotion() {
        val logo = LyricLogo(uri = "x", anim = LogoAnim.SHAKE, intro = LogoIntro.GLITCH_IN, shine = .5f)
        val a = FloatArray(LyricLogoMotion.SIZE); val b = FloatArray(LyricLogoMotion.SIZE)
        for (t in 0L..4_000L step 37L) {
            LyricLogoMotion.compute(logo, t, 0, 60_000, .8f, a)
            LyricLogoMotion.compute(logo, t, 0, 60_000, .8f, b)
            assertTrue(a.contentEquals(b))
        }
    }

    @Test
    fun jsonRoundTripAndOldProjects() {
        val bg = LyricBackground(logo = LyricLogo(uri = "content://l", anim = LogoAnim.HEARTBEAT, glow = .4f, shadow = .3f,
            shine = .2f, intro = LogoIntro.POP, outro = LogoIntro.FADE, introSec = 1.2f, delaySec = 3f, animAmount = 1.5f),
            fade = LyricFade(1.5f, 3f, 0xFFFFFFFF.toInt(), false))
        assertEquals(bg, LyricBackground.fromJson(JSONObject(bg.toJson().toString())))
        val old = JSONObject("""{"mode":"SOLID","logo":{"uri":"content://l","anim":"FLOAT"}}""")
        val parsed = LyricBackground.fromJson(old)
        assertEquals(LyricFade(), parsed.fade)
        assertEquals(LogoAnim.FLOAT, parsed.logo.anim)
        assertEquals(1f, parsed.logo.animAmount, 0f)
        assertEquals(LogoIntro.NONE, parsed.logo.intro)
    }

    @Test
    fun spinStaysInOneTurn() {
        val m = FloatArray(LyricLogoMotion.SIZE)
        LyricLogoMotion.compute(LyricLogo(uri = "x", anim = LogoAnim.SPIN), 600_000, 0, 0, 0f, m)
        assertTrue(m[LyricLogoMotion.ROT] >= 0f && m[LyricLogoMotion.ROT] < 2f * Math.PI.toFloat())
    }
}
