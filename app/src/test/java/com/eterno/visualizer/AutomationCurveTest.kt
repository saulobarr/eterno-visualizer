package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutomationCurveTest {
    @Test
    fun linearBezierIsIdentity() {
        val b = Bezier(0f, 0f, 1f, 1f)
        for (i in 0..10) {
            val t = i / 10f
            assertEquals(t, b.at(t), 0.005f)
        }
    }

    @Test
    fun endpointsAreFixed() {
        val b = CurvePresets.spring
        assertEquals(0f, b.at(0f), 0f)
        assertEquals(1f, b.at(1f), 0f)
    }

    @Test
    fun springOvershootsAboveOne() {
        val peak = (0..100).maxOf { CurvePresets.spring.at(it / 100f) }
        assert(peak > 1f) { "spring should overshoot, peak=$peak" }
    }

    @Test
    fun sanitizeKeepsTimeMonotonic() {
        val b = Bezier(-3f, 9f, 7f, Float.NaN).sanitized()
        assertEquals(0f, b.x1, 0f)
        assertEquals(1f, b.x2, 0f)
        assertEquals(2f, b.y1, 0f)
        assertEquals(1f, b.y2, 0f)
    }

    @Test
    fun customKeyUsesItsOwnCurve() {
        val keys = listOf(
            ParamKey(0, 0f, KeyEase.CUSTOM, CurvePresets.easeIn),
            ParamKey(1000, 1f, KeyEase.LINEAR),
        )
        val mid = Automation.valueAt(keys, 500)!!
        assertEquals(CurvePresets.easeIn.at(0.5f), mid, 0.005f)
    }

    @Test
    fun curveSurvivesJsonRoundTrip() {
        val map = mapOf("kickPulse" to listOf(ParamKey(0, 0.2f, KeyEase.CUSTOM, CurvePresets.spring),
            ParamKey(800, 1f, KeyEase.LINEAR)))
        val back = Automation.fromJson(Automation.toJson(map))["kickPulse"]!!
        assertEquals(CurvePresets.spring, back[0].bezier)
        assertNull(back[1].bezier)
    }

    @Test
    fun oldFormatWithoutHandlesStillLoads() {
        val json = JSONObject("""{"kickPulse":[[0,0.5,"SMOOTH"],[1000,1.0,"LINEAR"]]}""")
        val keys = Automation.fromJson(json)["kickPulse"]!!
        assertEquals(KeyEase.SMOOTH, keys[0].ease)
        assertNull(keys[0].bezier)
    }

    @Test
    fun customKeyWithoutHandlesFallsBackToSmoothCurve() {
        val keys = listOf(ParamKey(0, 0f, KeyEase.CUSTOM), ParamKey(1000, 1f, KeyEase.LINEAR))
        assertEquals(CurvePresets.entryExit.at(0.3f), Automation.valueAt(keys, 300)!!, 0.005f)
    }

    @Test
    fun unsanitizedHandlesStillGiveMonotonicTime() {
        val raw = Bezier(-2f, 0f, 9f, 1f)
        var prev = -1f
        for (i in 0..50) {
            val y = raw.at(i / 50f)
            assert(y >= prev - 1e-4f) { "not monotonic at $i" }
            prev = y
        }
    }
}
