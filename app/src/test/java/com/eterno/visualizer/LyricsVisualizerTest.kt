package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsVisualizerTest {
    @Test
    fun jsonRoundTripThroughExtras() {
        val v = LyricViz(LyricVizStyle.RING, x = .3f, y = .4f, width = .6f, height = .2f, bars = 64,
            color1 = 0xFF112233.toInt(), color2 = 0xFF445566.toInt(), opacity = .7f, glow = .25f, mirror = false)
        val back = LyricExtras.fromJson(LyricExtras(viz = v).toJson()).viz
        assertEquals(v, back)
        assertEquals(LyricViz(), LyricViz.fromJson(null))
    }

    @Test
    fun sanitizeClampsAndRejectsNaN() {
        val s = LyricViz(style = LyricVizStyle.BARS, x = Float.NaN, y = 2f, width = 0f, height = 9f, bars = 500,
            opacity = -1f, glow = Float.POSITIVE_INFINITY, color1 = 0x00123456).sanitized()
        assertEquals(.5f, s.x); assertEquals(1f, s.y); assertEquals(.1f, s.width); assertEquals(.4f, s.height)
        assertEquals(LyricViz.MAX_BARS, s.bars); assertEquals(0f, s.opacity); assertEquals(.5f, s.glow)
        assertEquals(0xFF123456.toInt(), s.color1)
        assertFalse(s.active) // opacity 0
        assertFalse(LyricViz().active) // style NONE by default
    }

    @Test
    fun scissorCoversTheShapeAndStaysInTheFrame() {
        val out = IntArray(4)
        // Bars at the bottom of a 1080x1920 frame: full-ish width, a strip near the bottom.
        LyricVizMath.scissor(LyricViz(LyricVizStyle.BARS, y = .86f, width = .8f, height = .12f), 1080, 1920, out)
        assertTrue(out[0] in 0..120 && out[0] + out[2] in 960..1080)
        val top = out[1] + out[3]; val bottom = out[1]
        assertTrue(bottom <= ((1 - .86f) * 1920).toInt() && top >= ((1 - .86f + .12f) * 1920).toInt())
        // Ring past the edge: clamped, never negative.
        LyricVizMath.scissor(LyricViz(LyricVizStyle.RING, x = 0f, y = 1f, width = 1f, height = .4f), 1080, 1920, out)
        assertTrue(out.all { it >= 0 }); assertTrue(out[0] + out[2] <= 1080 && out[1] + out[3] <= 1920)
    }

    @Test
    fun packKeepsSixtyFourFiniteBins() {
        val out = FloatArray(64) { 9f }
        LyricVizMath.pack(floatArrayOf(.5f, Float.NaN, 2f, -1f), out)
        assertEquals(listOf(.5f, 0f, 1f, 0f), out.take(4)); assertTrue(out.drop(4).all { it == 0f })
        LyricVizMath.pack(null, out); assertTrue(out.all { it == 0f })
    }

    @Test
    fun shaderValuesStayFixed() {
        assertEquals(listOf(0, 1, 2, 3, 4, 5), LyricVizStyle.values().map { it.shader })
    }
}
