package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.Ignore("diagnostic") class CoverOpeningTest {
    private val on = CoverStageControls(openEnabled = true, openFx = CoverOpenFx(seconds = 3.5f))

    @Test
    fun onlyOverTheFirstSeconds() {
        val out = FloatArray(CoverOpening.STATE_SIZE)
        assertFalse(CoverOpening.state(CoverStageControls(), 1f, out))
        assertTrue(CoverOpening.state(on, 0f, out))
        assertEquals(1f, out[4], 0f)       // closed at the start
        assertEquals(0f, out[1], 0f)       // title not in yet
        assertFalse(CoverOpening.state(on, 3.5f, out))
        assertFalse(CoverOpening.state(on, -.1f, out))
    }

    @Test
    fun everythingIsInBeforeTheCardOpens() {
        val out = FloatArray(CoverOpening.STATE_SIZE)
        for (len in floatArrayOf(CoverOpening.MIN_SECONDS, 3.5f, CoverOpening.MAX_SECONDS)) {
            val c = on.copy(openFx = on.openFx.copy(seconds = len))
            assertTrue(CoverOpening.state(c, len - CoverOpening.OUT, out))
            for (i in 0..3) assertEquals("element $i at $len s", 1f, out[i], 1e-4f)
            assertEquals(0f, out[5], 1e-4f)
            assertTrue(CoverOpening.state(c, len - .01f, out))
            assertTrue(out[4] < .01f)
        }
    }

    @Test
    fun textsFallBackToTheSong() {
        assertEquals("Song", CoverOpening.title(on, " Song "))
        assertEquals("Mine", CoverOpening.title(on.copy(openFx = on.openFx.copy(title = "Mine")), "Song"))
        assertEquals("Artist", CoverOpening.subtitle(on, "Artist"))
    }

    @Test
    fun controlsSaveAndStayInRange() {
        val c = on.copy(openFx = CoverOpenFx(style = CoverOpenStyle.NEON, title = "T", kicker = "K", accentHex = "#112233"))
        val back = CoverStageJson.read(CoverStageJson.write(c))
        assertEquals(CoverOpenStyle.NEON, back.openStyle)
        assertEquals("T", back.openTitle)
        assertEquals("K", back.openKicker)
        assertEquals("#112233", back.openAccentHex)
        val bad = CoverStageControls(openFx = CoverOpenFx(seconds = 99f, title = "x".repeat(200), accentHex = "nope")).sanitized()
        assertTrue(bad.openSeconds <= CoverOpening.MAX_SECONDS)
        assertEquals(CoverOpening.MAX_TEXT, bad.openTitle.length)
        assertEquals("#FFD166", bad.openAccentHex)
    }

    @Test
    fun theStageAndTheButtonWaitForTheCard() {
        val c = on.copy(openFx = on.openFx.copy(seconds = 4f), introOutro = true, introSeconds = 2f, subEnabled = true, subAt = 1f)
        val d = CoverOpening.delay(c)
        assertEquals(4f - CoverOpening.OUT, d, 1e-6f)
        assertEquals(0f, CoverStageMath.show(c, d, 0f), 1e-6f)
        assertTrue(CoverStageMath.show(c, d + 1f, 0f) > 0f)
        assertEquals(1f, CoverStageMath.show(c.copy(openEnabled = false), 2f, 0f), 1e-6f)
        assertEquals(-1f, CoverSubscribe.age(c, 3.9f), 0f)
        assertTrue(CoverSubscribe.age(c, 4.1f) >= 0f)
        val clipped = CoverStageControls(openFx = CoverOpenFx(kicker = "k".repeat(60))).sanitized()
        assertEquals(CoverOpening.MAX_KICKER, clipped.openKicker.length)
        val style = StudioStyles.capture(VisualizerSettings(cover = c.copy(openFx = c.openFx.copy(title = "Song X"))))
        assertEquals("", style.cover.openTitle)
    }

    @Test
    fun layoutStaysInTheFrame() {
        val l = FloatArray(8)
        for (a in floatArrayOf(9f / 16f, 1f, 16f / 9f, 21f / 9f)) {
            CoverOpening.layout(a, l)
            assertTrue(l[0] < l[2] && l[2] < l[4] && l[4] < l[6])
            assertTrue(l[6] + l[7] < 1f && l[0] - l[1] > 0f)
        }
        val src = CoverOpeningShader.FRAGMENT
        assertFalse(src.contains("pow(") || src.contains("gl_FragCoord"))
    }

    @Test
    fun newLooksAndOptionsSaveAndOldProjectsKeepTheirLook() {
        assertEquals(listOf(0f, 1f, 2f, 3f, 4f, 5f, 6f, 7f), CoverOpenStyle.values().map { it.shaderValue })
        val old = CoverStageJson.read(org.json.JSONObject().put("openEnabled", true))
        assertEquals(CoverOpenFx(), old.openFx)
        val c = on.copy(openFx = CoverOpenFx(style = CoverOpenStyle.LUX, backdrop = CoverOpenBackdrop.ACCENT,
            exit = CoverOpenExit.WIPE, size = 1.3f, place = CoverOpenPlace.LOWER, line = false))
        val back = CoverStageJson.read(CoverStageJson.write(c))
        assertEquals(CoverOpenStyle.LUX, back.openStyle)
        assertEquals(c.openFx, back.openFx)
        assertEquals(CoverOpenFx.MAX_SIZE, on.copy(openFx = CoverOpenFx(size = 9f)).sanitized().openFx.size, 0f)
    }

    @Test
    fun titleLandsAfterItIsIn() {
        val out = FloatArray(CoverOpening.STATE_SIZE)
        assertTrue(CoverOpening.state(on, .2f, out))
        assertTrue(out[6] < 0f)
        var t = .2f
        while (out[1] < 1f && t < 3f) { t += .01f; CoverOpening.state(on, t, out) }
        assertTrue("landed ${out[6]} at $t", out[6] >= -0.011f)
    }

    @Test
    fun sizeAndPlaceKeepTheBlockInsideTheFrame() {
        for (aspect in floatArrayOf(9f / 16f, 16f / 9f)) for (place in CoverOpenPlace.values()) {
            val l = FloatArray(8)
            CoverOpening.layout(aspect, l)
            CoverOpening.applyFx(CoverOpenFx(size = CoverOpenFx.MAX_SIZE, place = place), l)
            assertTrue("$aspect $place top", l[0] - l[1] >= 0.0599f)
            assertTrue("$aspect $place bottom", l[6] + l[7] <= 0.9401f)
            assertTrue(l[0] < l[2] && l[2] < l[4] && l[4] < l[6])
        }
    }
}
