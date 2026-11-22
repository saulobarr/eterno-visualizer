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

    @Test
    fun segmentIsFoundFromAnyPointBetweenKeys() {
        val keys = listOf(ParamKey(0, 0f), ParamKey(1000, 1f), ParamKey(3000, 0.5f))
        assertEquals(0L, Automation.segmentAt(keys, 500)!!.first.timeMs)
        assertEquals(1000L, Automation.segmentAt(keys, 2999)!!.first.timeMs)
        assertNull(Automation.segmentAt(keys, 3000))
        assertNull(Automation.segmentAt(keys, -5))
    }

    @Test
    fun moveKeyKeepsCurveAndReplacesTarget() {
        val keys = listOf(ParamKey(0, 0f, KeyEase.CUSTOM, CurvePresets.spring), ParamKey(1000, 1f), ParamKey(2000, 2f))
        val moved = Automation.moveKey(keys, 0, 1500)
        assertEquals(listOf(1000L, 1500L, 2000L), moved.map { it.timeMs })
        assertEquals(CurvePresets.spring, moved.first { it.timeMs == 1500L }.bezier)
    }

    @Test
    fun previousAndNextKeyAreStrict() {
        val keys = listOf(ParamKey(0, 0f), ParamKey(1000, 1f), ParamKey(3000, 0.5f))
        assertEquals(1000L, Automation.nextKeyTimeOf(keys, 500))
        assertNull(Automation.nextKeyTimeOf(keys, 3000))
        assertEquals(1000L, Automation.previousKeyTimeOf(keys, 2000))
        assertNull(Automation.previousKeyTimeOf(keys, 0))
    }

    @Test
    fun moveKeyPassesOverANeighbourWithoutDeletingIt() {
        val keys = listOf(ParamKey(0, 0f), ParamKey(1000, 1f))
        val moved = Automation.moveKey(keys, 0, 1000)
        assertEquals(listOf(1000L, 1001L), moved.map { it.timeMs })
        assertEquals(listOf(1f, 0f), moved.map { it.value })
    }

    @Test
    fun removeKeyAtDeletesOnlyThatKey() {
        val keys = listOf(ParamKey(0, 0f), ParamKey(1000, 1f))
        assertEquals(listOf(0L), Automation.removeKeyAt(keys, 1000).map { it.timeMs })
    }
}
