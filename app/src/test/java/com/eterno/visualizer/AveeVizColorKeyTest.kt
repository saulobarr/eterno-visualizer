package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AveeVizColorKeyTest {
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private fun alpha(c: Int) = (c ushr 24) and 255

    @Test fun autoDetectedBlackBackgroundBecomesTransparent() {
        // 3x3: black border, white centre.
        val px = IntArray(9) { black }.also { it[4] = white }
        AveeVizColorKey.apply(px, 3, 3, AveeColorKey(-16711936, true, 1f, 1f))
        assertEquals(0, alpha(px[0]))
        assertEquals(255, alpha(px[4]))
    }

    @Test fun alphaCurveMatchesAvee() {
        // Mid grey vs black key: dL = 0.5 -> d = min(1, 0.5*2) = 1 -> opaque.
        val grey = 0xFF808080.toInt()
        val px = intArrayOf(grey)
        AveeVizColorKey.apply(px, 1, 1, AveeColorKey(black, false, 1f, 1f))
        assertEquals(255, alpha(px[0]))
        // Dark grey 0x20: L = 32/255 -> d = 0.251 quantized; alpha = 1-(1-d^2)^2.
        val dark = intArrayOf(0xFF202020.toInt())
        AveeVizColorKey.apply(dark, 1, 1, AveeColorKey(black, false, 1f, 1f))
        val d = ((32f / 255f * 2f) * 255f).toInt() / 255f
        val expected = (255f * (1f - (1f - d * d) * (1f - d * d))).toInt()
        assertEquals(expected, alpha(dark[0]))
        assertTrue(alpha(dark[0]) in 1..254)
    }

    @Test fun pickBackgroundTakesSampleClosestToAverage() {
        assertEquals(black, AveeVizColorKey.pickBackground(intArrayOf(black, black, black, white)))
    }

    @Test fun onlyWhenEnabled() {
        val off = AveeGraphNode(0, 0, "Image", true, "Alpha", JSONObject("""{"colorKeyEnabled":{"v":0}}"""))
        assertNull(AveeColorKey.from(off))
        val on = AveeGraphNode(0, 0, "Image", true, "Alpha",
            JSONObject("""{"colorKeyEnabled":{"v":1},"autoDetectColorKey":{"v":1},"colorKey":{"v":-16711936}}"""))
        assertEquals(AveeColorKey(-16711936, true, 1f, 1f), AveeColorKey.from(on))
    }
}
