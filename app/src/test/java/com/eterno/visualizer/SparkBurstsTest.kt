package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SparkBurstsTest {
    private val age = FloatArray(SparkBursts.MAX_BURSTS)
    private val strength = FloatArray(SparkBursts.MAX_BURSTS)
    private val seed = FloatArray(SparkBursts.MAX_BURSTS)

    @Test fun onlyAliveStrongKicksNewestFirst() {
        val times = longArrayOf(1_000_000L, 2_000_000L, 3_000_000L, 3_500_000L)
        val strengths = floatArrayOf(.9f, .2f, .8f, .7f)
        val n = SparkBursts.collect(times, strengths, 4_000_000L, age, strength, seed)
        // 1.0 s is older than the longest life; 2.0 s is too weak.
        assertEquals(2, n)
        assertEquals(.5f, age[0], 1e-4f)
        assertEquals(3f, seed[0], 0f)
        assertEquals(1f, age[1], 1e-4f)
    }

    @Test fun deterministicAndCapped() {
        val times = LongArray(40) { 1_000_000L + it * 50_000L }
        val strengths = FloatArray(40) { .9f }
        val a = SparkBursts.collect(times, strengths, 3_000_000L, age, strength, seed)
        val seeds = seed.copyOf()
        val b = SparkBursts.collect(times, strengths, 3_000_000L, age, strength, seed)
        assertEquals(SparkBursts.MAX_BURSTS, a)
        assertEquals(a, b)
        assertTrue(seeds.contentEquals(seed))
        assertEquals(0, SparkBursts.collect(times, strengths, 500_000L, age, strength, seed))
    }
}
