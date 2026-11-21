package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.9.22.0: timer effects under the spectrum and the Reborn layer split. */
class TimerFxTest {
    @Test fun tickFlashesRightAfterEachSecond() {
        assertEquals(1f, TimerMotion.tick(5_000), 1e-6f)
        assertTrue(TimerMotion.tick(5_050) > .5f)
        assertTrue(TimerMotion.tick(5_400) < .01f)
        assertEquals(TimerMotion.tick(1_123), TimerMotion.tick(9_123), 1e-6f)   // same every second
        assertEquals(0f, TimerMotion.secondFraction(-50), 0f)
    }

    @Test fun cinemaDigitsRiseThenSettle() {
        assertEquals(1f, TimerMotion.rise(7_000), 1e-6f)
        assertTrue(TimerMotion.rise(7_100) in .01f..0.99f)
        assertEquals(0f, TimerMotion.rise(7_300), 1e-6f)
        var prev = 2f
        for (ms in 7_000L..7_250L step 10) { val r = TimerMotion.rise(ms); assertTrue(r <= prev); prev = r }
    }

    @Test fun progressAndKick() {
        assertEquals(.5f, TimerMotion.progress(30_000, 60_000), 1e-6f)
        assertEquals(1f, TimerMotion.progress(90_000, 60_000), 0f)
        assertEquals(0f, TimerMotion.progress(1_000, 0), 0f)
        assertEquals(0f, TimerMotion.kick(-1f, 1f), 0f)
        assertEquals(.8f, TimerMotion.kick(0f, .8f), 1e-6f)
        assertTrue(TimerMotion.kick(400f, 1f) < .15f)
    }

    @Test fun savedWithClassicAsDefault() {
        val d = VisualizerSettings()
        assertEquals(TimerFx.CLASSIC, d.timerFx)
        assertEquals(false, d.timerProgress)
        val back = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(d.copy(timerFx = TimerFx.GLITCH, timerProgress = true)))
        assertEquals(TimerFx.GLITCH, back.timerFx)
        assertEquals(true, back.timerProgress)
        val json = org.json.JSONObject(VisualizerProjectStore.serialize(d.copy(timerFx = TimerFx.NEON)))
        json.remove("timerFx"); json.remove("timerProgress")
        val old = VisualizerProjectStore.deserialize(json.toString())
        assertEquals(TimerFx.CLASSIC, old.timerFx)    // projects from before 0.9.22 keep the classic timer
        assertEquals(false, old.timerProgress)
    }

    @Test fun timerShaderHasEveryUniformTheRendererSets() {
        listOf("uLogo", "uAspect", "uOpacity", "uOffset", "uScale", "uTint", "uTint2", "uGlow", "uMode",
            "uKick", "uTick", "uRise", "uProgress", "uShowBar", "uMediaSec").forEach { name ->
            assertTrue("TIMER_FX_FS sem $name", Regex("uniform \\w+ $name;").containsMatchIn(TIMER_FX_FS))
        }
    }

    @Test fun rebornComposeSplitsTheLayers() {
        val c = FelineRebornShader.COMPOSE
        // Mirror and VHS change only the background lookup / background term, before the spectrum.
        val bg = c.indexOf("vec2 bgUv = vUv;")
        val silhouette = c.indexOf("float m = maskAll.r;")
        assertTrue(bg in 0 until silhouette)
        assertTrue(c.indexOf("atm = mix(atm, texture(uAtmos, kuv).rg, uMirror);") in bg until silhouette)
        assertTrue(c.indexOf("g *= 1.0 - uScan * 0.38 * lines;") in bg until silhouette)
        // The sweep is weighted by the logo's own alpha inside the disc.
        assertTrue(c.contains("* logo.a * disc * uSweep"))
    }
}
