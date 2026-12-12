package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsSectionBgTest {
    @Test
    fun videoModeDrawsThroughTheImageBranch() {
        assertEquals(LyricBackgroundMode.IMAGE.ordinal, LyricBackgroundMode.VIDEO.shaderMode)
        assertFalse(LyricBackgroundMode.VIDEO.world)
        assertTrue(LyricBackgroundMode.CLOUDS.world)
        // Existing modes keep their shader numbers.
        LyricBackgroundMode.values().filter { it != LyricBackgroundMode.VIDEO }.forEach { assertEquals(it.ordinal, it.shaderMode) }
        assertEquals(LyricBackgroundMode.values().size - 1, LyricBackgroundMode.VIDEO.ordinal) // appended at the end
    }

    @Test
    fun videoFieldsRoundTripAndOldProjectsLoad() {
        val bg = LyricBackground(mode = LyricBackgroundMode.VIDEO, videoUri = "content://clip", videoSpeed = 1.5f)
        assertEquals(bg, LyricBackground.fromJson(bg.toJson()))
        val old = LyricBackground.fromJson(JSONObject("""{"mode":"IMAGE","img":"content://x"}"""))
        assertEquals("", old.videoUri); assertEquals(1f, old.videoSpeed)
        assertEquals(CoverBgMedia.MAX_SPEED, LyricBackground(videoSpeed = 9f).sanitized().videoSpeed)
    }

    @Test
    fun chorusBackgroundKeepsOnlyTheLook() {
        val sec = LyricSectionBg(true, LyricBackground(mode = LyricBackgroundMode.AURORA,
            particles = listOf(BgParticles(type = BgParticleType.RAIN)), logo = LyricLogo(uri = "content://logo")), fadeSec = 9f).sanitized()
        assertTrue(sec.background.particles.isEmpty()); assertFalse(sec.background.logo.enabled)
        assertEquals(LyricSectionBg.MAX_FADE, sec.fadeSec)
        val ex = LyricExtras(chorusBg = sec)
        assertEquals(sec, LyricExtras.fromJson(ex.toJson()).chorusBg)
        assertFalse(LyricExtras.fromJson(JSONObject("{}")).chorusBg.enabled)
    }

    @Test
    fun crossfadeFinishesAsTheChorusStarts() {
        val spans = longArrayOf(10_000L, 20_000L)
        assertEquals(0f, LyricSectionMath.amount(spans, 9_000L, 800f), 0f)
        assertEquals(.5f, LyricSectionMath.amount(spans, 9_600L, 800f), 1e-5f)
        assertEquals(1f, LyricSectionMath.amount(spans, 10_000L, 800f), 0f)
        assertEquals(1f, LyricSectionMath.amount(spans, 20_000L, 800f), 0f)
        assertEquals(.5f, LyricSectionMath.amount(spans, 20_400L, 800f), 1e-5f)
        assertEquals(0f, LyricSectionMath.amount(spans, 21_000L, 800f), 0f)
        assertEquals(0f, LyricSectionMath.amount(LongArray(0), 10_000L, 800f), 0f)
    }

    @Test
    fun hiddenClipWarmsUpBeforeEachSwap() {
        val spans = longArrayOf(10_000L, 20_000L)
        assertFalse(LyricSectionMath.nearSwap(spans, 8_000L, 800f))
        assertTrue(LyricSectionMath.nearSwap(spans, 10_000L - 800 - LyricSectionMath.WARM_MS, 800f))
        assertFalse(LyricSectionMath.nearSwap(spans, 15_000L, 800f)) // mid-chorus: the main clip rests
        assertTrue(LyricSectionMath.nearSwap(spans, 20_000L - LyricSectionMath.WARM_MS, 800f))
        assertFalse(LyricSectionMath.nearSwap(spans, 21_000L, 800f))
    }
}
