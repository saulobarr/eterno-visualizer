package com.eterno.visualizer

import com.eterno.visualizer.render.DeterministicElementNoise
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class DeterministicElementNoiseTest {
    @Test fun sameTimeIsEqualRegardlessOfSamplingOrder() {
        val target = DeterministicElementNoise.sample(12, 4, 12_500L, 1.4f)
        DeterministicElementNoise.sample(12, 4, 999L, 1.4f)
        DeterministicElementNoise.sample(21, 40, 90_000L, 3.2f)
        assertEquals(target,
            DeterministicElementNoise.sample(12, 4, 12_500L, 1.4f), 0f)
    }

    @Test fun adjacentTimesAreSmooth() {
        val a = DeterministicElementNoise.sample(42, 3, 12_000L, 1f)
        val b = DeterministicElementNoise.sample(42, 3, 12_001L, 1f)
        assertTrue(abs(a - b) < 0.05f)
    }

    @Test fun seedsAndElementsAreNotIdentical() {
        val a = DeterministicElementNoise.sample(42, 3, 12_345L, 1.1f)
        val b = DeterministicElementNoise.sample(42, 4, 12_345L, 1.1f)
        val c = DeterministicElementNoise.sample(99, 3, 12_345L, 1.1f)
        assertTrue(a != b && a != c)
    }
}
