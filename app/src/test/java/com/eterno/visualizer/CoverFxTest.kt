package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

@org.junit.Ignore("diagnostic") class CoverFxTest {
    private fun bus(kicks: LongArray, strengths: FloatArray): MusicEventBus {
        val n = 800
        val times = LongArray(n) { it * 25_000L }
        return MusicEventBus.from(BeatSyncTimeline(times, FloatArray(n) { .8f }, kicks, strengths,
            44_100, 20_000_000L, intensity = FloatArray(n) { .8f }))
    }

    /** Strong kicks every 500 ms from 4 s to 10 s, then silence. */
    private val run = LongArray(13) { 4_000_000L + it * 500_000L }
    private val fx = CoverStageControls(beatVignette = 1f, beatColor = 1f, vhsTracking = .5f, fxMosaic = 1f)

    private fun drive(c: CoverStageControls, b: MusicEventBus, t: Long, intensity: Float, index: Int): Float {
        val out = FloatArray(CoverFx.DRIVES)
        CoverFx.drives(b, CoverFx.Plan(c), c, t, intensity, out)
        return out[index]
    }

    @Test fun oldProjectsHaveEveryNewEffectOff() {
        val old = CoverStageJson.read(JSONObject().put("fxGrain", .2))
        assertEquals(0f, old.beatVignette + old.beatColor + old.vhsTracking + old.vhsJitter + old.vhsChroma +
            old.vhsScanlines + old.vhsNoise + old.vhsTape + old.fxLens + old.fxCrt + old.fxMosaic, 0f)
        val out = FloatArray(CoverFx.DRIVES)
        CoverFx.drives(bus(run, FloatArray(run.size) { 1f }), CoverFx.Plan(old), old, 6_000_000L, .9f, out)
        assertArrayEquals(FloatArray(CoverFx.DRIVES), out, 0f)
    }

    @Test fun vignetteBuildsWithTheBeatAndLeavesGently() {
        val b = bus(run, FloatArray(run.size) { .95f })
        assertEquals(0f, drive(fx, b, 3_900_000L, .9f, 0), 0f)
        assertTrue("forte no meio da batida", drive(fx, b, 8_250_000L, .9f, 0) > .8f)
        // Continuous at 60 fps all the way: no hard cut in or out.
        var last = 0f
        var t = 3_500_000L
        var peakAfter = 0f
        while (t < 14_000_000L) {
            val v = drive(fx, b, t, .9f, 0)
            assertTrue("salto em $t: ${v - last}", abs(v - last) < .12f)
            if (t > 10_400_000L) {
                assertTrue("só desce depois da batida ($t)", v <= peakAfter + 1e-4f || peakAfter == 0f)
                peakAfter = v
            }
            last = v
            t += 16_667L
        }
        assertTrue("some depois", drive(fx, b, 13_500_000L, .9f, 0) < .02f)
        // The fade-out takes a while (not a cut): still visible half a second after the last kick.
        assertTrue(drive(fx, b, 10_600_000L, .9f, 0) > .25f)
    }

    @Test fun weakBeatInAQuietPartKeepsTheVignetteAway() {
        val b = bus(run, FloatArray(run.size) { .30f })
        assertTrue(drive(fx, b, 8_250_000L, .2f, 0) < .05f)
        // Low sensitivity ignores weak kicks entirely for every beat effect.
        val strict = fx.copy(beatSensitivity = 0f)
        assertEquals(0f, drive(strict, b, 8_050_000L, .9f, 1), 0f)
        assertTrue(drive(fx.copy(beatSensitivity = 1f), b, 8_050_000L, .9f, 1) > .1f)
    }

    @Test fun colourFollowsEachKickAndFades() {
        val b = bus(run, FloatArray(run.size) { .9f })
        val at = drive(fx, b, 6_030_000L, .9f, 1)
        val later = drive(fx, b, 6_450_000L, .9f, 1)
        assertTrue("$at > $later", at > .6f && later < at * .6f)
        val longer = fx.copy(beatColorSmooth = 1f)
        assertTrue(drive(longer, b, 6_450_000L, .9f, 1) > later)
    }

    @Test fun mosaicAndVhsBoostOnlyRightAfterAKick() {
        val b = bus(run, FloatArray(run.size) { 1f })
        val hit = drive(fx, b, 6_010_000L, .9f, 2)
        assertTrue(CoverFx.mosaic(fx, hit) > .5f)
        assertEquals(0f, CoverFx.mosaic(fx, drive(fx, b, 6_450_000L, .9f, 2)), 0f)
        val v = FloatArray(3)
        CoverFx.vhs(fx, hit, v)
        assertTrue(v[0] > fx.vhsTracking)
        CoverFx.vhs(fx, 0f, v)
        assertEquals(fx.vhsTracking, v[0], 0f)
    }

    @Test fun rainbowIsAContinuousHueWheel() {
        val o = FloatArray(4)
        CoverFx.hue(0f, o); assertArrayEquals(floatArrayOf(1f, 0f, 0f), o.copyOf(3), 1e-5f)
        CoverFx.hue(1f / 3f, o); assertArrayEquals(floatArrayOf(0f, 1f, 0f), o.copyOf(3), 1e-5f)
        CoverFx.hue(2f / 3f, o); assertArrayEquals(floatArrayOf(0f, 0f, 1f), o.copyOf(3), 1e-5f)
        val c = fx.copy(beatColorMode = CoverBeatColorMode.RAINBOW)
        val a = FloatArray(4); val z = FloatArray(4)
        var t = 0f
        CoverFx.beatColor(c, floatArrayOf(0f, 0f, 0f), t, a)
        while (t < 60f) {
            t += 1f / 60f
            CoverFx.beatColor(c, floatArrayOf(0f, 0f, 0f), t, z)
            for (i in 0..2) assertTrue(abs(z[i] - a[i]) < .02f)
            z.copyInto(a)
        }
    }

    @Test fun sameMediaTimeSameDrivesAtAnyFrameRate() {
        val b = bus(run, FloatArray(run.size) { .8f })
        val plan = CoverFx.Plan(fx)
        val walked = FloatArray(CoverFx.DRIVES)
        for (k in 0 until 300) CoverFx.drives(b, plan, fx, 4_000_000L + k * 16_667L, .9f, walked)
        CoverFx.drives(b, plan, fx, 7_777_000L, .9f, walked)
        val direct = FloatArray(CoverFx.DRIVES)
        CoverFx.drives(b, CoverFx.Plan(fx), fx, 7_777_000L, .9f, direct)
        assertArrayEquals(direct, walked, 0f)
    }

    @Test fun effectSettingsRoundTripAndSanitize() {
        val c = CoverStageControls(fxLayer = CoverFxLayer.BACKGROUND, vhsTracking = .3f, vhsJitter = .4f,
            vhsChroma = .5f, vhsScanlines = .6f, vhsNoise = .7f, vhsTape = .8f, vhsBeat = .9f, fxLens = .2f,
            fxCrt = .1f, fxMosaic = .35f, beatVignette = .65f, beatVignetteSmooth = .15f, beatColor = .45f,
            beatColorMode = CoverBeatColorMode.CUSTOM, beatColorHex = "#00FF88", beatColorSmooth = .55f,
            beatSensitivity = .25f)
        assertEquals(c.sanitized(), CoverStageJson.read(CoverStageJson.write(c)))
        val bad = CoverStageControls(vhsNoise = 4f, beatColorHex = "rosa", beatSensitivity = Float.NaN).sanitized()
        assertEquals(1f, bad.vhsNoise, 0f)
        assertEquals("#FF2D6F", bad.beatColorHex)
        assertEquals(.6f, bad.beatSensitivity, 0f)
    }
}
