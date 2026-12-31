package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.Ignore("diagnostic") class CoverSubscribeTest {
    private val on = CoverStageControls(subEnabled = true, subAt = 8f)
    private val out = FloatArray(8)

    @Test
    fun offByDefaultAndForOldProjects() {
        assertFalse(CoverStageControls().subEnabled)
        assertEquals(0f, CoverSubscribe.state(CoverStageControls(), 9f, out), 0f)
        val old = CoverStageJson.read(org.json.JSONObject("{}"))
        assertFalse(old.subEnabled)
    }

    @Test
    fun appearsOnceAtTheChosenSecond() {
        assertEquals(-1f, CoverSubscribe.age(on, 7.99f), 0f)
        assertEquals(.5f, CoverSubscribe.age(on, 8.5f), 1e-5f)
        assertEquals(-1f, CoverSubscribe.age(on, 8f + CoverSubscribe.LENGTH + .01f), 0f)
        assertEquals(-1f, CoverSubscribe.age(on, 200f), 0f)
    }

    @Test
    fun repeatsEveryPeriodAndClampsShortPeriods() {
        val rep = on.copy(subEvery = 30f)
        assertEquals(1f, CoverSubscribe.age(rep, 39f), 1e-4f)
        assertEquals(1f, CoverSubscribe.age(rep, 8f + 30f * 100 + 1f), 1e-3f)
        assertEquals(-1f, CoverSubscribe.age(rep, 20f), 0f)
        // A period shorter than the animation would overlap: sanitized to the minimum.
        assertEquals(CoverSubscribe.MIN_EVERY, on.copy(subEvery = 2f).sanitized().subEvery, 0f)
        assertEquals(0f, on.copy(subEvery = -5f).sanitized().subEvery, 0f)
    }

    @Test
    fun timelineIsTapThenSubscribedThenBell() {
        CoverSubscribe.state(on, 8f + .2f, out)
        assertTrue(out[0] > 0f)
        assertEquals(0f, out[2], 0f)
        CoverSubscribe.state(on, 8f + 1.0f, out)
        assertEquals(0f, out[2], 0f)
        assertTrue(out[4] > .9f) // pointer arrived before the press
        CoverSubscribe.state(on, 8f + 1.4f, out)
        assertEquals(1f, out[2], 0f)
        CoverSubscribe.state(on, 8f + 1.8f, out)
        assertTrue(out[6] > .9f)
        assertTrue(kotlin.math.abs(out[7]) > 0f)
        CoverSubscribe.state(on, 8f + CoverSubscribe.LENGTH - .01f, out)
        assertTrue(out[0] < .05f)
    }

    @Test
    fun bellAndPointerFollowTheirToggles() {
        val bare = on.copy(subBell = false, subCursor = false)
        CoverSubscribe.state(bare, 9.8f, out)
        assertEquals(0f, out[5], 0f)
        assertEquals(0f, out[6], 0f)
        assertEquals(0f, out[7], 0f)
        assertEquals(1f, out[2], 0f) // still turns subscribed on its own
    }

    @Test
    fun sameTimeSameState() {
        val a = FloatArray(8)
        val b = FloatArray(8)
        for (i in 0..300) {
            val t = 7.5f + i / 60f
            CoverSubscribe.state(on, t, a)
            CoverSubscribe.state(on, t, b)
            assertTrue(a.contentEquals(b))
            assertTrue(a.all { it.isFinite() })
        }
    }

    @Test
    fun jsonRoundTripAndSanitize() {
        val c = on.copy(subEvery = 45f, subX = .2f, subY = .1f, subSize = .8f, subText = "SIGA",
            subDoneText = "SEGUINDO", subColorHex = "#00FF88", subBell = false, subCursor = false)
        val back = CoverStageJson.read(CoverStageJson.write(c))
        assertEquals(c, back)
        val bad = on.copy(subText = "x".repeat(99), subColorHex = "nope", subX = Float.NaN).sanitized()
        assertEquals(CoverSubscribe.MAX_TEXT, bad.subText.length)
        assertEquals("#E5383B", bad.subColorHex)
        assertEquals(.5f, bad.subX, 0f)
    }

    @Test
    fun safeZoneGuideMovesTheButtonOutOfTheCaption() {
        val aspect = CoverSafeZones.aspectOf(true)
        val low = on.copy(subY = .95f)
        val hits = CoverSafeZones.check(low, SafeZones.Platform.SHORTS, aspect)
        assertTrue(hits.any { it.item == CoverSafeZones.Item.SUBSCRIBE })
        val fixed = CoverSafeZones.fix(low, SafeZones.Platform.SHORTS, aspect)
        assertTrue(fixed.subY < .95f)
        assertTrue(CoverSafeZones.check(fixed, SafeZones.Platform.SHORTS, aspect)
            .none { it.item == CoverSafeZones.Item.SUBSCRIBE })
    }

    @Test
    fun shaderKeepsTheProjectRules() {
        val src = CoverSubscribeShader.FRAGMENT
        assertFalse(src.contains("pow("))
        assertFalse(src.contains("gl_FragCoord"))
        listOf("uText", "uRes", "uStateA", "uStateB", "uPos", "uColor", "uFlags", "uRowA", "uRowW")
            .forEach { assertTrue(it, src.contains("uniform") && Regex("uniform \\w+ $it;").containsMatchIn(src)) }
    }

    @Test
    fun languagePresetsSetBothTexts() {
        assertEquals(CoverSubscribe.Language.PT, CoverSubscribe.languageOf(on))
        val en = on.copy(subText = CoverSubscribe.Language.EN.text, subDoneText = CoverSubscribe.Language.EN.done)
        assertEquals(CoverSubscribe.Language.EN, CoverSubscribe.languageOf(en))
        assertEquals("SUBSCRIBE", en.sanitized().subText)
        assertEquals(null, CoverSubscribe.languageOf(on.copy(subText = "SIGA")))
    }
}
