package com.eterno.visualizer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioBandSplitterTest {
    @Test
    fun isolatesSubBassKickVocalsAndHighsCleanly() {
        val spectrum = FloatArray(64) { i ->
            when {
                i < 6 -> 0.9f
                i < 16 -> 0.4f
                i < 40 -> 0.7f
                else -> 0.2f
            }
        }
        val out = FloatArray(AudioBandSplitter.SIZE)
        AudioBandSplitter.split(spectrum, kick = 0.8f, snare = 0.3f, hat = 0.95f, out = out)
        assertTrue(out[0] > 0.85f) // sub-bass
        assertTrue(out[1] >= 0.80f) // kick/punch
        assertTrue(out[2] > 0.65f) // vocals/mids
        assertTrue(out[3] > 0.80f) // highs/hat
    }

    @Test
    fun handlesEmptyAndNonFiniteInputsDeterministically() {
        val a = FloatArray(AudioBandSplitter.SIZE)
        val b = FloatArray(AudioBandSplitter.SIZE)
        val dirty = floatArrayOf(Float.NaN, Float.POSITIVE_INFINITY, -2f, 5f)
        AudioBandSplitter.split(dirty, Float.NaN, Float.NEGATIVE_INFINITY, 0.5f, a)
        AudioBandSplitter.split(dirty, Float.NaN, Float.NEGATIVE_INFINITY, 0.5f, b)
        assertArrayEquals(a, b, 0f)
        for (v in a) {
            assertTrue(v in 0f..1f)
        }
        val empty = FloatArray(AudioBandSplitter.SIZE) { 1f }
        AudioBandSplitter.split(FloatArray(0), 0f, 0f, 0f, empty)
        assertEquals(0f, empty[0], 1e-6f)
        assertEquals(0f, empty[3], 1e-6f)
    }
}
